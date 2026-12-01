package com.nathan.cartracker.neon.ui.live

import android.content.Context
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.withClip
import com.nathan.cartracker.neon.R
import com.nathan.cartracker.neon.domain.model.GaugeConfig
import com.nathan.cartracker.neon.domain.model.Zone
import com.nathan.cartracker.neon.ui.theme.AppColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/**
 * Cached Outfit typefaces for zero-allocation Canvas text rendering in live gauges.
 */
class GaugeTypefaces(context: Context) {
    val regular: Typeface = ResourcesCompat.getFont(context, R.font.outfit_regular) ?: Typeface.DEFAULT
    val semiBold: Typeface = ResourcesCompat.getFont(context, R.font.outfit_semibold) ?: Typeface.DEFAULT_BOLD
    val bold: Typeface = ResourcesCompat.getFont(context, R.font.outfit_bold) ?: Typeface.DEFAULT_BOLD
    val extraBold: Typeface = ResourcesCompat.getFont(context, R.font.outfit_extrabold) ?: Typeface.DEFAULT_BOLD
}

/**
 * All 9 live gauge painters matching `lib/live/gauges.dart` in design coordinates.
 * Angles: 0° = 12 o'clock, clockwise positive.
 */
object GaugeCanvasPainters {

    private enum class TextAnchor { START, MIDDLE, END }

    private val goldArgb = AppColors.Gold.toArgb()
    private val greenArgb = AppColors.Green.toArgb()
    private val yellowArgb = AppColors.Yellow.toArgb()
    private val yellow85Argb = AppColors.Yellow.copy(alpha = 0.85f).toArgb()
    private val trackArgb = AppColors.GaugeTrack.toArgb()
    private val railTrackArgb = AppColors.GaugeRailTrack.toArgb()
    private val surfaceArgb = AppColors.Surface.toArgb()
    private val text2Argb = AppColors.TextSecondary.toArgb()
    private val text3Argb = AppColors.TextTertiary.toArgb()
    private val tickArgb = AppColors.GaugeTick.toArgb()
    private val whiteArgb = Color.White.toArgb()

    private fun polarX(cx: Float, r: Float, deg: Float): Float =
        cx + r * sin(deg * PI / 180.0).toFloat()

    private fun polarY(cy: Float, r: Float, deg: Float): Float =
        cy - r * cos(deg * PI / 180.0).toFloat()

