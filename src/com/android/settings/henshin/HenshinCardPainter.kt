/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.henshin

import android.content.Context
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import androidx.core.content.ContextCompat
import com.android.settings.R

/**
 * Paints one card of Settings the way Liquid Glass and Appearance > Corners describe it. The groups
 * of a preference list and the cards of the pages with a layout of their own both use it, so that
 * they always look the same.
 */
class HenshinCardPainter(private val context: Context) {
    private val density = context.resources.displayMetrics.density
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borderPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = density.coerceAtLeast(1f)
        }
    private val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val rect = RectF()
    private val clip = Path()
    private var shadowBlurPx = -1f
    private var glowBlurPx = -1f

    var solid = false
        private set

    var style = GlassStyle.Liquid
        private set

    var cornerPx = 0f
        private set

    init {
        refresh()
    }

    /** Reads the settings again. */
    fun refresh() {
        solid = HenshinCardMaterial.isSolid(context)
        style = HenshinGlassFragment.readStyle(context).onPage()
        cornerPx = HenshinCardMaterial.cornerRadiusPx(context)
        fillPaint.color = HenshinCardMaterial.surfaceColor(context, style, solid)
    }

    /** The shadow and the ground of the card, below its content. */
    fun drawBed(canvas: Canvas, card: RectF, withShadow: Boolean) {
        if (
            withShadow &&
                !solid &&
                style.shadow &&
                style.shadowRadius > 0f &&
                style.shadowAlpha > 0f
        ) {
            val blurPx = (style.shadowRadius * density * 0.45f).coerceIn(1f, 36f * density)
            if (blurPx != shadowBlurPx) {
                shadowPaint.maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
                shadowBlurPx = blurPx
            }
            shadowPaint.color =
                HenshinCardMaterial.shadowColor(style, HenshinCardMaterial.isDark(context))
            rect.set(card)
            rect.offset(0f, style.shadowOffset * density)
            canvas.drawRoundRect(rect, cornerPx, cornerPx, shadowPaint)
        }
        canvas.drawRoundRect(card, cornerPx, cornerPx, fillPaint)
    }

    /** The sheen, the highlight and the border. Solid cards have none of them. */
    fun drawLight(canvas: Canvas, card: RectF) {
        if (solid || (!style.border && !style.highlight)) return
        val saved = canvas.save()
        clip.rewind()
        clip.addRoundRect(card, cornerPx, cornerPx, Path.Direction.CW)
        canvas.clipPath(clip)
        if (style.highlight) {
            drawSheen(canvas, card)
            drawHighlight(canvas, card)
        }
        canvas.restoreToCount(saved)
        if (style.border && style.borderAlpha > 0f) drawBorder(canvas, card)
    }

    private fun drawSheen(canvas: Canvas, card: RectF) {
        val color = HenshinCardMaterial.sheenTopColor(context, style)
        if (Color.alpha(color) == 0) return
        val height = minOf(card.height() * 0.45f, 72f * density)
        sheenPaint.shader = fade(card.top, card.top + height, color, Color.TRANSPARENT)
        canvas.drawRoundRect(card, cornerPx, cornerPx, sheenPaint)
    }

    private fun drawHighlight(canvas: Canvas, card: RectF) {
        val width = (style.highlightWidth * density).coerceAtLeast(0f)
        val color = HenshinCardMaterial.highlightTopColor(context, style)
        if (width == 0f || Color.alpha(color) == 0) return
        val shader = fade(card.top, card.bottom, color, HenshinCardMaterial.withAlpha(color, 0.25f))
        inset(card, width / 2f)
        val corner = (cornerPx - width / 2f).coerceAtLeast(0f)
        val blurPx = (style.highlightBlur * density).coerceAtLeast(0f)
        if (blurPx > 0.25f) {
            if (blurPx != glowBlurPx) {
                glowPaint.maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
                glowBlurPx = blurPx
            }
            glowPaint.strokeWidth = width * 1.4f
            glowPaint.shader = shader
            glowPaint.alpha = (style.highlightAlpha * 160f).toInt().coerceIn(0, 255)
            canvas.drawRoundRect(rect, corner, corner, glowPaint)
        }
        highlightPaint.strokeWidth = width
        highlightPaint.shader = shader
        canvas.drawRoundRect(rect, corner, corner, highlightPaint)
    }

    private fun drawBorder(canvas: Canvas, card: RectF) {
        val half = borderPaint.strokeWidth / 2f
        inset(card, half)
        val top =
            HenshinCardMaterial.withAlpha(
                style.borderColor
                    ?: ContextCompat.getColor(context, R.color.henshin_glass_rim_top),
                style.borderAlpha.coerceIn(0f, 1f),
            )
        val bottom = HenshinCardMaterial.borderBottomColor(context, style)
        borderPaint.shader = fade(rect.top, rect.bottom, top, bottom)
        val corner = (cornerPx - half).coerceAtLeast(0f)
        canvas.drawRoundRect(rect, corner, corner, borderPaint)
    }

    private fun inset(card: RectF, by: Float) {
        rect.set(card)
        rect.inset(by, by)
    }

    private fun fade(from: Float, to: Float, start: Int, end: Int) =
        LinearGradient(0f, from, 0f, to, start, end, Shader.TileMode.CLAMP)
}

/** A card as the background of a view. The shadow is the elevation of that view. */
internal class HenshinCardDrawable(private val painter: HenshinCardPainter) : Drawable() {
    private val card = RectF()

    override fun draw(canvas: Canvas) {
        card.set(bounds)
        painter.drawBed(canvas, card, withShadow = false)
        painter.drawLight(canvas, card)
    }

    override fun getOutline(outline: Outline) {
        outline.setRoundRect(bounds, painter.cornerPx)
        // The shadow must not show through the glass.
        outline.alpha = 1f
    }

    override fun setAlpha(alpha: Int) {}

    override fun setColorFilter(filter: ColorFilter?) {}

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
