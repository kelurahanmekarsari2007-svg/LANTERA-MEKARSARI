package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.LanteraAppRoot
import com.example.ui.theme.LanteraTheme
import com.example.util.LanteraNotificationHelper
import com.example.util.NotificationNavigationTarget
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {

    private val pendingNavTarget = MutableStateFlow<NotificationNavigationTarget?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        LanteraNotificationHelper.ensureNotificationChannel(this)
        handleNotificationIntent(intent)
        setContent {
            val navTarget by pendingNavTarget.collectAsStateWithLifecycle()
            LanteraTheme {
                LanteraAppRoot(
                    notificationNavigationTarget = navTarget,
                    onConsumeNotificationNavigation = { pendingNavTarget.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationIntent(intent)
    }

    private fun handleNotificationIntent(intent: Intent?) {
        LanteraNotificationHelper.parseNavigationTarget(intent)?.let { target ->
            pendingNavTarget.value = target
            intent?.removeExtra(LanteraNotificationHelper.EXTRA_TARGET_TAB)
            intent?.removeExtra(LanteraNotificationHelper.EXTRA_OPEN_STAFF_DESK)
        }
    }
}
