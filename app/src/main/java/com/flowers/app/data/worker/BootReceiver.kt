package com.flowers.app.data.worker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.flowers.app.data.preferences.UserPreferences

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            NotificationHelper.createNotificationChannel(context)
            ReminderScheduler.syncSchedule(context, UserPreferences(context))
        }
    }
}
