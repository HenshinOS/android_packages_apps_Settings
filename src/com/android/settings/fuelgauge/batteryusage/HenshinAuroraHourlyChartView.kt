/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.fuelgauge.batteryusage

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import androidx.core.content.ContextCompat
import com.android.settings.R
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * 24-hour battery level chart matching Concept B (Aurora Glass).
 *
 * Highlights real charging windows in translucent emerald with a top rail and lightning bolt icon,
 * draws a smooth dashed average curve when baseline data exists, and supports touch inspection.
 */
class HenshinAuroraHourlyChartView
@JvmOverloads
constructor(context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0) :
    View(context, attrs, defStyleAttr) {

    var onHourSelected: ((hour: Int, level: Int?, isCharging: Boolean) -> Unit)? = null

    private var levels: List<Int?> = List(24) { null }
    private var charging: List<Boolean> = List(24) { false }
    private var averageCurve: List<Float?> = List(24) { null }
    private var selectedHour: Int = -1
    private var touchDownX = 0f
    private var touchDownY = 0f

    private val density = resources.displayMetrics.density
    private val scaledDensity = resources.displayMetrics.scaledDensity

    private val cyanColor = ContextCompat.getColor(context, R.color.henshin_aurora_cyan)
    private val mintColor = ContextCompat.getColor(context, R.color.henshin_aurora_mint)
    private val chargeBgColor = ContextCompat.getColor(context, R.color.henshin_aurora_charge_bg)
    private val barTopColor = ContextCompat.getColor(context, R.color.henshin_aurora_bar_top)
    private val barBottomColor = ContextCompat.getColor(context, R.color.henshin_aurora_bar_bottom)

    private val gridPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ContextCompat.getColor(context, R.color.henshin_aurora_grid)
            strokeWidth = 1f * density
            style = Paint.Style.STROKE
        }

    private val axisTextPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ContextCompat.getColor(context, R.color.henshin_aurora_axis)
            textSize = 10.5f * scaledDensity
            textAlign = Paint.Align.RIGHT
        }

    private val xLabelPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ContextCompat.getColor(context, R.color.henshin_aurora_axis)
            textSize = 10.5f * scaledDensity
            textAlign = Paint.Align.LEFT
        }

    private val chargeWindowPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = chargeBgColor
            style = Paint.Style.FILL
        }

    private val chargeCapPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mintColor
            strokeWidth = 3f * density
            strokeCap = Paint.Cap.ROUND
            style = Paint.Style.STROKE
        }

    private val boltPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mintColor
            style = Paint.Style.FILL
        }

    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    private val barStrokePaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 0.7f * density
            color = adjustAlpha(ContextCompat.getColor(context, R.color.henshin_aurora_text_primary), 0.14f)
        }

    private val emptyTickPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = adjustAlpha(barTopColor, 0.24f)
            style = Paint.Style.FILL
        }

    private val averageCurvePaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = adjustAlpha(cyanColor, 0.78f)
            strokeWidth = 1.6f * density
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            pathEffect = DashPathEffect(floatArrayOf(5f * density, 4f * density), 0f)
        }

    private val focusLinePaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = adjustAlpha(cyanColor, 0.5f)
            strokeWidth = 1.2f * density
            style = Paint.Style.STROKE
        }

    private val barRect = RectF()
    private val boltPath = Path()
    private val curvePath = Path()

    fun setData(
        hourLevels: List<Int?>,
        hourCharging: List<Boolean>,
        avgLevels: List<Float?>,
    ) {
        levels = if (hourLevels.size == 24) hourLevels else List(24) { hourLevels.getOrNull(it) }
        charging =
            if (hourCharging.size == 24) hourCharging
            else List(24) { hourCharging.getOrNull(it) == true }
        averageCurve = if (avgLevels.size == 24) avgLevels else List(24) { avgLevels.getOrNull(it) }
        selectedHour = -1
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val axisWidth = 38f * density
        val topPad = 24f * density
        val bottomPad = 22f * density
        val leftPad = 2f * density
        val chartRight = w - axisWidth
        val chartBottom = h - bottomPad
        val chartHeight = (chartBottom - topPad).coerceAtLeast(1f)
        val chartWidth = (chartRight - leftPad).coerceAtLeast(1f)
        val slotW = chartWidth / 24f

        // 1. Emerald charging window backgrounds + top bar with lightning bolt.
        var idx = 0
        while (idx < 24) {
            if (!charging[idx]) {
                idx++
                continue
            }
            val start = idx
            while (idx < 24 && charging[idx]) idx++
            val end = idx // exclusive
            val winLeft = leftPad + start * slotW
            val winRight = leftPad + end * slotW
            val winTop = topPad - 6f * density
            canvas.drawRoundRect(
                winLeft,
                winTop,
                winRight,
                chartBottom,
                5f * density,
                5f * density,
                chargeWindowPaint,
            )

            val railY = topPad - 13f * density
            val cx = (winLeft + winRight) / 2f
            val span = winRight - winLeft
            if (span > 44f * density) {
                val gap = 9f * density
                canvas.drawLine(winLeft + 2f * density, railY, max(winLeft + 2f * density, cx - gap), railY, chargeCapPaint)
                canvas.drawLine(min(winRight - 2f * density, cx + gap), railY, winRight - 2f * density, railY, chargeCapPaint)
            }
            drawBolt(canvas, cx, railY, 6.2f * density)
        }

        // 2. Horizontal gridlines + right Y-axis labels.
        val textOffset = (axisTextPaint.descent() + axisTextPaint.ascent()) / 2f
        for (i in 0..2) {
            val fraction = i / 2f
            val y = topPad + chartHeight * fraction
            canvas.drawLine(leftPad, y, chartRight, y, gridPaint)
            val tickValue = 100 - i * 50
            canvas.drawText("$tickValue%", w - 2f * density, y - textOffset, axisTextPaint)
        }

        // 3. Optional subtle vertical highlight on tapped hour.
        if (selectedHour in 0..23) {
            val cx = leftPad + (selectedHour + 0.5f) * slotW
            canvas.drawLine(cx, topPad - 4f * density, cx, chartBottom, focusLinePaint)
        }

        // 4. 24 slim rounded hourly bars.
        val barW = max(slotW * 0.62f, 3f * density)
        val corner = min(barW / 2f, 3.5f * density)
        for (hour in 0 until 24) {
            val cx = leftPad + (hour + 0.5f) * slotW
            val level = levels[hour]
            val isCharging = charging[hour]
            if (level == null) {
                val tickH = 2.5f * density
                barRect.set(cx - barW / 2f, chartBottom - tickH, cx + barW / 2f, chartBottom)
                canvas.drawRoundRect(
                    barRect,
                    tickH / 2f,
                    tickH / 2f,
                    if (isCharging) {
                        emptyTickPaint.color = adjustAlpha(mintColor, 0.55f)
                        emptyTickPaint
                    } else {
                        emptyTickPaint.color = adjustAlpha(barTopColor, 0.24f)
                        emptyTickPaint
                    },
                )
                continue
            }

            val frac = (level.toFloat() / 100f).coerceIn(0.04f, 1f)
            val barH = max(chartHeight * frac, 5f * density)
            val top = chartBottom - barH
            barRect.set(cx - barW / 2f, top, cx + barW / 2f, chartBottom)

            if (isCharging) {
                barPaint.shader =
                    LinearGradient(
                        0f,
                        top,
                        0f,
                        chartBottom,
                        mintColor,
                        adjustAlpha(mintColor, 0.55f),
                        Shader.TileMode.CLAMP,
                    )
                canvas.drawRoundRect(barRect, corner, corner, barPaint)
            } else {
                val alphaBoost = if (hour == selectedHour) 1.0f else 0.82f
                barPaint.shader =
                    LinearGradient(
                        0f,
                        top,
                        0f,
                        chartBottom,
                        adjustAlpha(barTopColor, alphaBoost),
                        adjustAlpha(barBottomColor, 0.52f),
                        Shader.TileMode.CLAMP,
                    )
                canvas.drawRoundRect(barRect, corner, corner, barPaint)
                canvas.drawRoundRect(barRect, corner, corner, barStrokePaint)
            }
        }

        // 5. Smooth dashed average curve across real data points.
        val points =
            averageCurve.mapIndexedNotNull { hour, value ->
                if (value == null) null
                else {
                    val x = leftPad + (hour + 0.5f) * slotW
                    val y = chartBottom - chartHeight * (value / 100f).coerceIn(0f, 1f)
                    x to y
                }
            }
        if (points.size >= 4) {
            curvePath.reset()
            curvePath.moveTo(points.first().first, points.first().second)
            for (i in 1 until points.size) {
                val prev = points[i - 1]
                val curr = points[i]
                val midX = (prev.first + curr.first) / 2f
                curvePath.cubicTo(midX, prev.second, midX, curr.second, curr.first, curr.second)
            }
            canvas.drawPath(curvePath, averageCurvePaint)
        }

        // 6. X-axis labels at 00, 06, 12, 18.
        val labelY = h - 4f * density
        val ticks = listOf(0 to "00", 6 to "06", 12 to "12", 18 to "18")
        for ((hour, label) in ticks) {
            val x = leftPad + hour * slotW
            canvas.drawText(label, x, labelY, xLabelPaint)
        }
    }

    private fun drawBolt(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        boltPath.reset()
        boltPath.moveTo(cx + r * 0.16f, cy - r)
        boltPath.lineTo(cx - r * 0.52f, cy + r * 0.10f)
        boltPath.lineTo(cx - r * 0.02f, cy + r * 0.10f)
        boltPath.lineTo(cx - r * 0.18f, cy + r)
        boltPath.lineTo(cx + r * 0.52f, cy - r * 0.12f)
        boltPath.lineTo(cx + r * 0.02f, cy - r * 0.12f)
        boltPath.close()
        canvas.drawPath(boltPath, boltPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val axisWidth = 38f * density
        val leftPad = 2f * density
        val chartWidth = (width - axisWidth - leftPad).coerceAtLeast(1f)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                touchDownX = event.x
                touchDownY = event.y
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (abs(event.x - touchDownX) > 8f * density && abs(event.x - touchDownX) > abs(event.y - touchDownY)) {
                    parent?.requestDisallowInterceptTouchEvent(true)
                    selectHourAt(event.x, leftPad, chartWidth)
                    return true
                }
            }
            MotionEvent.ACTION_UP -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                if (abs(event.x - touchDownX) < 32f * density && abs(event.y - touchDownY) < 28f * density) {
                    selectHourAt(event.x, leftPad, chartWidth)
                    performClick()
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
            }
        }
        return super.onTouchEvent(event)
    }

    private fun selectHourAt(x: Float, leftPad: Float, chartWidth: Float) {
        val hour = (((x - leftPad) / chartWidth) * 24f).toInt().coerceIn(0, 23)
        selectedHour = hour
        invalidate()
        onHourSelected?.invoke(hour, levels[hour], charging[hour])
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    private fun adjustAlpha(color: Int, factor: Float): Int {
        val alpha = (Color.alpha(color) * factor).toInt().coerceIn(0, 255)
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))
    }
}
