/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.henshin.compose

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// The status bar as SystemUI draws it, with fixed signal and battery levels. The two apps do not
// share classes, so the shapes are kept the same as UnifiedStatusCluster of SystemUI by hand.
// Everything is in dp: the caller scales the canvas once, see [inDp].

internal const val CLUSTER_OFF = 0
internal const val CLUSTER_RING = 1
internal const val CLUSTER_HALO = 2
internal const val CLUSTER_PILL = 3

/** What the pictures show as the charge of the battery. */
private const val SAMPLE_LEVEL = 78
private const val SAMPLE_BARS = 3
private const val RING_SIZE = 22f

/** Draws with 1 dp as the unit. The block gets the width and height in dp. */
internal fun DrawScope.inDp(block: DrawScope.(width: Float, height: Float) -> Unit) {
    val scale = density
    val width = size.width / scale
    val height = size.height / scale
    withTransform({ scale(scale, scale, Offset.Zero) }) { block(width, height) }
}

/** The width of the cluster of [mode] when its ring is [size] dp high. */
internal fun clusterWidth(mode: Int, size: Float): Float =
    (if (mode == CLUSTER_PILL) 56f else RING_SIZE) * size / RING_SIZE

/** Draws the cluster of [mode] around the middle [cy], with its left edge at [left]. */
internal fun DrawScope.drawCluster(
    mode: Int,
    left: Float,
    cy: Float,
    size: Float,
    ink: Color,
    dark: Boolean,
) {
    val scale = size / RING_SIZE
    val height = if (mode == CLUSTER_PILL) 23f else RING_SIZE
    withTransform({
        translate(left, cy - height * scale / 2f)
        scale(scale, scale, Offset.Zero)
    }) {
        when (mode) {
            CLUSTER_RING -> drawRing(halo = false, ink, dark)
            CLUSTER_HALO -> drawRing(halo = true, ink, dark)
            CLUSTER_PILL -> drawPill(ink, dark)
        }
    }
}

private fun fluid(dark: Boolean, start: Offset, end: Offset) =
    Brush.linearGradient(
        if (dark) listOf(Color(0xFF10B981), Color(0xFF06B6D4), Color(0xFF22D3EE))
        else listOf(Color(0xFF059669), Color(0xFF0891B2)),
        start,
        end,
    )

private fun DrawScope.drawRing(halo: Boolean, ink: Color, dark: Boolean) {
    val center = Offset(11f, 11f)
    val radius = if (halo) 8.45f else 8.7f
    if (halo) {
        drawCircle(ink.copy(alpha = if (dark) .14f else .07f), 10.6f, center)
        drawCircle(
            ink.copy(alpha = if (dark) .22f else .12f),
            10.35f,
            center,
            style = Stroke(.5f),
        )
    }
    val stroke = Stroke(if (halo) 2.35f else 1.95f, cap = StrokeCap.Round)
    val topLeft = Offset(11f - radius, 11f - radius)
    val box = Size(radius * 2, radius * 2)
    drawArc(
        ink.copy(alpha = if (dark) .24f else .18f),
        150f,
        240f,
        false,
        topLeft,
        box,
        style = stroke,
    )
    val brush =
        if (halo) fluid(dark, Offset(11f - radius, 11f), Offset(11f + radius, 11f))
        else Brush.linearGradient(listOf(ink, ink))
    drawArc(brush, 150f, 240f * SAMPLE_LEVEL / 100f, false, topLeft, box, style = stroke)
    val lit = if (!halo) ink else if (dark) Color(0xFF22D3EE) else Color(0xFF0891B2)
    floatArrayOf(115f, 98.5f, 81.5f, 65f).forEachIndexed { i, degrees ->
        val angle = degrees * PI.toFloat() / 180f
        drawCircle(
            if (i < SAMPLE_BARS) lit else ink.copy(alpha = .28f),
            if (halo) 1.12f else 1f,
            Offset(11f + radius * cos(angle), 11f + radius * sin(angle)),
        )
    }
    drawWifi(11f, 13.75f, if (halo) 1.02f else .96f, ink, thick = halo)
}

