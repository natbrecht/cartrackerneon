package com.nathan.cartracker.neon.ui.live

import android.graphics.Canvas
import android.util.Rational
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.withScale
import com.nathan.cartracker.neon.domain.model.LiveLayout
import com.nathan.cartracker.neon.ui.theme.AppColors
import com.nathan.cartracker.neon.ui.theme.OutfitFontFamily
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Ideal PiP window aspect ratio for each layout's compact floating arrangement,
 * guaranteed within Android's valid PiP bounds (0.42..2.39).
 */
fun LiveLayout.pipAspectRatio(): Rational {
    val (w, h) = pipDesignSize(this)
    return Rational(w.roundToInt(), h.roundToInt())
}

private fun fullDesignSize(layout: LiveLayout): Pair<Float, Float> = when (layout) {
    LiveLayout.A -> (264f + 16f) to (356f + 14f + 172f + 16f)
    LiveLayout.B -> (264f + 16f) to (282f + 14f + 282f + 16f)
    LiveLayout.C -> (264f + 16f) to (282f + 14f + 282f + 16f)
    LiveLayout.D -> (126f + 12f + 126f + 16f) to (540f + 16f)
    LiveLayout.G -> (264f + 16f) to (330f + 14f + 120f + 16f)
    LiveLayout.J -> (264f + 16f) to (360f + 16f + 30f + 16f)
    LiveLayout.K -> (264f + 16f) to (212f + 16f + 212f + 16f)
    LiveLayout.L -> (264f + 16f) to (300f + 14f + 120f + 16f)
    LiveLayout.M -> (264f + 16f) to (384f + 16f + 30f + 16f)
    LiveLayout.I -> (300f + 14f + 300f + 16f) to (30f + 10f + 236f + 16f)
}

internal fun pipDesignSize(layout: LiveLayout): Pair<Float, Float> = when (layout) {
    LiveLayout.A -> (240f + 10f + 200f + 16f) to (270f + 16f)
    LiveLayout.B -> (244f + 12f + 244f + 16f) to (236f + 16f)
    LiveLayout.C -> (246f + 12f + 246f + 16f) to (250f + 16f)
    LiveLayout.D -> (124f + 10f + 124f + 16f) to (270f + 16f)
    LiveLayout.G -> (264f + 10f + 126f + 16f) to (256f + 16f)
    LiveLayout.J -> (264f + 16f) to (284f + 16f)
    LiveLayout.K -> (288f + 16f) to (130f + 8f + 130f + 16f)
    LiveLayout.L -> (264f + 10f + 126f + 16f) to (256f + 16f)
    LiveLayout.M -> (264f + 16f) to (264f + 16f)
    LiveLayout.I -> (268f + 12f + 268f + 16f) to (236f + 16f)
}

/**
 * Renders any of the 10 live layouts at its exact design proportions, scaled
 * smoothly to fill the available viewport. When [inPipMode] is true, switches
 * to compact landscape/square arrangements optimized for small floating PiP windows.
 *
 * Reads [frameTick] strictly inside Canvas draw blocks for zero-recomposition 60+ FPS rendering.
 */
@Composable
fun LiveLayoutView(
    layout: LiveLayout,
    engine: LiveGaugeEngine,
    glow: GlowState,
    frameTick: State<Long>,
    modifier: Modifier = Modifier,
    inPipMode: Boolean = false,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val fonts = remember(context) { GaugeTypefaces(context) }

    val (designW, designH) = remember(layout, inPipMode) {
        if (inPipMode) pipDesignSize(layout) else fullDesignSize(layout)
    }

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        val availWPx = with(density) { maxWidth.toPx() }
        val availHPx = with(density) { maxHeight.toPx() }
        val pxPerUnit = min(availWPx / designW, availHPx / designH).coerceAtLeast(0.1f)
        val dpScale = pxPerUnit / density.density

        Box(
            modifier = Modifier.padding((8f * dpScale).dp),
            contentAlignment = Alignment.Center,
        ) {
            if (inPipMode) {
                PipGaugeContent(
                    layout = layout,
                    glow = glow,
                    dpScale = dpScale,
                    pxPerUnit = pxPerUnit,
                    engine = engine,
                    fonts = fonts,
                    frameTick = frameTick,
                )
            } else {
                FullGaugeContent(
                    layout = layout,
                    glow = glow,
                    dpScale = dpScale,
                    pxPerUnit = pxPerUnit,
                    engine = engine,
                    fonts = fonts,
                    frameTick = frameTick,
                )
            }
        }
    }
}

