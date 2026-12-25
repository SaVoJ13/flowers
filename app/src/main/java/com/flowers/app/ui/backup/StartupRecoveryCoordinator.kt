package com.flowers.app.ui.backup

import com.flowers.app.data.backup.BackupRestoreLock
import com.flowers.app.data.backup.RecoveryOutcome
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

sealed class SafeModeReason {
    abstract val message: String
    abstract val isDbReadable: Boolean

    data class InsufficientSpace(
        val requiredBytes: Long,
        val availableBytes: Long,
        override val message: String
    ) : SafeModeReason() {
        override val isDbReadable: Boolean = true
    }

    data class RecoverableFailure(
        override val message: String,
        override val isDbReadable: Boolean = true
    ) : SafeModeReason()

    data class CriticalJournalOrDbFailure(
        override val message: String
    ) : SafeModeReason() {
        override val isDbReadable: Boolean = false
    }
}

sealed class StartupRecoveryState {
    data object Recovering : StartupRecoveryState()
    data object Ready : StartupRecoveryState()
    data class SafeMode(val reason: SafeModeReason) : StartupRecoveryState()
}

/**
 * Координатор стартового та внутрішньосесійного аварійного відновлення без блокування головного потоку (без ANR).
 *
 * Гарантує:
 * - При `hasPendingJournal() == true` у `onCreate()` синхронно блокує записи через [BackupRestoreLock]
 *   та запускає відновлення асинхронно.
 * - Фонові сервіси (`ReminderScheduler`, `cleanupOrphanChatPhotos`) запускаються лише один раз після переходу в [StartupRecoveryState.Ready].
 * - Будь-яка помилка або нестача місця переводить застосунок у [StartupRecoveryState.SafeMode] (як при старті, так і в поточній сесії).
 */
class StartupRecoveryCoordinator(
    private val scope: CoroutineScope,
    private val lock: BackupRestoreLock = BackupRestoreLock.global,
    private val recoverAction: suspend () -> RecoveryOutcome,
    private val onReadyBackgroundWork: () -> Unit = {},
    private val stringProvider: ((Int) -> String)? = null
) {
    private fun resolveString(resId: Int, fallback: String): String =
        stringProvider?.invoke(resId) ?: fallback
    private val _state = MutableStateFlow<StartupRecoveryState>(StartupRecoveryState.Ready)
    val state: StateFlow<StartupRecoveryState> = _state.asStateFlow()

    private val backgroundWorkTriggered = AtomicBoolean(false)
    private val recoveryInFlight = AtomicBoolean(false)

    fun onApplicationCreate(hasPendingJournal: Boolean) {
        if (!hasPendingJournal) {
            _state.value = StartupRecoveryState.Ready
            triggerReadyBackgroundWorkOnce()
            return
        }
        lock.enterRecoveryBlockedMode(
            resolveString(com.flowers.app.R.string.recovery_checking, "Триває перевірка попереднього відновлення даних")
        )
        _state.value = StartupRecoveryState.Recovering
        retryRecovery()
    }

    fun retryRecovery() {
        if (!recoveryInFlight.compareAndSet(false, true)) return
        _state.value = StartupRecoveryState.Recovering
        scope.launch {
            try {
                val outcome = recoverAction()
                handleRecoveryOutcome(outcome)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                val reason = resolveString(
                    com.flowers.app.R.string.recovery_critical_db,
                    "Критична помилка відновлення бази даних"
                ).let { local -> if (local == "Критична помилка відновлення бази даних") t.message ?: local else local }
                lock.enterRecoveryBlockedMode(reason)
                _state.value = StartupRecoveryState.SafeMode(
                    SafeModeReason.CriticalJournalOrDbFailure(reason)
                )
            } finally {
                recoveryInFlight.set(false)
            }
        }
    }

    /**
     * Викликається після операцій відновлення в поточній сесії, щоб миттєво перевести UI в [SafeMode],
     * якщо [BackupRestoreLock.isRecoveryBlocked] активовано.
     */
    fun syncWithLockState(
        insufficientSpaceRequiredBytes: Long? = null,
        insufficientSpaceAvailableBytes: Long? = null,
        overrideMessage: String? = null
    ): Boolean {
        if (!lock.isRecoveryBlocked()) return false
        val msg = overrideMessage
            ?: lock.getRecoveryBlockReason()
            ?: resolveString(
                com.flowers.app.R.string.recovery_incomplete_blocked,
                "Відновлення не завершено: зміни даних тимчасово заблоковано"
            )
        val reason = when {
            insufficientSpaceRequiredBytes != null && insufficientSpaceAvailableBytes != null -> {
                SafeModeReason.InsufficientSpace(
                    requiredBytes = insufficientSpaceRequiredBytes,
                    availableBytes = insufficientSpaceAvailableBytes,
                    message = msg
                )
            }
            !lock.isRecoveryDbReadable() -> {
                SafeModeReason.CriticalJournalOrDbFailure(message = msg)
            }
            else -> {
                SafeModeReason.RecoverableFailure(message = msg, isDbReadable = true)
            }
        }
        _state.value = StartupRecoveryState.SafeMode(reason)
        return true
    }

    private fun handleRecoveryOutcome(outcome: RecoveryOutcome) {
        when (outcome) {
            is RecoveryOutcome.NothingToRecover,
            is RecoveryOutcome.RolledBackCleanly,
            is RecoveryOutcome.CompletedForwardRecovery -> {
                lock.clearRecoveryBlockedMode()
                _state.value = StartupRecoveryState.Ready
                triggerReadyBackgroundWorkOnce()
            }

            is RecoveryOutcome.PausedInsufficientSpace -> {
                lock.enterRecoveryBlockedMode(outcome.message)
                _state.value = StartupRecoveryState.SafeMode(
                    SafeModeReason.InsufficientSpace(
                        requiredBytes = outcome.requiredBytes,
                        availableBytes = outcome.availableBytes,
                        message = outcome.message
                    )
                )
            }

            is RecoveryOutcome.Failed -> {
                lock.enterRecoveryBlockedMode(outcome.reason)
                val safeModeReason = if (outcome.isDbReadable) {
                    SafeModeReason.RecoverableFailure(
                        message = outcome.reason,
                        isDbReadable = true
                    )
                } else {
                    SafeModeReason.CriticalJournalOrDbFailure(outcome.reason)
                }
                _state.value = StartupRecoveryState.SafeMode(safeModeReason)
            }
        }
    }

    private fun triggerReadyBackgroundWorkOnce() {
        if (backgroundWorkTriggered.compareAndSet(false, true)) {
            onReadyBackgroundWork()
        }
    }
}
