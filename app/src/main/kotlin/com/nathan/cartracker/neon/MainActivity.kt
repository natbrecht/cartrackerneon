package com.nathan.cartracker.neon

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.nathan.cartracker.neon.notifications.ReminderNotificationManager
import com.nathan.cartracker.neon.ui.common.LocalPipController
import com.nathan.cartracker.neon.ui.common.PipController
import com.nathan.cartracker.neon.ui.navigation.CarTrackerNavHost
import com.nathan.cartracker.neon.ui.navigation.NotificationDeepLink
import com.nathan.cartracker.neon.ui.theme.AppColors
import com.nathan.cartracker.neon.ui.theme.CarTrackerTheme
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {

    private lateinit var pipController: PipController
    private val pendingDeepLink = MutableStateFlow<NotificationDeepLink?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        pipController = PipController(this)
        addOnPictureInPictureModeChangedListener { info ->
            pipController.onPipModeChanged(info.isInPictureInPictureMode)
        }

        extractDeepLink(intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )

        val container = (application as CarTrackerApplication).container

        setContent {
            val deepLink by pendingDeepLink.collectAsState()
            CarTrackerTheme {
                CompositionLocalProvider(LocalPipController provides pipController) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = AppColors.Background,
                    ) {
                        CarTrackerNavHost(
                            container = container,
                            pendingDeepLink = deepLink,
                            onConsumeDeepLink = { pendingDeepLink.value = null },
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractDeepLink(intent)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (::pipController.isInitialized) {
            pipController.onUserLeaveHint()
        }
    }

    private fun extractDeepLink(intent: Intent?) {
        val carId = intent?.getStringExtra(ReminderNotificationManager.EXTRA_CAR_ID)
        val trackerId = intent?.getStringExtra(ReminderNotificationManager.EXTRA_TRACKER_ID)
        if (!carId.isNullOrBlank() && !trackerId.isNullOrBlank()) {
            pendingDeepLink.value = NotificationDeepLink(carId = carId, trackerId = trackerId)
            intent.removeExtra(ReminderNotificationManager.EXTRA_CAR_ID)
            intent.removeExtra(ReminderNotificationManager.EXTRA_TRACKER_ID)
        }
    }
}