@Composable
private fun FullGaugeContent(
    layout: LiveLayout,
    glow: GlowState,
    dpScale: Float,
    pxPerUnit: Float,
    engine: LiveGaugeEngine,
    fonts: GaugeTypefaces,
    frameTick: State<Long>,
) {
    val gLoad = glow.load
    val gRpm = glow.rpm
    val both = glow.both

    when (layout) {
        LiveLayout.A -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            GaugeGlowCard(gLoad, 264f, 356f, dpScale, pxPerUnit, engine, frameTick) { c, s ->
                GaugeCanvasPainters.paintHorseshoe(
                    c, fonts, s, s.loadReading,
                    cx = 132f, cy = 170f, radius = 106f, width = 19f, sweep = 240f,
                    textY = 288f, textSize = 58f,
                )
            }
            Spacer(modifier = Modifier.height((14f * dpScale).dp))
            GaugeGlowCard(gRpm, 264f, 172f, dpScale, pxPerUnit, engine, frameTick) { c, s ->
                GaugeCanvasPainters.paintHBar(
                    c, fonts, s, s.rpmReading,
                    x = 22f, y = 84f, w = 220f, h = 34f, cx = 132f, textY = 60f, textSize = 46f,
                )
            }
        }

        LiveLayout.B -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            GaugeGlowCard(gLoad, 264f, 282f, dpScale, pxPerUnit, engine, frameTick) { c, s ->
                GaugeCanvasPainters.paintHorseshoe(
                    c, fonts, s, s.loadReading,
                    cx = 132f, cy = 140f, radius = 92f, width = 16f, sweep = 240f,
                    textY = 230f, textSize = 48f, needleWidth = 4.5f,
                )
            }
            Spacer(modifier = Modifier.height((14f * dpScale).dp))
            GaugeGlowCard(gRpm, 264f, 282f, dpScale, pxPerUnit, engine, frameTick) { c, s ->
                GaugeCanvasPainters.paintHorseshoe(
                    c, fonts, s, s.rpmReading,
                    cx = 132f, cy = 140f, radius = 92f, width = 16f, sweep = 240f,
                    textY = 230f, textSize = 48f, needleWidth = 4.5f,
                )
            }
        }

        LiveLayout.C -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            GaugeGlowCard(gLoad, 264f, 282f, dpScale, pxPerUnit, engine, frameTick) { c, s ->
                GaugeCanvasPainters.paintRing(c, fonts, s, s.loadReading, cx = 132f, cy = 146f, radius = 88f)
            }
            Spacer(modifier = Modifier.height((14f * dpScale).dp))
            GaugeGlowCard(gRpm, 264f, 282f, dpScale, pxPerUnit, engine, frameTick) { c, s ->
                GaugeCanvasPainters.paintRing(c, fonts, s, s.rpmReading, cx = 132f, cy = 146f, radius = 88f)
            }
        }

        LiveLayout.D -> Row(verticalAlignment = Alignment.CenterVertically) {
            GaugeGlowCard(gLoad, 126f, 540f, dpScale, pxPerUnit, engine, frameTick) { c, s ->
                GaugeCanvasPainters.paintTape(
                    c, fonts, s, s.loadReading,
                    cx = 61.5f, x = 38f, w = 47f, top = 112f, bottom = 488f,
                )
            }
            Spacer(modifier = Modifier.width((12f * dpScale).dp))
            GaugeGlowCard(gRpm, 126f, 540f, dpScale, pxPerUnit, engine, frameTick) { c, s ->
                GaugeCanvasPainters.paintTape(
                    c, fonts, s, s.rpmReading,
                    cx = 61.5f, x = 38f, w = 47f, top = 112f, bottom = 488f,
                )
            }
        }

        LiveLayout.G -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            GaugeGlowCard(both, 264f, 330f, dpScale, pxPerUnit, engine, frameTick) { c, s ->
                GaugeCanvasPainters.paintSweetMap(c, fonts, s, x = 42f, y = 16f, w = 204f, h = 276f)
            }
            Spacer(modifier = Modifier.height((14f * dpScale).dp))
            TilePair(gLoad, gRpm, dpScale, pxPerUnit, engine, fonts, frameTick)
        }

        LiveLayout.J -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            GaugeGlowCard(both, 264f, 360f, dpScale, pxPerUnit, engine, frameTick) { c, s ->
                GaugeCanvasPainters.paintDualDial(
                    c, fonts, s,
                    cx = 132f, cy = 170f, r1 = 112f, w1 = 17f, r2 = 84f, w2 = 13f, sweep = 240f,
                )
            }
            Spacer(modifier = Modifier.height((16f * dpScale).dp))
            SweetSpotChip(lit = both, dpScale = dpScale)
        }

        LiveLayout.K -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            GaugeGlowCard(gLoad, 264f, 212f, dpScale, pxPerUnit, engine, frameTick) { c, s ->
                GaugeCanvasPainters.paintHBar(
                    c, fonts, s, s.loadReading,
                    x = 22f, y = 118f, w = 220f, h = 44f, cx = 132f, textY = 94f, textSize = 62f, label = true,
                )
            }
            Spacer(modifier = Modifier.height((16f * dpScale).dp))
            GaugeGlowCard(gRpm, 264f, 212f, dpScale, pxPerUnit, engine, frameTick) { c, s ->
                GaugeCanvasPainters.paintHBar(
                    c, fonts, s, s.rpmReading,
                    x = 22f, y = 118f, w = 220f, h = 44f, cx = 132f, textY = 94f, textSize = 62f, label = true,
                )
            }
        }

        LiveLayout.L -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            GaugeGlowCard(both, 264f, 300f, dpScale, pxPerUnit, engine, frameTick) { c, s ->
                GaugeCanvasPainters.paintSpiritLevel(c, fonts, s, cx = 132f, cy = 148f, radius = 128f)
            }
            Spacer(modifier = Modifier.height((14f * dpScale).dp))
            TilePair(gLoad, gRpm, dpScale, pxPerUnit, engine, fonts, frameTick)
        }

        LiveLayout.M -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            GaugeGlowCard(both, 264f, 384f, dpScale, pxPerUnit, engine, frameTick) { c, s ->
                GaugeCanvasPainters.paintMirrored(c, fonts, s, cx = 132f, cy = 190f, radius = 118f, width = 17f)
            }
            Spacer(modifier = Modifier.height((16f * dpScale).dp))
            SweetSpotChip(lit = both, dpScale = dpScale)
        }

        LiveLayout.I -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            SweetSpotChip(lit = both, dpScale = dpScale)
            Spacer(modifier = Modifier.height((10f * dpScale).dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                GaugeGlowCard(gLoad, 300f, 236f, dpScale, pxPerUnit, engine, frameTick) { c, s ->
                    GaugeCanvasPainters.paintHorseshoe(
                        c, fonts, s, s.loadReading,
                        cx = 148f, cy = 118f, radius = 84f, width = 15f, sweep = 240f,
                        textY = 196f, textSize = 40f, needleWidth = 4.5f,
                    )
                }
                Spacer(modifier = Modifier.width((14f * dpScale).dp))
                GaugeGlowCard(gRpm, 300f, 236f, dpScale, pxPerUnit, engine, frameTick) { c, s ->
                    GaugeCanvasPainters.paintHorseshoe(
                        c, fonts, s, s.rpmReading,
                        cx = 148f, cy = 118f, radius = 84f, width = 15f, sweep = 240f,
                        textY = 196f, textSize = 40f, needleWidth = 4.5f,
                    )
                }
            }
        }
    }
}

