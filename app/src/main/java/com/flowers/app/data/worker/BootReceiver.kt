package com.flowers.app.data.worker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.flowers.app.data.backup.BackupRestoreLock
import com.flowers.app.data.backup.RecoveryJournal
import com.flowers.app.data.preferences.UserPreferences

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action in HANDLED_ACTIONS) {
            if (!shouldSyncScheduleOnBoot(context)) {
                return
            }
            NotificationHelper.createNotificationChannel(context)
            ReminderScheduler.syncSchedule(context, UserPreferences(context))
        }
    }

    companion object {
        private val HANDLED_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIMEZONE_CHANGED
        )

        internal fun shouldSyncScheduleOnBoot(
            context: Context,
            lock: BackupRestoreLock = BackupRestoreLock.global
        ): Boolean {
            if (lock.isRecoveryBlocked()) return false
            return !RecoveryJournal(context.noBackupFilesDir).hasPendingJournal()
        }
    }
}