private fun DrawScope.drawPill(ink: Color, dark: Boolean) {
    val bed = Size(54f, 21.2f)
    val corner = CornerRadius(10.6f)
    drawRoundRect(ink.copy(alpha = if (dark) .14f else .07f), Offset(.5f, .9f), bed, corner)
    drawRoundRect(
        ink.copy(alpha = if (dark) .24f else .14f),
        Offset(.5f, .9f),
        bed,
        corner,
        style = Stroke(.75f),
    )
    drawWifi(10.6f, 15.1f, 1.18f, ink, thick = true)
    for (i in 0 until 4) {
        drawCircle(
            if (i < SAMPLE_BARS) ink else ink.copy(alpha = .25f),
            1.42f,
            Offset(20f + i * 3.8f, 11.5f),
        )
    }
    val center = Offset(44.2f, 11.5f)
    val radius = 7.8f
    drawCircle(ink.copy(alpha = .2f), radius, center, style = Stroke(1.95f))
    drawArc(
        fluid(dark, Offset.Zero, Offset(56f, 23f)),
        -90f,
        360f * SAMPLE_LEVEL / 100f,
        false,
        Offset(center.x - radius, center.y - radius),
        Size(radius * 2, radius * 2),
        style = Stroke(1.95f, cap = StrokeCap.Round),
    )
    drawLabel("$SAMPLE_LEVEL", center.x, center.y, 6.9f, ink, 700, Paint.Align.CENTER)
}

/** The three arcs of Wi-Fi above a dot at [cx], [cy]. */
internal fun DrawScope.drawWifi(cx: Float, cy: Float, scale: Float, ink: Color, thick: Boolean) {
    val stroke = Stroke((if (thick) 1.15f else .92f) * scale, cap = StrokeCap.Round)
    for (radius in floatArrayOf(6.1f, 4.2f, 2.35f)) {
        val r = radius * scale
        drawArc(ink, -133f, 86f, false, Offset(cx - r, cy - r), Size(r * 2, r * 2), style = stroke)
    }
    drawCircle(ink, (if (thick) .92f else .78f) * scale, Offset(cx, cy))
}

/** The four bars of the mobile network, 14 dp wide, from [left]. */
internal fun DrawScope.drawSignal(left: Float, cy: Float, ink: Color) {
    floatArrayOf(4f, 6f, 8.5f, 11f).forEachIndexed { i, height ->
        drawRoundRect(
            if (i < SAMPLE_BARS) ink else ink.copy(alpha = .28f),
            Offset(left + i * 3.7f, cy + 5.5f - height),
            Size(2.7f, height),
            CornerRadius(1.35f),
        )
    }
}

/** The battery beside the icons when there is no cluster, 25 dp wide, for each status style. */
internal fun DrawScope.drawBattery(
    style: Int,
    left: Float,
    cy: Float,
    ink: Color,
    inkOnBattery: Color,
    dark: Boolean,
    percentInside: Boolean,
) {
    val box = Size(23f, 12f)
    val at = Offset(left, cy - 6f)
    val filled = Size(box.width * SAMPLE_LEVEL / 100f, box.height)
    val corner = CornerRadius(if (style == 1) 4f else if (style == 0) 6f else 3f)
    drawRoundRect(ink.copy(alpha = .3f), at, box, corner)
    if (style == 0) {
        drawRoundRect(
            fluid(dark, at, Offset(at.x + filled.width, at.y)),
            at,
            filled,
            corner,
        )
    } else {
        drawRoundRect(ink, at, filled, corner)
        drawRoundRect(ink, Offset(left + 23.8f, cy - 2f), Size(1.4f, 4f), CornerRadius(.7f))
    }
    if (percentInside) {
        val color = if (style == 0) Color.White else inkOnBattery
        drawLabel("$SAMPLE_LEVEL", left + 11.5f, cy, 9f, color, 700, Paint.Align.CENTER)
    }
}

/** An alarm clock, 12 dp wide, as an example of a system icon. */
internal fun DrawScope.drawAlarm(cx: Float, cy: Float, ink: Color) {
    val stroke = Stroke(1.3f, cap = StrokeCap.Round)
    drawCircle(ink, 4.6f, Offset(cx, cy + .6f), style = stroke)
    drawLine(ink, Offset(cx, cy + .8f), Offset(cx, cy - 1.8f), 1.2f, StrokeCap.Round)
    drawLine(ink, Offset(cx, cy + .8f), Offset(cx + 1.8f, cy + 1.6f), 1.2f, StrokeCap.Round)
    drawLine(ink, Offset(cx - 5.4f, cy - 3f), Offset(cx - 3.2f, cy - 5f), 1.3f, StrokeCap.Round)
    drawLine(ink, Offset(cx + 5.4f, cy - 3f), Offset(cx + 3.2f, cy - 5f), 1.3f, StrokeCap.Round)
}

