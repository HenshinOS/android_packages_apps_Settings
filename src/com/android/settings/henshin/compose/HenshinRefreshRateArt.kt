/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.henshin.compose

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp

/** The refresh rate as the status bar writes it. SystemUI has the same drawing. */
class RefreshRateArt {
    private val paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(null as Typeface?, 700, false)
        }
    private val cut = PorterDuffXfermode(PorterDuff.Mode.CLEAR)

    /** Draws in dp with the start at 0 and the feet of the digits at [BASELINE]. */
    fun draw(canvas: Canvas, style: Int, rate: Int, highest: Int, automatic: Boolean, tint: Int) {
        val saved = canvas.save()
        canvas.translate(0f, BASELINE)
        canvas.skew(-LEAN, 0f)
        paint.color = tint
        paint.style = Paint.Style.FILL
        when (style) {
            STYLE_LINES -> {
                val lit = if (rate <= 60) 1 else if (rate >= highest) 3 else 2
                for (index in 0 until 3) {
                    val left = index * 4.4f
                    paint.alpha = if (index < lit) 255 else 71
                    canvas.drawRoundRect(left, -10.8f, left + 2.6f, .1f, .8f, .8f, paint)
                }
                paint.color = tint
                digits(canvas, rate, 14.4f + DIGITS / 2)
                if (automatic) mark(canvas, 14.4f + DIGITS + 5f)
            }
            STYLE_BADGE -> {
                val top = -BASELINE + .4f
                val bottom = HEIGHT - BASELINE - .4f
                val layer = canvas.saveLayer(-3f, top, BADGE + 3f, bottom, null)
                canvas.drawRoundRect(0f, top, BADGE, bottom, 4f, 4f, paint)
                paint.xfermode = cut
                digits(canvas, rate, BADGE / 2, 13.5f, (top + bottom) / 2 + 4.8f)
                paint.xfermode = null
                canvas.restoreToCount(layer)
                unit(canvas, BADGE + 8f, automatic)
            }
            else -> {
                digits(canvas, rate, DIGITS / 2)
                unit(canvas, DIGITS + 7f, automatic)
            }
        }
        canvas.restoreToCount(saved)
    }

    private fun digits(canvas: Canvas, rate: Int, center: Float, size: Float = 15f, feet: Float = 0f) {
        paint.textSize = size
        paint.letterSpacing = -.03f
        paint.fontFeatureSettings = "tnum"
        canvas.drawText(rate.toString(), center, feet, paint)
    }

    private fun unit(canvas: Canvas, center: Float, automatic: Boolean) {
        if (automatic) mark(canvas, center)
        paint.textSize = 7.4f
        paint.letterSpacing = 0f
        canvas.drawText("HZ", center, 0f, paint)
    }

    private fun mark(canvas: Canvas, center: Float) {
        val y = -BASELINE + 4f
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = .9f
        canvas.drawCircle(center, y, 3.5f, paint)
        paint.style = Paint.Style.FILL
        paint.textSize = 5.6f
        paint.letterSpacing = 0f
        canvas.drawText("A", center, y + 2f, paint)
    }

    companion object {
        const val STYLE_CLASSIC = 0
        const val STYLE_LINES = 1
        const val STYLE_BADGE = 2

        const val HEIGHT = 16.5f
        private const val BASELINE = 13.5f
        private const val LEAN = .176f
        private const val DIGITS = 27f
        private const val BADGE = 32f

        fun width(style: Int): Float =
            when (style) {
                STYLE_LINES -> 52.9f
                STYLE_BADGE -> 48.5f
                else -> 42.5f
            }
    }
}

/** [RefreshRateArt] at [scale] times the size in the status bar. */
@Composable
internal fun RefreshRateSample(
    style: Int,
    rate: Int,
    highest: Int,
    automatic: Boolean,
    color: Color,
    scale: Float,
) {
    val art = remember { RefreshRateArt() }
    Canvas(
        Modifier.size(
            (RefreshRateArt.width(style) * scale).dp,
            (RefreshRateArt.HEIGHT * scale).dp,
        )
    ) {
        val canvas = drawContext.canvas.nativeCanvas
        val saved = canvas.save()
        canvas.scale(density * scale, density * scale)
        art.draw(canvas, style, rate, highest, automatic, color.toArgb())
        canvas.restoreToCount(saved)
    }
}