@Composable
private fun PipGaugeContent(
    layout: LiveLayout,
    glow: GlowState,
    dpScale: Float,
    pxPerUnit: Float,
    engine: LiveGaugeEngine,
    fonts: GaugeTypefaces,
    frameTick: State<Long>,
) {
    val gLoad = glow.load
    val gRpm = glow.rpm
    val both = glow.both

    when (layout) {
        LiveLayout.A -> Row(verticalAlignment = Alignment.CenterVertically) {
            GaugeGlowCard(gLoad, 240f, 270f, dpScale, pxPerUnit, engine, frameTick) { c, s ->
                GaugeCanvasPainters.paintHorseshoe(
                    c, fonts, s, s.loadReading,
                    cx = 120f, cy = 122f, radius = 92f, width = 16f, sweep = 240f,
                    textY = 216f, textSize = 46f, needleWidth = 4.5f,
                )
            }
            Spacer(modifier = Modifier.width((10f * dpScale).dp))
            GaugeGlowCard(gRpm, 200f, 270f, dpScale, pxPerUnit, engine, frameTick) { c, s ->
                GaugeCanvasPainters.paintHBar(
                    c, fonts, s, s.rpmReading,
                    x = 16f, y = 148f, w = 168f, h = 34f, cx = 100f, textY = 114f, textSize = 44f, label = true,
                )
            }
        }

        LiveLayout.B -> Row(verticalAlignment = Alignment.CenterVertically) {
            GaugeGlowCard(gLoad, 244f, 236f, dpScale, pxPerUnit, engine, frameTick) { c, s ->
                GaugeCanvasPainters.paintHorseshoe(
                    c, fonts, s, s.loadReading,
                    cx = 122f, cy = 112f, radius = 84f, width = 15f, sweep = 240f,
                    textY = 194f, textSize = 40f, needleWidth = 4.5f,
                )
            }
            Spacer(modifier = Modifier.width((12f * dpScale).dp))
            GaugeGlowCard(gRpm, 244f, 236f, dpScale, pxPerUnit, engine, frameTick) { c, s ->
                GaugeCanvasPainters.paintHorseshoe(
                    c, fonts, s, s.rpmReading,
                    cx = 122f, cy = 112f, radius = 84f, width = 15f, sweep = 240f,
                    textY = 194f, textSize = 40f, needleWidth = 4.5f,
                )
            }
        }

        LiveLayout.C -> Row(verticalAlignment = Alignment.CenterVertically) {
            GaugeGlowCard(gLoad, 246f, 250f, dpScale, pxPerUnit, engine, frameTick) { c, s ->
                GaugeCanvasPainters.paintRing(c, fonts, s, s.loadReading, cx = 123f, cy = 125f, radius = 82f)
            }
            Spacer(modifier = Modifier.width((12f * dpScale).dp))
            GaugeGlowCard(gRpm, 246f, 250f, dpScale, pxPerUnit, engine, frameTick) { c, s ->
                GaugeCanvasPainters.paintRing(c, fonts, s, s.rpmReading, cx = 123f, cy = 125f, radius = 82f)
            }
        }

        LiveLayout.D -> Row(verticalAlignment = Alignment.CenterVertically) {
            GaugeGlowCard(gLoad, 124f, 270f, dpScale, pxPerUnit, engine, frameTick) { c, s ->
                GaugeCanvasPainters.paintTape(
                    c, fonts, s, s.loadReading,
                    cx = 62f, x = 39f, w = 46f, top = 90f, bottom = 250f,
                )
            }
            Spacer(modifier = Modifier.width((10f * dpScale).dp))
            GaugeGlowCard(gRpm, 124f, 270f, dpScale, pxPerUnit, engine, frameTick) { c, s ->
                GaugeCanvasPainters.paintTape(
                    c, fonts, s, s.rpmReading,
                    cx = 62f, x = 39f, w = 46f, top = 90f, bottom = 250f,
                )
            }
        }

        LiveLayout.G -> Row(verticalAlignment = Alignment.CenterVertically) {
            GaugeGlowCard(both, 264f, 256f, dpScale, pxPerUnit, engine, frameTick) { c, s ->
                GaugeCanvasPainters.paintSweetMap(c, fonts, s, x = 40f, y = 14f, w = 208f, h = 216f)
            }
            Spacer(modifier = Modifier.width((10f * dpScale).dp))
            TileStack(gLoad, gRpm, dpScale, pxPerUnit, engine, fonts, frameTick)
        }

        LiveLayout.J -> GaugeGlowCard(both, 264f, 284f, dpScale, pxPerUnit, engine, frameTick) { c, s ->
            GaugeCanvasPainters.paintDualDial(
                c, fonts, s,
                cx = 132f, cy = 136f, r1 = 104f, w1 = 16f, r2 = 78f, w2 = 12f, sweep = 240f,
            )
        }

        LiveLayout.K -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            GaugeGlowCard(gLoad, 288f, 130f, dpScale, pxPerUnit, engine, frameTick) { c, s ->
                GaugeCanvasPainters.paintHBar(
                    c, fonts, s, s.loadReading,
                    x = 20f, y = 78f, w = 248f, h = 32f, cx = 144f, textY = 58f, textSize = 44f, label = true,
                )
            }
            Spacer(modifier = Modifier.height((8f * dpScale).dp))
            GaugeGlowCard(gRpm, 288f, 130f, dpScale, pxPerUnit, engine, frameTick) { c, s ->
                GaugeCanvasPainters.paintHBar(
                    c, fonts, s, s.rpmReading,
                    x = 20f, y = 78f, w = 248f, h = 32f, cx = 144f, textY = 58f, textSize = 44f, label = true,
                )
            }
        }

        LiveLayout.L -> Row(verticalAlignment = Alignment.CenterVertically) {
            GaugeGlowCard(both, 264f, 256f, dpScale, pxPerUnit, engine, frameTick) { c, s ->
                GaugeCanvasPainters.paintSpiritLevel(c, fonts, s, cx = 132f, cy = 128f, radius = 114f)
            }
            Spacer(modifier = Modifier.width((10f * dpScale).dp))
            TileStack(gLoad, gRpm, dpScale, pxPerUnit, engine, fonts, frameTick)
        }

        LiveLayout.M -> GaugeGlowCard(both, 264f, 264f, dpScale, pxPerUnit, engine, frameTick) { c, s ->
            GaugeCanvasPainters.paintMirrored(c, fonts, s, cx = 132f, cy = 132f, radius = 108f, width = 16f)
        }

        LiveLayout.I -> Row(verticalAlignment = Alignment.CenterVertically) {
            GaugeGlowCard(gLoad, 268f, 236f, dpScale, pxPerUnit, engine, frameTick) { c, s ->
                GaugeCanvasPainters.paintHorseshoe(
                    c, fonts, s, s.loadReading,
                    cx = 134f, cy = 114f, radius = 84f, width = 15f, sweep = 240f,
                    textY = 194f, textSize = 40f, needleWidth = 4.5f,
                )
            }
            Spacer(modifier = Modifier.width((12f * dpScale).dp))
            GaugeGlowCard(gRpm, 268f, 236f, dpScale, pxPerUnit, engine, frameTick) { c, s ->
                GaugeCanvasPainters.paintHorseshoe(
                    c, fonts, s, s.rpmReading,
                    cx = 134f, cy = 114f, radius = 84f, width = 15f, sweep = 240f,
                    textY = 194f, textSize = 40f, needleWidth = 4.5f,
                )
            }
        }
    }
}

