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

/**
 * Decides when an offer is due: once per opening of the app. A recreated activity (rotation,
 * language change) does not report leaving, so it never makes a new one due.
 */
internal class OpeningTracker {
    private var leftAtMs: Long? = null

    var isDue = true
        private set

    fun started(nowMs: Long) {
        leftAtMs?.let { if (nowMs - it >= REOPEN_AFTER_MS) isDue = true }
        leftAtMs = null
    }

    fun left(nowMs: Long) {
        leftAtMs = nowMs
    }

    /** The offer was shown or answered; wait for the next opening. */
    fun handled() {
        isDue = false
    }
}

/**
 * Offers a newer Google Play version each time the app is opened, using Play's own full-screen
 * prompt. The person can close it and keep using the app. Does nothing for builds that were not
 * installed from Google Play (the check simply fails).
 */
class AppUpdatePrompt(private val activity: ComponentActivity) {
    private val manager by lazy { AppUpdateManagerFactory.create(activity.applicationContext) }
    private val launcher = activity.registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) {
        // Answered (or failed): the app stays usable. Delivered right after onStart, so a long
        // stay on Play's screen does not count as a new opening.
        opening.handled()
    }

    fun onStart() {
        opening.started(SystemClock.elapsedRealtime())
        manager.appUpdateInfo.addOnSuccessListener { info ->
            val interrupted = info.updateAvailability() ==
                UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS
            val offer = opening.isDue &&
                info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE &&
                info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE)
            if ((interrupted || offer) && activity.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                opening.handled()
                manager.startUpdateFlowForResult(
                    info,
                    launcher,
                    AppUpdateOptions.newBuilder(AppUpdateType.IMMEDIATE).build()
                )
            }
        }
    }

    fun onStop() {
        if (!activity.isChangingConfigurations) opening.left(SystemClock.elapsedRealtime())
    }

    private companion object {
        // Process-wide, so it survives activity recreation.
        val opening = OpeningTracker()
    }
}
