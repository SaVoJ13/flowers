package com.flowers.app.update

import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.Lifecycle
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.UpdateAvailability

/** Returning sooner than this (camera, photo picker) does not count as opening the app again. */
internal const val REOPEN_AFTER_MS = 5 * 60 * 1000L

internal fun countsAsOpening(stoppedAtMs: Long?, nowMs: Long): Boolean =
    stoppedAtMs == null || nowMs - stoppedAtMs >= REOPEN_AFTER_MS

/**
 * Offers a newer Google Play version each time the app is opened, using Play's own full-screen
 * prompt. The person can close it and keep using the app. Does nothing for builds that were not
 * installed from Google Play (the check simply fails).
 */
class AppUpdatePrompt(private val activity: ComponentActivity) {
    private val manager by lazy { AppUpdateManagerFactory.create(activity.applicationContext) }
    private val launcher = activity.registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { /* Declined or failed: the app stays usable and asks again on the next opening. */ }

    fun onStart() {
        // Kept in the companion so a recreated activity (rotation, language) does not ask again.
        val opening = countsAsOpening(stoppedAtMs, SystemClock.elapsedRealtime())
        stoppedAtMs = null
        manager.appUpdateInfo.addOnSuccessListener { info ->
            val interrupted = info.updateAvailability() ==
                UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS
            val offer = opening && !asked &&
                info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE &&
                info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE)
            if ((interrupted || offer) && activity.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                asked = true
                manager.startUpdateFlowForResult(
                    info,
                    launcher,
                    AppUpdateOptions.newBuilder(AppUpdateType.IMMEDIATE).build()
                )
            }
        }
    }

    fun onStop() {
        if (activity.isChangingConfigurations) return
        stoppedAtMs = SystemClock.elapsedRealtime()
        asked = false
    }

    private companion object {
        var stoppedAtMs: Long? = null
        var asked = false
    }
}