@Composable
private fun TilePair(
    gLoad: Boolean,
    gRpm: Boolean,
    dpScale: Float,
    pxPerUnit: Float,
    engine: LiveGaugeEngine,
    fonts: GaugeTypefaces,
    frameTick: State<Long>,
) {
    Row(horizontalArrangement = Arrangement.spacedBy((12f * dpScale).dp)) {
        GaugeGlowCard(gLoad, 126f, 120f, dpScale, pxPerUnit, engine, frameTick) { c, s ->
            GaugeCanvasPainters.paintTile(c, fonts, s, s.loadReading)
        }
        GaugeGlowCard(gRpm, 126f, 120f, dpScale, pxPerUnit, engine, frameTick) { c, s ->
            GaugeCanvasPainters.paintTile(c, fonts, s, s.rpmReading)
        }
    }
}

@Composable
private fun TileStack(
    gLoad: Boolean,
    gRpm: Boolean,
    dpScale: Float,
    pxPerUnit: Float,
    engine: LiveGaugeEngine,
    fonts: GaugeTypefaces,
    frameTick: State<Long>,
) {
    Column(verticalArrangement = Arrangement.spacedBy((16f * dpScale).dp)) {
        GaugeGlowCard(gLoad, 126f, 120f, dpScale, pxPerUnit, engine, frameTick) { c, s ->
            GaugeCanvasPainters.paintTile(c, fonts, s, s.loadReading)
        }
        GaugeGlowCard(gRpm, 126f, 120f, dpScale, pxPerUnit, engine, frameTick) { c, s ->
            GaugeCanvasPainters.paintTile(c, fonts, s, s.rpmReading)
        }
    }
}

