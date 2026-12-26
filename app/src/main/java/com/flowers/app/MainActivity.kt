package com.flowers.app

import android.content.Context
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.flowers.app.data.content.ContentLanguage
import com.flowers.app.data.worker.RecoveryStepReminder
import com.flowers.app.ui.navigation.FlowersApp
import com.flowers.app.ui.settings.AppLanguageManager
import com.flowers.app.ui.theme.FlowersTheme

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguageManager.wrapContextWithSavedLocale(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ContentLanguage.changes.value = AppLanguageManager.getActiveLanguageTag(this)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        )
        val app = application as FlowersApplication
        setContent {
            FlowersTheme(darkTheme = false) {
                FlowersApp(
                    application = app,
                    recoveryReminder = intent.getStringExtra(RecoveryStepReminder.EXTRA_KEY),
                    onRecoveryReminderHandled = { intent.removeExtra(RecoveryStepReminder.EXTRA_KEY) }
                )
            }
        }
    }
}
