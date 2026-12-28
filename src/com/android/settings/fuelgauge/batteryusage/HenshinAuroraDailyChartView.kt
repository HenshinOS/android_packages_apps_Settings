/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.fuelgauge.batteryusage

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import androidx.core.content.ContextCompat
import com.android.settings.R
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * Eight-day rounded bar chart matching Concept B (Aurora Glass).
 *
 * Selected day renders with a cyan-to-mint gradient, subtle glow, and a vertical guide line
 * rising toward the percentage callout. Days without measured records draw a slim baseline tick.
 */
class HenshinAuroraDailyChartView
@JvmOverloads
constructor(context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0) :
    View(context, attrs, defStyleAttr) {

    data class BarItem(val label: String, val percent: Int?)

    var onDaySelected: ((Int) -> Unit)? = null

    private var bars: List<BarItem> = emptyList()
    private var selectedIndex: Int = -1
    private var touchDownX = 0f
    private var touchDownY = 0f

    private val density = resources.displayMetrics.density
    private val scaledDensity = resources.displayMetrics.scaledDensity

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

    private val labelPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ContextCompat.getColor(context, R.color.henshin_aurora_axis)
            textSize = 10.5f * scaledDensity
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }

    private val selectedLabelPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ContextCompat.getColor(context, R.color.henshin_aurora_cyan)
            textSize = 10.5f * scaledDensity
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    private val barStrokePaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 0.9f * density
            color = adjustAlpha(ContextCompat.getColor(context, R.color.henshin_aurora_text_primary), 0.16f)
        }

    private val selectedBarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    private val guidePaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ContextCompat.getColor(context, R.color.henshin_aurora_cyan)
            strokeWidth = 1.4f * density
            style = Paint.Style.STROKE
        }

    private val emptyTickPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = adjustAlpha(ContextCompat.getColor(context, R.color.henshin_aurora_bar_top), 0.32f)
            style = Paint.Style.FILL
        }

    private val cyanColor = ContextCompat.getColor(context, R.color.henshin_aurora_cyan)
    private val mintColor = ContextCompat.getColor(context, R.color.henshin_aurora_mint)
    private val barTopColor = ContextCompat.getColor(context, R.color.henshin_aurora_bar_top)
    private val barBottomColor = ContextCompat.getColor(context, R.color.henshin_aurora_bar_bottom)

    private val barRect = RectF()
    private val glowRect = RectF()

    fun setData(items: List<BarItem>, selected: Int) {
        bars = items
        selectedIndex = selected.coerceIn(-1, items.lastIndex)
        invalidate()
    }

    fun setSelected(index: Int) {
        if (index in bars.indices && index != selectedIndex) {
            selectedIndex = index
            invalidate()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val axisWidth = 38f * density
        val topPad = 18f * density
        val bottomPad = 24f * density
        val leftPad = 2f * density
        val chartRight = w - axisWidth
        val chartBottom = h - bottomPad
        val chartHeight = (chartBottom - topPad).coerceAtLeast(1f)
        val chartWidth = (chartRight - leftPad).coerceAtLeast(1f)

        val maxMeasured = bars.mapNotNull { it.percent }.maxOrNull() ?: 100
        val scaleMax =
            if (maxMeasured <= 100) 100
            else (ceil(maxMeasured / 50.0) * 50.0).toInt().coerceAtLeast(100)

        // Horizontal gridlines + right Y-axis labels (100%, 50%, 0%)
        val textOffset = (axisTextPaint.descent() + axisTextPaint.ascent()) / 2f
        for (i in 0..2) {
            val fraction = i / 2f
            val y = topPad + chartHeight * fraction
            canvas.drawLine(leftPad, y, chartRight, y, gridPaint)
            val tickValue = (scaleMax * (1f - fraction)).toInt()
            canvas.drawText("$tickValue%", w - 2f * density, y - textOffset, axisTextPaint)
        }

        if (bars.isEmpty()) return

        val slotW = chartWidth / bars.size
        val barW = min(slotW * 0.56f, 24f * density)
        val cornerRadius = min(barW * 0.34f, 8f * density)
        val labelY = h - 5f * density

        for (i in bars.indices) {
            val item = bars[i]
            val cx = leftPad + slotW * (i + 0.5f)
            val isSelected = i == selectedIndex
            val value = item.percent

            if (value == null || value <= 0) {
                // Clean faint baseline tick for days without recorded usage.
                val tickH = 4f * density
                barRect.set(cx - barW / 2f, chartBottom - tickH, cx + barW / 2f, chartBottom)
                if (isSelected) {
                    guidePaint.alpha = 180
                    canvas.drawLine(cx, 2f * density, cx, chartBottom - tickH - 2f * density, guidePaint)
                    emptyTickPaint.color = adjustAlpha(cyanColor, 0.55f)
                } else {
                    emptyTickPaint.color = adjustAlpha(barTopColor, 0.32f)
                }
                canvas.drawRoundRect(barRect, tickH / 2f, tickH / 2f, emptyTickPaint)
            } else {
                val frac = (value.toFloat() / scaleMax.toFloat()).coerceIn(0.04f, 1f)
                val barH = max(chartHeight * frac, 6f * density)
                val top = chartBottom - barH
                barRect.set(cx - barW / 2f, top, cx + barW / 2f, chartBottom)

                if (isSelected) {
                    // Guide line rising above the active bar toward the percent readout.
                    guidePaint.alpha = 215
                    canvas.drawLine(cx, 0f, cx, max(0f, top - 2f * density), guidePaint)

                    // Soft aurora halo behind the active bar.
                    glowRect.set(
                        barRect.left - 3.5f * density,
                        barRect.top - 2f * density,
                        barRect.right + 3.5f * density,
                        barRect.bottom,
                    )
                    glowPaint.shader =
                        LinearGradient(
                            0f,
                            glowRect.top,
                            0f,
                            glowRect.bottom,
                            adjustAlpha(cyanColor, 0.28f),
                            adjustAlpha(mintColor, 0.14f),
                            Shader.TileMode.CLAMP,
                        )
                    canvas.drawRoundRect(glowRect, cornerRadius + 2f * density, cornerRadius + 2f * density, glowPaint)

                    selectedBarPaint.shader =
                        LinearGradient(
                            0f,
                            top,
                            0f,
                            chartBottom,
                            cyanColor,
                            mintColor,
                            Shader.TileMode.CLAMP,
                        )
                    canvas.drawRoundRect(barRect, cornerRadius, cornerRadius, selectedBarPaint)
                } else {
                    barPaint.shader =
                        LinearGradient(
                            0f,
                            top,
                            0f,
                            chartBottom,
                            adjustAlpha(barTopColor, 0.85f),
                            adjustAlpha(barBottomColor, 0.58f),
                            Shader.TileMode.CLAMP,
                        )
                    canvas.drawRoundRect(barRect, cornerRadius, cornerRadius, barPaint)
                    canvas.drawRoundRect(barRect, cornerRadius, cornerRadius, barStrokePaint)
                }
            }

            canvas.drawText(item.label, cx, labelY, if (isSelected) selectedLabelPaint else labelPaint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (bars.isEmpty()) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                touchDownX = event.x
                touchDownY = event.y
                return true
            }
            MotionEvent.ACTION_UP -> {
                val dx = abs(event.x - touchDownX)
                val dy = abs(event.y - touchDownY)
                if (dx < 24f * density && dy < 24f * density) {
                    val axisWidth = 38f * density
                    val leftPad = 2f * density
                    val chartWidth = (width - axisWidth - leftPad).coerceAtLeast(1f)
                    val idx = (((event.x - leftPad) / chartWidth) * bars.size).toInt()
                    if (idx in bars.indices) {
                        selectedIndex = idx
                        invalidate()
                        onDaySelected?.invoke(idx)
                        performClick()
                    }
                }
                return true
            }
        }
        return super.onTouchEvent(event)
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