@Composable
private fun GaugeGlowCard(
    lit: Boolean,
    designWidth: Float,
    designHeight: Float,
    dpScale: Float,
    pxPerUnit: Float,
    engine: LiveGaugeEngine,
    frameTick: State<Long>,
    paintFn: (Canvas, LiveGaugeEngine) -> Unit,
) {
    val borderColor by animateColorAsState(
        targetValue = if (lit) AppColors.Gold else AppColors.Gold.copy(alpha = 0.16f),
        animationSpec = tween(250),
        label = "glowCardBorder",
    )
    val borderWidth by animateDpAsState(
        targetValue = ((if (lit) 2f else 1.5f) * dpScale).dp,
        animationSpec = tween(250),
        label = "glowCardBorderW",
    )
    val shape = RoundedCornerShape((24f * dpScale).dp)

    Box(
        modifier = Modifier
            .size(width = (designWidth * dpScale).dp, height = (designHeight * dpScale).dp)
            .then(
                if (lit) {
                    Modifier.shadow(
                        elevation = (18f * dpScale).dp,
                        shape = shape,
                        ambientColor = AppColors.Gold,
                        spotColor = AppColors.Gold,
                    )
                } else {
                    Modifier
                },
            )
            .clip(shape)
            .background(AppColors.Surface)
            .border(borderWidth, borderColor, shape),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Reading frameTick inside the draw scope invalidates only draw phase!
            frameTick.value
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.withScale(pxPerUnit, pxPerUnit) {
                    paintFn(this, engine)
                }
            }
        }
    }
}

