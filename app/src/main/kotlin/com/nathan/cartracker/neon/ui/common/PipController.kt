package com.nathan.cartracker.neon.ui.common

import android.app.PictureInPictureParams
import android.content.pm.PackageManager
import android.graphics.Rect
import android.os.Build
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.roundToInt

/**
 * Coordinates Android Picture-in-Picture (PiP) transitions for the Live Engine
 * Gauges screen without recreating the Activity or dropping active OBD links.
 */
class PipController(
    private val activity: ComponentActivity,
) {
    val isPipSupported: Boolean =
        activity.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)

    private val _isInPipMode = MutableStateFlow(activity.isInPictureInPictureMode)
    val isInPipMode: StateFlow<Boolean> = _isInPipMode.asStateFlow()

    private var livePipEnabled: Boolean = false
    private var aspectRatio: Rational = DEFAULT_ASPECT_RATIO
    private var sourceRectHint: Rect? = null

    fun setLivePipConfig(
        enabled: Boolean,
        aspectRatio: Rational,
        sourceRectHint: Rect?,
    ) {
        livePipEnabled = enabled
        this.aspectRatio = clampAspectRatio(aspectRatio)
        this.sourceRectHint = sourceRectHint?.takeIf { !it.isEmpty }
        applyAutoEnterParams()
    }

    fun clearLivePipConfig() {
        livePipEnabled = false
        sourceRectHint = null
        applyAutoEnterParams()
    }

    fun enterPip(): Boolean {
        if (!isPipSupported || activity.isInPictureInPictureMode) return false
        return runCatching {
            activity.enterPictureInPictureMode(buildParams(autoEnter = livePipEnabled))
        }.getOrDefault(false)
    }

    /** Fallback for Android 8-11 where setAutoEnterEnabled is not available. */
    fun onUserLeaveHint() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S &&
            livePipEnabled &&
            !activity.isInPictureInPictureMode
        ) {
            enterPip()
        }
    }

    fun onPipModeChanged(inPipMode: Boolean) {
        _isInPipMode.value = inPipMode
    }

    private fun applyAutoEnterParams() {
        if (!isPipSupported) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                activity.setPictureInPictureParams(buildParams(autoEnter = livePipEnabled))
            }
        }
    }

    private fun buildParams(autoEnter: Boolean): PictureInPictureParams {
        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(aspectRatio)
        sourceRectHint?.let { builder.setSourceRectHint(it) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(autoEnter)
            builder.setSeamlessResizeEnabled(true)
        }
        return builder.build()
    }

    companion object {
        private val DEFAULT_ASPECT_RATIO = Rational(3, 2)
        private const val MIN_RATIO = 0.50
        private const val MAX_RATIO = 2.30

        /** Clamps any aspect ratio safely inside Android's PiP bounds (0.4184 .. 2.39). */
        fun clampAspectRatio(raw: Rational): Rational {
            if (raw.numerator <= 0 || raw.denominator <= 0) return DEFAULT_ASPECT_RATIO
            val value = raw.toDouble()
            if (!value.isFinite()) return DEFAULT_ASPECT_RATIO
            val clamped = value.coerceIn(MIN_RATIO, MAX_RATIO)
            return Rational((clamped * 100.0).roundToInt(), 100)
        }
    }
}

val LocalPipController = staticCompositionLocalOf<PipController?> { null }
