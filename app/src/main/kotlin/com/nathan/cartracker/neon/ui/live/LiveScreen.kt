package com.nathan.cartracker.neon.ui.live

import android.Manifest
import android.content.pm.ActivityInfo
import android.graphics.Rect
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBackIos
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleStartEffect
import com.nathan.cartracker.neon.ui.common.KeepScreenOnEffect
import com.nathan.cartracker.neon.ui.common.LocalPipController
import com.nathan.cartracker.neon.ui.common.ScreenOrientationEffect
import com.nathan.cartracker.neon.ui.theme.AppColors
import kotlin.math.roundToInt

@Composable
fun LiveScreen(
    viewModel: LiveViewModel,
    onNavigateBack: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsState()
    val settings = uiState.settings
    val status = uiState.status
    val engine = viewModel.engine

    val pipController = LocalPipController.current
    val inPipMode by if (pipController != null) {
        pipController.isInPipMode.collectAsState()
    } else {
        remember { mutableStateOf(false) }
    }
    var gaugeBounds by remember { mutableStateOf<Rect?>(null) }

    var glowState by remember { mutableStateOf(engine.glow) }
    val frameTick = remember { mutableLongStateOf(0L) }

    // Keep OBD/simulator running across full-screen & PiP (STARTED), pause only when stopped.
    LifecycleStartEffect(viewModel) {
        viewModel.setForeground(true)
        onStopOrDispose {
            viewModel.setForeground(false)
        }
    }

    // Arm auto-PiP while on the Live screen; disarm cleanly on leave (Back or Settings).
    LaunchedEffect(pipController, settings.layout, gaugeBounds) {
        pipController?.setLivePipConfig(
            enabled = true,
            aspectRatio = settings.layout.pipAspectRatio(),
            sourceRectHint = gaugeBounds,
        )
    }
    DisposableEffect(pipController) {
        onDispose {
            pipController?.clearLivePipConfig()
        }
    }

    KeepScreenOnEffect(enabled = !inPipMode)
    ScreenOrientationEffect(
        orientation = if (settings.layout.landscape) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        },
        restoreOnDispose = true,
        enabled = !inPipMode,
    )

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        viewModel.restartSource()
    }

    // Prompt for BLUETOOTH_CONNECT on Android 12+ when an adapter is configured and permission is missing
    LaunchedEffect(settings.simulate, settings.deviceAddress, inPipMode) {
        if (!inPipMode &&
            !settings.simulate &&
            settings.deviceAddress != null &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            !viewModel.hasBluetoothPermission()
        ) {
            permissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
        }
    }

    // 60+ FPS frame loop driving gauge easing, hysteresis, and 3s trail
    LaunchedEffect(engine) {
        var firstNanos = -1L
        var lastNanos = -1L
        while (true) {
            withFrameNanos { frameNanos ->
                if (firstNanos < 0L) {
                    firstNanos = frameNanos
                    lastNanos = frameNanos
                }
                val nowMs = (frameNanos - firstNanos) / 1_000_000L
                val dtSec = ((frameNanos - lastNanos) / 1e9).coerceIn(0.0, 0.1)
                lastNanos = frameNanos

                if (engine.tick(nowMs, dtSec)) {
                    glowState = engine.glow
                }
                frameTick.longValue = frameNanos
            }
        }
    }

    val statusDotColor = when (status.tone) {
        LiveStatusTone.GOLD -> AppColors.Gold
        LiveStatusTone.GREEN -> AppColors.Green
        LiveStatusTone.YELLOW -> AppColors.Yellow
        LiveStatusTone.NEUTRAL -> AppColors.TextTertiary
    }

    if (inPipMode) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(AppColors.Background),
        ) {
            LiveLayoutView(
                layout = settings.layout,
                engine = engine,
                glow = glowState,
                frameTick = frameTick,
                inPipMode = true,
            )
            // Subtle connection indicator dot in the corner
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(7.dp)
                    .shadow(4.dp, CircleShape, ambientColor = statusDotColor, spotColor = statusDotColor)
                    .background(statusDotColor, CircleShape),
            )
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Header bar: Back | Status Pill | PiP | Tune settings
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onNavigateBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBackIos,
                    contentDescription = "Back",
                    tint = AppColors.Gold,
                    modifier = Modifier.size(20.dp),
                )
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(enabled = status.canRetry || status.openSettingsOnTap) {
                        when {
                            status.openSettingsOnTap -> onOpenSettings()
                            status.canRetry -> {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                                    !viewModel.hasBluetoothPermission()
                                ) {
                                    permissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                                } else {
                                    viewModel.restartSource()
                                }
                            }
                        }
                    }
                    .padding(vertical = 8.dp, horizontal = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .shadow(6.dp, CircleShape, ambientColor = statusDotColor, spotColor = statusDotColor)
                        .background(statusDotColor, CircleShape),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = status.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = AppColors.TextSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            if (pipController?.isPipSupported == true) {
                IconButton(onClick = { pipController.enterPip() }) {
                    Icon(
                        imageVector = Icons.Rounded.PictureInPictureAlt,
                        contentDescription = "Picture-in-Picture overlay",
                        tint = AppColors.Gold,
                    )
                }
            }

            IconButton(onClick = onOpenSettings) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = "Live settings",
                    tint = AppColors.Gold,
                )
            }
        }

        // Scaled gauge layout fills remaining space
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .onGloballyPositioned { coords ->
                    val b = coords.boundsInWindow()
                    val rect = Rect(
                        b.left.roundToInt(),
                        b.top.roundToInt(),
                        b.right.roundToInt(),
                        b.bottom.roundToInt(),
                    )
                    if (rect != gaugeBounds) {
                        gaugeBounds = rect
                    }
                },
        ) {
            LiveLayoutView(
                layout = settings.layout,
                engine = engine,
                glow = glowState,
                frameTick = frameTick,
            )
        }
    }
}