/** A bell without sound, 12 dp wide, as an example of a system icon. */
internal fun DrawScope.drawSilent(cx: Float, cy: Float, ink: Color) {
    drawArc(ink, 180f, 180f, true, Offset(cx - 3.8f, cy - 4.8f), Size(7.6f, 7.6f))
    drawRect(ink, Offset(cx - 3.8f, cy - 1.1f), Size(7.6f, 3.4f))
    drawRoundRect(ink, Offset(cx - 5f, cy + 1.8f), Size(10f, 1.4f), CornerRadius(.7f))
    drawCircle(ink, 1.3f, Offset(cx, cy + 4.4f))
}

private val appColors = listOf(Color(0xFF34C759), Color(0xFF0A84FF), Color(0xFFFF9500))

/** The icon of the notification [index], [size] dp wide, from [left]. */
internal fun DrawScope.drawNotification(
    index: Int,
    left: Float,
    cy: Float,
    size: Float,
    ink: Color,
    inkOnIcon: Color,
    colored: Boolean,
) {
    val ground = if (colored) appColors[index % appColors.size] else ink
    val glyph = if (colored) Color.White else inkOnIcon
    val at = Offset(left, cy - size / 2)
    fun x(part: Float) = left + size * part
    fun y(part: Float) = at.y + size * part
    drawRoundRect(ground, at, Size(size, size), CornerRadius(size * .28f))
    val line = size * .1f
    when (index % 3) {
        0 -> {
            // A message.
            drawRoundRect(
                glyph,
                Offset(x(.22f), y(.26f)),
                Size(size * .56f, size * .38f),
                CornerRadius(size * .14f),
            )
            drawCircle(glyph, size * .08f, Offset(x(.34f), y(.7f)))
        }
        1 -> {
            // A letter.
            val stroke = Stroke(line)
            val box = Size(size * .56f, size * .42f)
            drawRoundRect(
                glyph,
                Offset(x(.22f), y(.29f)),
                box,
                CornerRadius(size * .08f),
                style = stroke,
            )
            drawLine(glyph, Offset(x(.24f), y(.33f)), Offset(x(.5f), y(.54f)), line)
            drawLine(glyph, Offset(x(.76f), y(.33f)), Offset(x(.5f), y(.54f)), line)
        }
        else -> {
            // A download.
            drawLine(glyph, Offset(x(.5f), y(.22f)), Offset(x(.5f), y(.6f)), line, StrokeCap.Round)
            drawLine(glyph, Offset(x(.34f), y(.46f)), Offset(x(.5f), y(.62f)), line, StrokeCap.Round)
            drawLine(glyph, Offset(x(.66f), y(.46f)), Offset(x(.5f), y(.62f)), line, StrokeCap.Round)
            drawLine(glyph, Offset(x(.28f), y(.77f)), Offset(x(.72f), y(.77f)), line, StrokeCap.Round)
        }
    }
}

private fun textPaint(size: Float, weight: Int) =
    Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply {
        textSize = size
        typeface = Typeface.create(Typeface.DEFAULT, weight, false)
        letterSpacing = -.01f
    }

internal fun labelWidth(text: String, size: Float, weight: Int): Float =
    textPaint(size, weight).measureText(text)

/** Draws [text] with its middle at [cy]. */
internal fun DrawScope.drawLabel(
    text: String,
    x: Float,
    cy: Float,
    size: Float,
    color: Color,
    weight: Int = 500,
    align: Paint.Align = Paint.Align.LEFT,
) {
    val paint = textPaint(size, weight)
    paint.textAlign = align
    paint.color = color.toArgb()
    // Digits are as high as capitals, so the middle does not depend on the text.
    val baseline = cy + size * .355f
    drawIntoCanvas { it.nativeCanvas.drawText(text, x, baseline, paint) }
}

/** The space of [this] as a band for the guides of the preview. */
internal fun DrawScope.drawBand(area: Rect, color: Color) {
    drawRect(color.copy(alpha = .28f), area.topLeft, area.size)
}