@Composable
fun SweetSpotChip(
    lit: Boolean,
    dpScale: Float,
) {
    val bgColor by animateColorAsState(
        targetValue = if (lit) AppColors.Gold else Color.Transparent,
        animationSpec = tween(250),
        label = "sweetSpotBg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (lit) AppColors.Gold else AppColors.SpiritRing,
        animationSpec = tween(250),
        label = "sweetSpotBorder",
    )
    val shape = RoundedCornerShape(999.dp)

    Box(
        modifier = Modifier
            .then(
                if (lit) {
                    Modifier.shadow(
                        elevation = (12f * dpScale).dp,
                        shape = shape,
                        ambientColor = AppColors.Gold,
                        spotColor = AppColors.Gold,
                    )
                } else {
                    Modifier
                },
            )
            .clip(shape)
            .background(bgColor)
            .border((1f * dpScale).coerceAtLeast(1f).dp, borderColor, shape)
            .padding(horizontal = (12f * dpScale).dp, vertical = (5f * dpScale).dp),
    ) {
        Text(
            text = "SWEET SPOT",
            fontFamily = OutfitFontFamily,
            fontSize = (11f * dpScale).sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (1.4f * dpScale).sp,
            color = if (lit) AppColors.TextOnGold else AppColors.TextTertiary,
        )
    }
}
