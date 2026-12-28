/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.henshin

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import com.android.settings.R

/**
 * Four-zone cycle wear indicator (0 / 500 / 800 / 1000 / 1500+) with a live vertical marker pin.
 */
class HenshinCycleWearBarView
@JvmOverloads
constructor(context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0) :
    View(context, attrs, defStyleAttr) {

    private var cycles: Int = 0
    private val density = resources.displayMetrics.density
    private val scaledDensity = resources.displayMetrics.scaledDensity

    private val trackPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ContextCompat.getColor(context, R.color.henshin_aurora_progress_track)
            style = Paint.Style.FILL
        }

    private val zonePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    private val dividerPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ContextCompat.getColor(context, R.color.henshin_card)
            strokeWidth = 2f * density
            style = Paint.Style.STROKE
        }

    private val pinPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ContextCompat.getColor(context, R.color.henshin_label)
            strokeWidth = 3f * density
            strokeCap = Paint.Cap.ROUND
            style = Paint.Style.STROKE
        }

    private val pinBorderPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ContextCompat.getColor(context, R.color.henshin_card)
            strokeWidth = 6f * density
            strokeCap = Paint.Cap.ROUND
            style = Paint.Style.STROKE
        }

    private val labelPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ContextCompat.getColor(context, R.color.henshin_label_secondary)
            textSize = 11f * scaledDensity
            textAlign = Paint.Align.CENTER
        }

    private val rect = RectF()

    fun setCycleCount(value: Int) {
        cycles = value.coerceAtLeast(0)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        if (w <= 0f) return

        val barTop = 10f * density
        val barH = 10f * density
        val barBottom = barTop + barH
        val pad = 4f * density
        val left = pad
        val right = w - pad
        val span = (right - left).coerceAtLeast(1f)
        val radius = barH / 2f

        // Full pill track
        rect.set(left, barTop, right, barBottom)
        canvas.drawRoundRect(rect, radius, radius, trackPaint)

        // Four wear zones mapped across 0..1600 visual scale (0-500, 500-800, 800-1000, 1000-1500+)
        val maxScale = 1600f
        val zones =
            listOf(
                Triple(0f, 500f, Color.parseColor("#FF22C55E")),
                Triple(500f, 800f, Color.parseColor("#FFEAB308")),
                Triple(800f, 1000f, Color.parseColor("#FFF97316")),
                Triple(1000f, 1500f, Color.parseColor("#FFEF4444")),
            )

        val clipPath =
            android.graphics.Path().apply {
                addRoundRect(left, barTop, right, barBottom, radius, radius, android.graphics.Path.Direction.CW)
            }
        canvas.save()
        canvas.clipPath(clipPath)
        for ((s, e, color) in zones) {
            val zx1 = left + (s / maxScale) * span
            val zx2 = left + (e / maxScale) * span
            zonePaint.color = color
            canvas.drawRect(zx1, barTop, zx2, barBottom, zonePaint)
        }
        // Subtle zone separators
        for (mark in listOf(500f, 800f, 1000f)) {
            val x = left + (mark / maxScale) * span
            canvas.drawLine(x, barTop, x, barBottom, dividerPaint)
        }
        canvas.restore()

        // Marker pin at current real cycle count
        val pinFraction = (cycles.toFloat() / maxScale).coerceIn(0.01f, 0.99f)
        val pinX = left + pinFraction * span
        canvas.drawLine(pinX, barTop - 5f * density, pinX, barBottom + 5f * density, pinBorderPaint)
        canvas.drawLine(pinX, barTop - 5f * density, pinX, barBottom + 5f * density, pinPaint)

        // Axis ticks
        val labelY = barBottom + 22f * density
        val ticks =
            listOf(
                0f to "0",
                500f to "500",
                800f to "800",
                1000f to "1000",
                1500f to "1500+",
            )
        for ((mark, text) in ticks) {
            val x = left + (mark / maxScale) * span
            labelPaint.textAlign =
                when (mark) {
                    0f -> Paint.Align.LEFT
                    1500f -> Paint.Align.RIGHT
                    else -> Paint.Align.CENTER
                }
            canvas.drawText(text, x, labelY, labelPaint)
        }
    }
}
