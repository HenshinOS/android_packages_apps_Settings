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
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import com.android.settings.R
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * 210-degree semi-circular battery health arc gauge with fine outer ticks and a live dot marker.
 */
class HenshinArcGaugeView
@JvmOverloads
constructor(context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0) :
    View(context, attrs, defStyleAttr) {

    private var percent: Int? = null
    private var startColor = ContextCompat.getColor(context, R.color.henshin_aurora_amber)
    private var endColor = ContextCompat.getColor(context, R.color.henshin_aurora_amber)

    private val density = resources.displayMetrics.density
    private val scaledDensity = resources.displayMetrics.scaledDensity

    private val trackPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ContextCompat.getColor(context, R.color.henshin_aurora_progress_track)
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }

    private val activePaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }

    private val tickPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ContextCompat.getColor(context, R.color.henshin_label_secondary)
            strokeCap = Paint.Cap.ROUND
        }

    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    private val knobPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }

    private val valuePaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ContextCompat.getColor(context, R.color.henshin_label)
            textSize = 44f * scaledDensity
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

    private val labelPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ContextCompat.getColor(context, R.color.henshin_label_secondary)
            textSize = 11.5f * scaledDensity
            textAlign = Paint.Align.CENTER
        }

    private val arcRect = RectF()

    fun setState(value: Int?, arcStartColor: Int, arcEndColor: Int) {
        percent = value?.coerceIn(0, 100)
        startColor = arcStartColor
        endColor = arcEndColor
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val strokeW = 11f * density
        val tickOuterOffset = 18f * density
        val maxRadius = min(w / 2f - tickOuterOffset - 12f * density, h - 56f * density)
        val radius = maxRadius.coerceAtLeast(48f * density)
        val cx = w / 2f
        val cy = radius + tickOuterOffset + 10f * density

        trackPaint.strokeWidth = strokeW
        activePaint.strokeWidth = strokeW
        arcRect.set(cx - radius, cy - radius, cx + radius, cy + radius)

        // Outer fine radial ticks from 165 deg to 375 deg (210 deg sweep)
        val startDeg = 165f
        val sweepDeg = 210f
        val tickCount = 42
        for (i in 0..tickCount) {
            val isMajor = i % 7 == 0
            val angleRad = Math.toRadians((startDeg + sweepDeg * i / tickCount).toDouble())
            val innerR = radius + strokeW / 2f + 5f * density
            val outerR = innerR + (if (isMajor) 9f else 5.5f) * density
            tickPaint.strokeWidth = (if (isMajor) 1.5f else 1f) * density
            tickPaint.alpha = if (isMajor) 145 else 85
            canvas.drawLine(
                cx + (cos(angleRad) * innerR).toFloat(),
                cy + (sin(angleRad) * innerR).toFloat(),
                cx + (cos(angleRad) * outerR).toFloat(),
                cy + (sin(angleRad) * outerR).toFloat(),
                tickPaint,
            )
        }

        // Background track arc
        canvas.drawArc(arcRect, startDeg, sweepDeg, false, trackPaint)

        // Filled progress arc + marker dot
        val p = percent
        if (p != null && p > 0) {
            val fillSweep = sweepDeg * (p / 100f)
            val grad =
                android.graphics.LinearGradient(
                    cx - radius,
                    cy,
                    cx + radius,
                    cy - radius,
                    startColor,
                    endColor,
                    android.graphics.Shader.TileMode.CLAMP,
                )
            activePaint.shader = grad
            canvas.drawArc(arcRect, startDeg, fillSweep, false, activePaint)

            val endRad = Math.toRadians((startDeg + fillSweep).toDouble())
            val kx = cx + (cos(endRad) * radius).toFloat()
            val ky = cy + (sin(endRad) * radius).toFloat()

            glowPaint.color =
                Color.argb(95, Color.red(endColor), Color.green(endColor), Color.blue(endColor))
            canvas.drawCircle(kx, ky, 13f * density, glowPaint)
            knobPaint.color = Color.WHITE
            canvas.drawCircle(kx, ky, 6.2f * density, knobPaint)
            knobPaint.color = endColor
            knobPaint.style = Paint.Style.STROKE
            knobPaint.strokeWidth = 2f * density
            canvas.drawCircle(kx, ky, 6.2f * density, knobPaint)
            knobPaint.style = Paint.Style.FILL
        }

        // Hero percentage text inside the arc
        val display = p?.let { "$it%" } ?: "--"
        canvas.drawText(display, cx, cy - 12f * density, valuePaint)

        // Base 0% and 100% labels aligned below arc endpoints
        val leftRad = Math.toRadians(startDeg.toDouble())
        val rightRad = Math.toRadians((startDeg + sweepDeg).toDouble())
        val labelY = cy + (sin(leftRad) * radius).toFloat() + 20f * density
        canvas.drawText("0%", cx + (cos(leftRad) * radius).toFloat(), labelY, labelPaint)
        canvas.drawText("100%", cx + (cos(rightRad) * radius).toFloat(), labelY, labelPaint)
    }
}