    private fun strokePaint(
        color: Int,
        width: Float,
        cap: Paint.Cap = Paint.Cap.BUTT,
    ) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.STROKE
        strokeWidth = width
        strokeCap = cap
    }

    private fun fillPaint(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.FILL
    }

    private fun glowStrokePaint(width: Float) =
        strokePaint(AppColors.Gold.copy(alpha = 0.95f).toArgb(), width, Paint.Cap.ROUND).apply {
            maskFilter = BlurMaskFilter(5f, BlurMaskFilter.Blur.NORMAL)
        }

    private fun glowFillPaint() =
        fillPaint(AppColors.Gold.copy(alpha = 0.95f).toArgb()).apply {
            maskFilter = BlurMaskFilter(6f, BlurMaskFilter.Blur.NORMAL)
        }

    private fun drawArcDeg(
        c: Canvas,
        cx: Float,
        cy: Float,
        r: Float,
        startDeg: Float,
        endDeg: Float,
        paint: Paint,
    ) {
        var a0 = startDeg
        var a1 = endDeg
        if (a1 < a0) {
            val tmp = a0
            a0 = a1
            a1 = tmp
        }
        if (a1 - a0 < 0.01f) return
        val rect = RectF(cx - r, cy - r, cx + r, cy + r)
        c.drawArc(rect, a0 - 90f, a1 - a0, false, paint)
    }

    private fun drawZoneArcs(
        c: Canvas,
        g: GaugeConfig,
        cx: Float,
        cy: Float,
        r: Float,
        w: Float,
        ang: (Double) -> Float,
        trackColor: Int = trackArgb,
    ) {
        drawArcDeg(c, cx, cy, r, ang(g.min), ang(g.max), strokePaint(trackColor, w, Paint.Cap.ROUND))
        val yellow = strokePaint(yellow85Argb, w)
        drawArcDeg(c, cx, cy, r, ang(g.yellowLow), ang(g.greenLow), yellow)
        drawArcDeg(c, cx, cy, r, ang(g.greenHigh), ang(g.yellowHigh), yellow)
        drawArcDeg(c, cx, cy, r, ang(g.greenLow), ang(g.greenHigh), strokePaint(greenArgb, w))
    }

    private fun textPaint(
        typeface: Typeface,
        size: Float,
        color: Int,
        letterSpacingPx: Float = 0f,
    ) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.typeface = typeface
        textSize = size
        this.color = color
        if (letterSpacingPx != 0f && size > 0f) {
            letterSpacing = letterSpacingPx / size
        }
    }

    private fun drawSingleText(
        c: Canvas,
        text: String,
        x: Float,
        y: Float,
        paint: Paint,
        anchor: TextAnchor = TextAnchor.MIDDLE,
    ) {
        val w = paint.measureText(text)
        val dx = when (anchor) {
            TextAnchor.START -> 0f
            TextAnchor.MIDDLE -> w / 2f
            TextAnchor.END -> w
        }
        c.drawText(text, x - dx, y, paint)
    }

    private fun drawValue(
        c: Canvas,
        fonts: GaugeTypefaces,
        x: Float,
        y: Float,
        size: Float,
        number: String,
        unit: String,
        color: Int = whiteArgb,
        anchor: TextAnchor = TextAnchor.MIDDLE,
        unitSize: Float? = null,
    ) {
        val numPaint = textPaint(fonts.extraBold, size, color, letterSpacingPx = -1f)
        val unitPaint = textPaint(fonts.semiBold, unitSize ?: (size * 0.36f), text2Argb)
        val unitText = "\u2009$unit"
        val numW = numPaint.measureText(number)
        val unitW = unitPaint.measureText(unitText)
        val totalW = numW + unitW
        val startX = when (anchor) {
            TextAnchor.START -> x
            TextAnchor.MIDDLE -> x - totalW / 2f
            TextAnchor.END -> x - totalW
        }
        c.drawText(number, startX, y, numPaint)
        c.drawText(unitText, startX + numW, y, unitPaint)
    }

    private fun drawLabel(
        c: Canvas,
        fonts: GaugeTypefaces,
        x: Float,
        y: Float,
        text: String,
        anchor: TextAnchor = TextAnchor.MIDDLE,
        size: Float = 12f,
    ) {
        drawSingleText(c, text, x, y, textPaint(fonts.bold, size, text3Argb, letterSpacingPx = 2f), anchor)
    }

    private fun drawAxisText(
        c: Canvas,
        fonts: GaugeTypefaces,
        x: Float,
        y: Float,
        text: String,
        anchor: TextAnchor = TextAnchor.MIDDLE,
    ) {
        drawSingleText(c, text, x, y, textPaint(fonts.regular, 10f, tickArgb), anchor)
    }

    /** Dashed gold scale label, shown only while configuring. */
    private fun drawCfgLabel(
        c: Canvas,
        fonts: GaugeTypefaces,
        x: Float,
        y: Float,
        text: String,
        anchor: TextAnchor = TextAnchor.MIDDLE,
    ) {
        val w = text.length * 7.6f + 14f
        val x0 = when (anchor) {
            TextAnchor.START -> x
            TextAnchor.MIDDLE -> x - w / 2f
            TextAnchor.END -> x - w
        }
        val rect = RectF(x0, y - 15f, x0 + w, y + 6f)
        c.drawRoundRect(rect, 6f, 6f, fillPaint(AppColors.Gold.copy(alpha = 0.07f).toArgb()))
        val dashPaint = strokePaint(goldArgb, 1f).apply {
            pathEffect = DashPathEffect(floatArrayOf(3f, 3f), 0f)
        }
        c.drawRoundRect(rect, 6f, 6f, dashPaint)
        drawSingleText(c, text, x0 + w / 2f, y, textPaint(fonts.semiBold, 13f, goldArgb))
    }

    private fun drawBead(
        c: Canvas,
        px: Float,
        py: Float,
        r: Float,
        glow: Boolean,
        opacity: Float,
    ) {
        if (glow) c.drawCircle(px, py, r + 2f, glowFillPaint())
        val baseColor = if (glow) AppColors.Gold else Color.White
        c.drawCircle(px, py, r, fillPaint(baseColor.copy(alpha = opacity).toArgb()))
        c.drawCircle(px, py, r, strokePaint(surfaceArgb, 2.5f))
    }

    private fun zoneColorArgb(z: Zone): Int = when (z) {
        Zone.GREEN -> goldArgb
        Zone.YELLOW -> yellowArgb
        Zone.NEUTRAL -> whiteArgb
    }

    // ---------------------------------------------------------------- gauges

    /** Needle gauge over [sweep] degrees, opening at the bottom (drafts A, B, I). */
    fun paintHorseshoe(
        c: Canvas,
        fonts: GaugeTypefaces,
        s: LiveGaugeEngine,
        r: GaugeReading,
        cx: Float,
        cy: Float,
        radius: Float,
        width: Float,
        sweep: Float,
        textY: Float,
        textSize: Float,
        needleWidth: Float = 5f,
    ) {
        val g = r.cfg
        val a0 = -sweep / 2f
        val a1 = sweep / 2f
        fun ang(v: Double): Float = a0 + (a1 - a0) * g.fraction(v).toFloat()

        drawZoneArcs(c, g, cx, cy, radius, width, ::ang)

        val tickPaint = strokePaint(tickArgb, 2f, Paint.Cap.ROUND)
        for (v in listOf(g.yellowLow, g.greenLow, g.greenHigh, g.yellowHigh)) {
            val a = ang(v)
            val rOuter = radius - width / 2f - 5f
            val rInner = radius - width / 2f - 13f
            c.drawLine(polarX(cx, rOuter, a), polarY(cy, rOuter, a), polarX(cx, rInner, a), polarY(cy, rInner, a), tickPaint)
        }

        if (s.showLabels) {
            val sx = polarX(cx, radius, a0)
            val sy = polarY(cy, radius, a0)
            val ex = polarX(cx, radius, a1)
            val ey = polarY(cy, radius, a1)
            drawCfgLabel(c, fonts, sx + 2f, sy + 30f, g.scaleLabel(g.min), TextAnchor.END)
            drawCfgLabel(c, fonts, ex - 2f, ey + 30f, g.scaleLabel(g.max), TextAnchor.START)
            drawCfgLabel(c, fonts, cx, cy - radius - width / 2f - 8f, g.scaleLabel((g.min + g.max) / 2.0))
        }

        val a = ang(r.value)
        val tipR = radius - width / 2f - 6f
        val tipX = polarX(cx, tipR, a)
        val tipY = polarY(cy, tipR, a)
        val tailX = polarX(cx, -10f, a)
        val tailY = polarY(cy, -10f, a)

        if (r.glow) {
            c.drawLine(tailX, tailY, tipX, tipY, glowStrokePaint(needleWidth + 2f))
        }
        val needleAlpha = if (g.isOutside(r.value)) 0.45f else 1f
        c.drawLine(
            tailX,
            tailY,
            tipX,
            tipY,
            strokePaint(Color.White.copy(alpha = needleAlpha).toArgb(), needleWidth, Paint.Cap.ROUND),
        )
        c.drawCircle(cx, cy, 9f, fillPaint(whiteArgb))
        c.drawCircle(cx, cy, 5f, fillPaint(surfaceArgb))

        drawValue(c, fonts, cx, textY, textSize, g.format(r.value, relative = s.relative), g.unit)
        drawLabel(c, fonts, cx, textY + 26f, g.label)
    }

    /** Horizontal bar with a white marker (drafts A, K). */
    fun paintHBar(
        c: Canvas,
        fonts: GaugeTypefaces,
        s: LiveGaugeEngine,
        r: GaugeReading,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        cx: Float,
        textY: Float,
        textSize: Float,
        label: Boolean = false,
    ) {
        val g = r.cfg
        fun xOf(v: Double): Float = x + w * g.fraction(v).toFloat()

        val barRect = RectF(x, y, x + w, y + h)
        val barPath = Path().apply { addRoundRect(barRect, h / 3f, h / 3f, Path.Direction.CW) }
        c.withClip(barPath) {
            drawRect(barRect, fillPaint(trackArgb))
            val yellow = fillPaint(yellow85Argb)
            drawRect(xOf(g.yellowLow), y, xOf(g.greenLow), y + h, yellow)
            drawRect(xOf(g.greenHigh), y, xOf(g.yellowHigh), y + h, yellow)
            drawRect(xOf(g.greenLow), y, xOf(g.greenHigh), y + h, fillPaint(greenArgb))
        }

        if (s.showLabels) {
            drawCfgLabel(c, fonts, x, y + h + 26f, g.scaleLabel(g.min), TextAnchor.START)
            drawCfgLabel(c, fonts, x + w, y + h + 26f, g.scaleLabel(g.max), TextAnchor.END)
        }
        if (label) {
            drawLabel(c, fonts, x, 32f, g.label, TextAnchor.START)
        }

        val mx = xOf(r.value)
        val marker = RectF(mx - 3f, y - 8f, mx + 3f, y + h + 8f)
        if (r.glow) {
            val inflated = RectF(marker.left - 2f, marker.top - 2f, marker.right + 2f, marker.bottom + 2f)
            c.drawRoundRect(inflated, 5f, 5f, glowFillPaint())
        }
        val markerAlpha = if (g.isOutside(r.value)) 0.45f else 1f
        c.drawRoundRect(marker, 3f, 3f, fillPaint(Color.White.copy(alpha = markerAlpha).toArgb()))

        drawValue(c, fonts, cx, textY, textSize, g.format(r.value, relative = s.relative), g.unit)
    }

    /** Gold progress ring from 12 to 9 o'clock, zones on an outer rail (draft C). */
    fun paintRing(
        c: Canvas,
        fonts: GaugeTypefaces,
        s: LiveGaugeEngine,
        r: GaugeReading,
        cx: Float,
        cy: Float,
        radius: Float,
    ) {
        val g = r.cfg
        val sweep = 270f
        fun ang(v: Double): Float = sweep * g.fraction(v).toFloat()

        val rail = radius + 15f
        drawZoneArcs(c, g, cx, cy, rail, 5f, ::ang, trackColor = railTrackArgb)
        drawArcDeg(c, cx, cy, radius, 0f, sweep, strokePaint(trackArgb, 13f, Paint.Cap.ROUND))

        val a = max(ang(r.value), 0.5f)
        val progressPaint = strokePaint(whiteArgb, 13f, Paint.Cap.ROUND)
        if (g.isOutside(r.value)) {
            progressPaint.color = AppColors.Gold.copy(alpha = 0.5f).toArgb()
        } else {
            progressPaint.shader = LinearGradient(
                cx - radius,
                cy - radius,
                cx + radius,
                cy + radius,
                intArrayOf(0xFFFFF3B0.toInt(), 0xFFFFD700.toInt(), 0xFFB8860B.toInt()),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        drawArcDeg(c, cx, cy, radius, 0f, a, progressPaint)

        val headX = polarX(cx, radius, a)
        val headY = polarY(cy, radius, a)
        if (r.glow) c.drawCircle(headX, headY, 11f, glowFillPaint())
        c.drawCircle(headX, headY, 8.5f, fillPaint(whiteArgb))
        c.drawCircle(headX, headY, 8.5f, strokePaint(goldArgb, 3f))

        if (s.showLabels) {
            drawCfgLabel(c, fonts, polarX(cx, rail, 333f), polarY(cy, rail, 333f) + 5f, g.scaleLabel(g.min))
            drawCfgLabel(c, fonts, polarX(cx, rail, 300f), polarY(cy, rail, 300f) + 5f, g.scaleLabel(g.max))
        }

        val textSize = if (g.unit == "%") 50f else 42f
        drawValue(c, fonts, cx, cy + 16f, textSize, g.format(r.value, relative = s.relative), g.unit)
        drawLabel(c, fonts, cx, cy + 44f, g.label)
    }

    /** Tall vertical tape with a winged marker (draft D). */
    fun paintTape(
        c: Canvas,
        fonts: GaugeTypefaces,
        s: LiveGaugeEngine,
        r: GaugeReading,
        cx: Float,
        x: Float,
        w: Float,
        top: Float,
        bottom: Float,
    ) {
        val g = r.cfg
        fun yOf(v: Double): Float = bottom - (bottom - top) * g.fraction(v).toFloat()

        val tapeRect = RectF(x, top, x + w, bottom)
        val tapePath = Path().apply { addRoundRect(tapeRect, 14f, 14f, Path.Direction.CW) }
        c.withClip(tapePath) {
            drawRect(tapeRect, fillPaint(trackArgb))
            val yellow = fillPaint(yellow85Argb)
            drawRect(x, yOf(g.greenLow), x + w, yOf(g.yellowLow), yellow)
            drawRect(x, yOf(g.yellowHigh), x + w, yOf(g.greenHigh), yellow)
            drawRect(x, yOf(g.greenHigh), x + w, yOf(g.greenLow), fillPaint(greenArgb))
        }

        if (s.showLabels) {
            drawCfgLabel(c, fonts, cx, top - 10f, g.scaleLabel(g.max))
            drawCfgLabel(c, fonts, cx, bottom + 26f, g.scaleLabel(g.min))
        }

        val y = yOf(r.value)
        val marker = Path().apply {
            addRoundRect(RectF(x - 12f, y - 3.5f, x + w + 12f, y + 3.5f), 3.5f, 3.5f, Path.Direction.CW)
            moveTo(x - 20f, y - 8f)
            lineTo(x - 11f, y)
            lineTo(x - 20f, y + 8f)
            close()
            moveTo(x + w + 20f, y - 8f)
            lineTo(x + w + 11f, y)
            lineTo(x + w + 20f, y + 8f)
            close()
        }
        if (r.glow) c.drawPath(marker, glowFillPaint())
        val alpha = if (g.isOutside(r.value)) 0.45f else 1f
        c.drawPath(marker, fillPaint(Color.White.copy(alpha = alpha).toArgb()))

        val textSize = if (g.unit == "%") 40f else 32f
        drawValue(c, fonts, cx, 50f, textSize, g.format(r.value, relative = s.relative), g.unit, unitSize = 13f)
        drawLabel(c, fonts, cx, 72f, g.label)
    }

    /** Big number tile, coloured by zone (drafts G, L). */
    fun paintTile(
        c: Canvas,
        fonts: GaugeTypefaces,
        s: LiveGaugeEngine,
        r: GaugeReading,
    ) {
        val g = r.cfg
        val textSize = if (g.unit == "%") 40f else 34f
        drawValue(
            c = c,
            fonts = fonts,
            x = 61f,
            y = 62f,
            size = textSize,
            number = g.format(r.value, relative = s.relative),
            unit = g.unit,
            color = zoneColorArgb(r.zone),
            unitSize = 13f,
        )
        drawLabel(c, fonts, 61f, 90f, g.label)
    }

    /** Load (up) vs RPM (across) on the gauge scales with a 3 s trail (draft G). */
    fun paintSweetMap(
        c: Canvas,
        fonts: GaugeTypefaces,
        s: LiveGaugeEngine,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
    ) {
        val lc = s.loadConfig
        val rc = s.rpmConfig
        fun xOf(v: Double): Float = x + w * rc.fraction(v).toFloat()
        fun yOf(v: Double): Float = y + h - h * lc.fraction(v).toFloat()

        val grid = strokePaint(AppColors.GaugeGrid.toArgb(), 1f)
        for (i in 0..4) {
            c.drawLine(x + w * i / 4f, y, x + w * i / 4f, y + h, grid)
            c.drawLine(x, y + h * i / 4f, x + w, y + h * i / 4f, grid)
        }

        val yellowRect = RectF(xOf(rc.yellowLow), yOf(lc.yellowHigh), xOf(rc.yellowHigh), yOf(lc.yellowLow))
        c.drawRoundRect(yellowRect, 10f, 10f, fillPaint(AppColors.Yellow.copy(alpha = 0.10f).toArgb()))
        val yellowStroke = strokePaint(yellowArgb, 1f).apply {
            pathEffect = DashPathEffect(floatArrayOf(4f, 3f), 0f)
        }
        c.drawRoundRect(yellowRect, 10f, 10f, yellowStroke)

        val greenRect = RectF(xOf(rc.greenLow), yOf(lc.greenHigh), xOf(rc.greenHigh), yOf(lc.greenLow))
        c.drawRoundRect(greenRect, 8f, 8f, fillPaint(AppColors.Green.copy(alpha = 0.22f).toArgb()))
        c.drawRoundRect(greenRect, 8f, 8f, strokePaint(greenArgb, 1.5f))

        val rMid = (rc.min + rc.max) / 2.0
        val lMid = (lc.min + lc.max) / 2.0
        drawAxisText(c, fonts, xOf(rc.min), y + h + 16f, rc.scaleLabel(rc.min), TextAnchor.START)
        drawAxisText(c, fonts, xOf(rMid), y + h + 16f, rc.scaleLabel(rMid))
        drawAxisText(c, fonts, xOf(rc.max), y + h + 16f, "${rc.scaleLabel(rc.max)} rpm", TextAnchor.END)
        for (l in listOf(lc.min, lMid, lc.max)) {
            drawAxisText(c, fonts, x - 6f, yOf(l) + 3.5f, lc.scaleLabel(l), TextAnchor.END)
        }

        val trail = s.trail
        if (trail.size > 1) {
            val path = Path()
            val first = trail.first()
            path.moveTo(xOf(first.rpm), yOf(first.load))
            for (i in 1 until trail.size) {
                val p = trail[i]
                path.lineTo(xOf(p.rpm), yOf(p.load))
            }
            val trailPaint = strokePaint(Color.White.copy(alpha = 0.28f).toArgb(), 2.5f, Paint.Cap.ROUND).apply {
                strokeJoin = Paint.Join.ROUND
            }
            c.drawPath(path, trailPaint)
        }

        val both = s.bothInGreen
        val dotX = xOf(s.dispRpm)
        val dotY = yOf(s.dispLoad)
        val out = lc.isOutside(s.dispLoad) || rc.isOutside(s.dispRpm)
        if (both) c.drawCircle(dotX, dotY, 10f, glowFillPaint())
        val dotBase = if (both) AppColors.Gold else Color.White
        c.drawCircle(dotX, dotY, 8f, fillPaint(dotBase.copy(alpha = if (out) 0.5f else 1f).toArgb()))

        val badgeRect = RectF(x + 6f, y + 6f, x + 98f, y + 26f)
        c.drawRoundRect(badgeRect, 10f, 10f, fillPaint(if (both) goldArgb else trackArgb))
        drawSingleText(
            c = c,
            text = "SWEET SPOT",
            x = x + 52f,
            y = y + 20f,
            paint = textPaint(
                typeface = fonts.bold,
                size = 10f,
                color = if (both) AppColors.TextOnGold.toArgb() else text3Argb,
                letterSpacingPx = 1.3f,
            ),
        )
    }

    /** One dial: load on the outer ring, RPM on the inner (draft J). */
    fun paintDualDial(
        c: Canvas,
        fonts: GaugeTypefaces,
        s: LiveGaugeEngine,
        cx: Float,
        cy: Float,
        r1: Float,
        w1: Float,
        r2: Float,
        w2: Float,
        sweep: Float,
    ) {
        val rings = listOf(
            Triple(s.loadReading, r1, w1),
            Triple(s.rpmReading, r2, w2),
        )
        for ((reading, r, w) in rings) {
            val g = reading.cfg
            drawZoneArcs(c, g, cx, cy, r, w, { v -> -sweep / 2f + sweep * g.fraction(v).toFloat() })
        }
        for ((reading, r, w) in rings) {
            val g = reading.cfg
            val a = -sweep / 2f + sweep * g.fraction(reading.value).toFloat()
            drawBead(
                c = c,
                px = polarX(cx, r, a),
                py = polarY(cy, r, a),
                r = w / 2f + 4f,
                glow = reading.glow,
                opacity = if (g.isOutside(reading.value)) 0.45f else 1f,
            )
        }

        drawValue(c, fonts, cx, cy + 4f, 50f, s.loadConfig.format(s.dispLoad, relative = s.relative), s.loadConfig.unit)
        drawLabel(c, fonts, cx, cy + 26f, "LOAD")
        drawValue(c, fonts, cx, cy + 76f, 30f, s.rpmConfig.format(s.dispRpm, relative = s.relative), s.rpmConfig.unit)
        drawLabel(c, fonts, cx, cy + 96f, "RPM")
        drawLabel(c, fonts, 22f, cy + r1 * 0.5f + 76f, "OUTER · LOAD", TextAnchor.START, size = 10f)
        drawLabel(c, fonts, 242f, cy + r1 * 0.5f + 76f, "INNER · RPM", TextAnchor.END, size = 10f)

        if (s.showLabels) {
            drawCfgLabel(
                c,
                fonts,
                cx,
                22f,
                "${s.loadConfig.scaleLabel(s.loadConfig.min)}–${s.loadConfig.scaleLabel(s.loadConfig.max)}  ·  " +
                    "${s.rpmConfig.scaleLabel(s.rpmConfig.min)}–${s.rpmConfig.scaleLabel(s.rpmConfig.max)} rpm",
            )
        }
    }

    /** The sweet-spot map as a round bubble level (draft L). */
    fun paintSpiritLevel(
        c: Canvas,
        fonts: GaugeTypefaces,
        s: LiveGaugeEngine,
        cx: Float,
        cy: Float,
        radius: Float,
    ) {
        val lc = s.loadConfig
        val rc = s.rpmConfig
        val span = radius * 0.9f
        fun xOf(v: Double): Float = cx + span * (2f * rc.fraction(v).toFloat() - 1f)
        fun yOf(v: Double): Float = cy - span * (2f * lc.fraction(v).toFloat() - 1f)

        c.drawCircle(cx, cy, radius, fillPaint(AppColors.SpiritBackground.toArgb()))
        val circleClip = Path().apply { addCircle(cx, cy, radius, Path.Direction.CW) }
        c.withClip(circleClip) {
            val cross = strokePaint(AppColors.SpiritCrosshair.toArgb(), 1f)
            drawLine(cx, cy - radius, cx, cy + radius, cross)
            drawLine(cx - radius, cy, cx + radius, cy, cross)

            val yellowRect = RectF(xOf(rc.yellowLow), yOf(lc.yellowHigh), xOf(rc.yellowHigh), yOf(lc.yellowLow))
            drawRoundRect(yellowRect, 34f, 34f, fillPaint(AppColors.Yellow.copy(alpha = 0.10f).toArgb()))
            val yellowStroke = strokePaint(yellowArgb, 1f).apply {
                pathEffect = DashPathEffect(floatArrayOf(4f, 3f), 0f)
            }
            drawRoundRect(yellowRect, 34f, 34f, yellowStroke)

            val greenRect = RectF(xOf(rc.greenLow), yOf(lc.greenHigh), xOf(rc.greenHigh), yOf(lc.greenLow))
            drawRoundRect(greenRect, 26f, 26f, fillPaint(AppColors.Green.copy(alpha = 0.22f).toArgb()))
            drawRoundRect(greenRect, 26f, 26f, strokePaint(greenArgb, 1.5f))
        }

        c.drawCircle(cx, cy, radius - 1.5f, strokePaint(AppColors.SpiritRing.toArgb(), 3f))

        val hintPaint = textPaint(fonts.bold, 10f, tickArgb, letterSpacingPx = 1f)
        drawSingleText(c, "RPM →", cx + radius * 0.7f, cy + radius * 0.68f, hintPaint, TextAnchor.END)
        drawSingleText(c, "↑ LOAD", cx + 7f, cy - span + 6f, hintPaint, TextAnchor.START)

        if (s.showLabels) {
            drawCfgLabel(c, fonts, cx - span - 4f, cy + 26f, rc.scaleLabel(rc.min), TextAnchor.START)
            drawCfgLabel(c, fonts, cx + span + 4f, cy + 26f, rc.scaleLabel(rc.max), TextAnchor.END)
            drawCfgLabel(c, fonts, cx - 40f, cy - span + 12f, lc.scaleLabel(lc.max))
            drawCfgLabel(c, fonts, cx - 40f, cy + span - 2f, lc.scaleLabel(lc.min))
        }

        var dx = xOf(s.dispRpm) - cx
        var dy = yOf(s.dispLoad) - cy
        val dist = hypot(dx, dy)
        val limit = radius - 20f
        if (dist > limit && dist > 0f) {
            val ratio = limit / dist
            dx *= ratio
            dy *= ratio
        }
        val bx = cx + dx
        val by = cy + dy

        if (s.bothInGreen) {
            c.drawCircle(bx, by, 18f, glowFillPaint())
            c.drawCircle(bx, by, 16f, fillPaint(goldArgb))
        } else {
            val bubblePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    bx - 16f * 0.3f,
                    by - 16f * 0.4f,
                    16f * 1.4f,
                    whiteArgb,
                    0xFFAEB4BF.toInt(),
                    Shader.TileMode.CLAMP,
                )
            }
            c.drawCircle(bx, by, 16f, bubblePaint)
        }
        c.drawCircle(bx, by, 16f, strokePaint(Color.White.copy(alpha = 0.7f).toArgb(), 1.5f))
    }

    /** Load on the left half-circle, RPM on the right, both rising (draft M). */
    fun paintMirrored(
        c: Canvas,
        fonts: GaugeTypefaces,
        s: LiveGaugeEngine,
        cx: Float,
        cy: Float,
        radius: Float,
        width: Float,
    ) {
        val sides: List<Pair<GaugeReading, (Double) -> Float>> = listOf(
            s.loadReading to { v -> 195f + 150f * s.loadConfig.fraction(v).toFloat() },
            s.rpmReading to { v -> 165f - 150f * s.rpmConfig.fraction(v).toFloat() },
        )
        for ((reading, ang) in sides) {
            drawZoneArcs(c, reading.cfg, cx, cy, radius, width, ang)
        }

        c.drawLine(cx, cy - 46f, cx, cy + 46f, strokePaint(AppColors.MirroredDivider.toArgb(), 1.5f))

        drawValue(c, fonts, cx - 50f, cy + 12f, 44f, s.loadConfig.format(s.dispLoad, relative = s.relative), s.loadConfig.unit)
        drawLabel(c, fonts, cx - 50f, cy + 40f, "LOAD")
        drawValue(c, fonts, cx + 54f, cy + 10f, 32f, s.rpmConfig.format(s.dispRpm, relative = s.relative), s.rpmConfig.unit, unitSize = 12f)
        drawLabel(c, fonts, cx + 50f, cy + 40f, "RPM")

        if (s.showLabels) {
            val l0x = polarX(cx, radius, 195f)
            val l0y = polarY(cy, radius, 195f)
            val l1x = polarX(cx, radius, 345f)
            val l1y = polarY(cy, radius, 345f)
            drawCfgLabel(c, fonts, l0x - 4f, l0y + 30f, s.loadConfig.scaleLabel(s.loadConfig.min), TextAnchor.END)
            drawCfgLabel(c, fonts, l1x - 4f, l1y - 14f, s.loadConfig.scaleLabel(s.loadConfig.max), TextAnchor.END)
            drawCfgLabel(c, fonts, 2f * cx - l0x + 4f, l0y + 30f, s.rpmConfig.scaleLabel(s.rpmConfig.min), TextAnchor.START)
            drawCfgLabel(c, fonts, 2f * cx - l1x + 4f, l1y - 14f, s.rpmConfig.scaleLabel(s.rpmConfig.max), TextAnchor.START)
        }

        for ((reading, ang) in sides) {
            val a = ang(reading.value)
            drawBead(
                c = c,
                px = polarX(cx, radius, a),
                py = polarY(cy, radius, a),
                r = width / 2f + 4f,
                glow = reading.glow,
                opacity = if (reading.cfg.isOutside(reading.value)) 0.45f else 1f,
            )
        }
    }
}
