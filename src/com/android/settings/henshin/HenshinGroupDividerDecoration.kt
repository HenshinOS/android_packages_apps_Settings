/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.henshin

import android.content.Context
import android.content.SharedPreferences
import android.database.ContentObserver
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Handler
import android.os.Looper
import android.view.View
import androidx.core.content.ContextCompat
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceGroupAdapter
import androidx.recyclerview.widget.RecyclerView
import com.android.settings.R
import com.android.settings.spa.preference.ComposePreference
import com.android.settingslib.widget.Expandable
import com.android.settingslib.widget.GroupSectionDividerMixin
import com.android.settingslib.widget.SpacePreference
import java.lang.ref.WeakReference

/**
 * Draws the unified card group surface, shadow, internal hairlines, Liquid Glass sheen,
 * highlight glow, and border around every contiguous preference card group.
 *
 * Linked live to [HenshinCardMaterial.MATERIAL_KEY] (`0` = Liquid Glass, `1` = Solid),
 * [GlassStyle.KEY] (`henshin_glass_style`), and [HenshinGlassIntensity.KEY].
 */
class HenshinGroupDividerDecoration(private val context: Context) : RecyclerView.ItemDecoration() {

    private val dividerPaint = Paint().apply { color = context.getColor(R.color.henshin_separator) }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val pressedPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = context.getColor(R.color.henshin_pressed)
        }
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val borderPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = context.resources.displayMetrics.density.coerceAtLeast(1f)
        }
    private val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val highlightGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val cardRect = RectF()
    private val shadowRect = RectF()
    private val clipPath = Path()
    private val density = context.resources.displayMetrics.density
    private val lineHeight =
        context.resources.getDimensionPixelSize(R.dimen.henshin_separator_height).coerceAtLeast(1)
    private val cardStartInset: Int =
        context.obtainStyledAttributes(intArrayOf(android.R.attr.listPreferredItemPaddingStart)).use {
            it.getDimensionPixelSize(0, 0)
        }
    private val endInset: Int =
        context.obtainStyledAttributes(intArrayOf(android.R.attr.listPreferredItemPaddingEnd)).use {
            it.getDimensionPixelSize(0, 0)
        }
    private val startInset: Int =
        cardStartInset + context.resources.getDimensionPixelSize(R.dimen.henshin_text_inset)
    private val groupGap = context.resources.getDimensionPixelSize(R.dimen.henshin_group_gap)
    private val titleBounds = Rect()

    private var solid: Boolean = HenshinCardMaterial.isSolid(context)
    private var glassStyle: GlassStyle = HenshinGlassFragment.readStyle(context)
    private var cachedShadowBlurPx: Float = -1f
    private var cachedHighlightBlurPx: Float = -1f
    private var attachedViewRef: WeakReference<RecyclerView>? = null
    private var observer: ContentObserver? = null
    private var prefListener: SharedPreferences.OnSharedPreferenceChangeListener? = null

    private fun refreshStyle(recyclerView: RecyclerView?) {
        solid = HenshinCardMaterial.isSolid(context)
        glassStyle = HenshinGlassFragment.readStyle(context)
        dividerPaint.color = context.getColor(R.color.henshin_separator)
        pressedPaint.color = context.getColor(R.color.henshin_pressed)
        recyclerView?.invalidateItemDecorations()
        recyclerView?.invalidate()
    }

    private fun ensureObserved(parent: RecyclerView) {
        if (attachedViewRef?.get() === parent && observer != null) return
        attachedViewRef = WeakReference(parent)
        val obs =
            HenshinCardMaterial.observe(context, Handler(Looper.getMainLooper())) {
                refreshStyle(attachedViewRef?.get())
            }
        val prefs = HenshinGlassIntensity.preferences(context)
        val pListener =
            SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                if (key == HenshinGlassIntensity.KEY) {
                    refreshStyle(attachedViewRef?.get())
                }
            }
        prefs.registerOnSharedPreferenceChangeListener(pListener)
        observer = obs
        prefListener = pListener
        parent.addOnAttachStateChangeListener(
            object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {
                    refreshStyle(v as? RecyclerView)
                }

                override fun onViewDetachedFromWindow(v: View) {
                    observer?.let {
                        runCatching { context.contentResolver.unregisterContentObserver(it) }
                    }
                    prefListener?.let {
                        runCatching { prefs.unregisterOnSharedPreferenceChangeListener(it) }
                    }
                    observer = null
                    prefListener = null
                    attachedViewRef = null
                    v.removeOnAttachStateChangeListener(this)
                }
            }
        )
    }

    override fun getItemOffsets(
        outRect: Rect,
        view: View,
        parent: RecyclerView,
        state: RecyclerView.State,
    ) {
        ensureObserved(parent)
        val adapter = parent.adapter as? PreferenceGroupAdapter ?: return
        val position = parent.getChildAdapterPosition(view)
        if (position == RecyclerView.NO_POSITION) return
        val item = adapter.getItem(position) ?: return
        val previous = if (position > 0) adapter.getItem(position - 1) else null
        if (startsTouchingCard(item, previous)) {
            outRect.top = groupGap
            return
        }
        if (item !is PreferenceCategory || !item.title.isNullOrEmpty()) return
        val next = if (position + 1 < adapter.itemCount) adapter.getItem(position + 1) else null
        if (next == null || next is PreferenceCategory) {
            outRect.bottom = -groupGap
        }
    }

    private fun startsTouchingCard(item: Preference, previous: Preference?): Boolean =
        previous != null &&
            item.parent !== previous.parent &&
            isCardRow(item) &&
            isCardRow(previous)

    private fun isCardRow(item: Preference): Boolean =
        item !is PreferenceCategory && item !is GroupSectionDividerMixin && item !is SpacePreference

    /**
     * Clears the static fill of stock SettingsLib `settingslib_round_background*` drawables so
     * [onDraw] paints the live rounded surface matching [GlassStyle] while keeping the view's
     * background non-null and preserving any custom non-selector backgrounds.
     */
    private fun clearStockCardFill(child: View) {
        val bg = child.background as? StateListDrawable ?: return
        val mutated = bg.mutate() as? StateListDrawable ?: return
        for (idx in 0 until mutated.stateCount) {
            val stateDrawable = mutated.getStateDrawable(idx) ?: continue
            val layer = stateDrawable as? LayerDrawable ?: continue
            if (layer.numberOfLayers == 0) continue
            val shape = layer.getDrawable(0) as? GradientDrawable ?: continue
            shape.mutate()
            shape.setColor(Color.TRANSPARENT)
        }
    }

    private inline fun forEachCardGroup(
        parent: RecyclerView,
        adapter: PreferenceGroupAdapter,
        block: (startIdx: Int, endIdx: Int, left: Float, top: Float, right: Float, bottom: Float) -> Unit,
    ) {
        var i = 0
        while (i < parent.childCount) {
            val first = parent.getChildAt(i)
            val firstPos = parent.getChildAdapterPosition(first)
            val firstItem =
                if (firstPos != RecyclerView.NO_POSITION && firstPos < adapter.itemCount) {
                    adapter.getItem(firstPos)
                } else {
                    null
                }
            if (firstItem == null || !isCardRow(firstItem) || first.background == null) {
                i++
                continue
            }

            var left = first.left.toFloat()
            var right = first.right.toFloat()
            val top = first.top + first.translationY
            var bottom = first.bottom + first.translationY
            var prevBottom = first.bottom
            var j = i + 1
            while (j < parent.childCount) {
                val child = parent.getChildAt(j)
                val pos = parent.getChildAdapterPosition(child)
                val item =
                    if (pos != RecyclerView.NO_POSITION && pos < adapter.itemCount) {
                        adapter.getItem(pos)
                    } else {
                        null
                    }
                if (
                    item == null ||
                        !isCardRow(item) ||
                        item.parent !== firstItem.parent ||
                        child.background == null ||
                        child.top != prevBottom
                ) {
                    break
                }
                left = minOf(left, child.left.toFloat())
                right = maxOf(right, child.right.toFloat())
                bottom = maxOf(bottom, child.bottom + child.translationY)
                prevBottom = child.bottom
                j++
            }

            if (bottom - top >= 12f * density && right - left >= 24f * density) {
                block(i, j, left, top, right, bottom)
            }
            i = j
        }
    }

    private fun activeCornerPx(): Float =
        if (solid) context.resources.getDimension(R.dimen.settingslib_preference_corner_radius)
        else HenshinCardMaterial.cornerRadiusPx(context, glassStyle)

    override fun onDraw(canvas: Canvas, parent: RecyclerView, state: RecyclerView.State) {
        ensureObserved(parent)
        val adapter = parent.adapter as? PreferenceGroupAdapter ?: return
        val cornerPx = activeCornerPx()
        val dark = HenshinCardMaterial.isDark(context)
        fillPaint.color = HenshinCardMaterial.surfaceColor(context, glassStyle, solid)

        val drawShadow =
            !solid &&
                glassStyle.shadow &&
                glassStyle.shadowRadius > 0f &&
                glassStyle.shadowAlpha > 0f
        if (drawShadow) {
            val blurPx = (glassStyle.shadowRadius * density * 0.45f).coerceIn(1f, 36f * density)
            if (blurPx != cachedShadowBlurPx) {
                shadowPaint.maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
                cachedShadowBlurPx = blurPx
            }
            shadowPaint.color = HenshinCardMaterial.shadowColor(glassStyle, dark)
        }
        val shadowOffsetPx = glassStyle.shadowOffset * density

        forEachCardGroup(parent, adapter) { startIdx, endIdx, left, top, right, bottom ->
            cardRect.set(left + cardStartInset, top, right - endInset, bottom)
            if (cardRect.width() <= 0f || cardRect.height() <= 0f) return@forEachCardGroup

            // Ensure stock round drawable fills don't fight the live Liquid Glass corner/surface.
            for (k in startIdx until endIdx) {
                clearStockCardFill(parent.getChildAt(k))
            }

            if (drawShadow) {
                shadowRect.set(cardRect)
                shadowRect.offset(0f, shadowOffsetPx)
                canvas.drawRoundRect(shadowRect, cornerPx, cornerPx, shadowPaint)
            }

            canvas.drawRoundRect(cardRect, cornerPx, cornerPx, fillPaint)

            // Draw pressed highlight clipped to the exact live card shape.
            for (k in startIdx until endIdx) {
                val child = parent.getChildAt(k)
                if (child.isPressed) {
                    val saved = canvas.save()
                    clipPath.reset()
                    clipPath.addRoundRect(cardRect, cornerPx, cornerPx, Path.Direction.CW)
                    canvas.clipPath(clipPath)
                    canvas.drawRect(
                        cardRect.left,
                        child.top + child.translationY,
                        cardRect.right,
                        child.bottom + child.translationY,
                        pressedPaint,
                    )
                    canvas.restoreToCount(saved)
                }
            }
        }
    }

    override fun onDrawOver(canvas: Canvas, parent: RecyclerView, state: RecyclerView.State) {
        ensureObserved(parent)
        val adapter = parent.adapter as? PreferenceGroupAdapter ?: return

        // 1. Draw internal row hairlines.
        for (index in 0 until parent.childCount) {
            val child = parent.getChildAt(index)
            val position = parent.getChildAdapterPosition(child)
            if (position == RecyclerView.NO_POSITION || position >= adapter.itemCount - 1) continue
            val item = adapter.getItem(position) ?: continue
            val nextItem = adapter.getItem(position + 1) ?: continue
            if (
                !isCardRow(item) ||
                    !isCardRow(nextItem) ||
                    item.parent !== nextItem.parent ||
                    item is Expandable ||
                    child.background == null
            ) {
                continue
            }
            val next = parent.findViewHolderForAdapterPosition(position + 1)?.itemView
            if (next != null && (next.background == null || next.top != child.bottom)) {
                continue
            }
            val title = child.findViewById<View>(android.R.id.title)
            if (title != null && title.width > 0) {
                titleBounds.set(0, 0, title.width, title.height)
                parent.offsetDescendantRectToMyCoords(title, titleBounds)
            } else {
                if (item !is ComposePreference || child.height == 0) continue
                titleBounds.left = child.left + startInset
            }
            val y = child.bottom - lineHeight
            canvas.drawRect(
                titleBounds.left.toFloat(),
                y.toFloat(),
                (child.right - endInset).toFloat(),
                child.bottom.toFloat(),
                dividerPaint,
            )
        }

        // 2. Draw global Liquid Glass sheen, highlight glow, and border when Liquid is on.
        if (solid || (!glassStyle.border && !glassStyle.highlight)) return
        val cornerPx = activeCornerPx()
        val sheenTop = HenshinCardMaterial.sheenTopColor(context, glassStyle)
        val hlTop = HenshinCardMaterial.highlightTopColor(context, glassStyle)
        val hlBottom = HenshinCardMaterial.withAlpha(hlTop, 0.25f)
        val borderBottom = HenshinCardMaterial.borderBottomColor(context, glassStyle)
        val borderTop =
            if (glassStyle.border) {
                HenshinCardMaterial.withAlpha(
                    glassStyle.borderColor
                        ?: ContextCompat.getColor(context, R.color.henshin_glass_rim_top),
                    glassStyle.borderAlpha.coerceIn(0f, 1f),
                )
            } else {
                Color.TRANSPARENT
            }
        val hlWidthPx = (glassStyle.highlightWidth * density).coerceAtLeast(0f)
        val hlBlurPx = (glassStyle.highlightBlur * density).coerceAtLeast(0f)
        if (hlBlurPx > 0.25f && hlBlurPx != cachedHighlightBlurPx) {
            highlightGlowPaint.maskFilter = BlurMaskFilter(hlBlurPx, BlurMaskFilter.Blur.NORMAL)
            cachedHighlightBlurPx = hlBlurPx
        } else if (hlBlurPx <= 0.25f && cachedHighlightBlurPx != 0f) {
            highlightGlowPaint.maskFilter = null
            cachedHighlightBlurPx = 0f
        }
        val borderHalf = borderPaint.strokeWidth / 2f

        forEachCardGroup(parent, adapter) { _, _, left, top, right, bottom ->
            cardRect.set(left + cardStartInset, top, right - endInset, bottom)
            if (cardRect.width() <= 0f || cardRect.height() <= 0f) return@forEachCardGroup

            val saved = canvas.save()
            clipPath.reset()
            clipPath.addRoundRect(cardRect, cornerPx, cornerPx, Path.Direction.CW)
            canvas.clipPath(clipPath)

            if (glassStyle.highlight && Color.alpha(sheenTop) > 0) {
                val sheenH = minOf(cardRect.height() * 0.45f, 72f * density)
                sheenPaint.shader =
                    LinearGradient(
                        0f,
                        cardRect.top,
                        0f,
                        cardRect.top + sheenH,
                        sheenTop,
                        Color.TRANSPARENT,
                        Shader.TileMode.CLAMP,
                    )
                canvas.drawRoundRect(cardRect, cornerPx, cornerPx, sheenPaint)
            }

            if (glassStyle.highlight && hlWidthPx > 0f && Color.alpha(hlTop) > 0) {
                val hlShader =
                    LinearGradient(
                        0f,
                        cardRect.top,
                        0f,
                        cardRect.bottom,
                        hlTop,
                        hlBottom,
                        Shader.TileMode.CLAMP,
                    )
                val inset = hlWidthPx / 2f
                shadowRect.set(
                    cardRect.left + inset,
                    cardRect.top + inset,
                    cardRect.right - inset,
                    cardRect.bottom - inset,
                )
                if (hlBlurPx > 0.25f) {
                    highlightGlowPaint.strokeWidth = hlWidthPx * 1.4f
                    highlightGlowPaint.shader = hlShader
                    highlightGlowPaint.alpha = (glassStyle.highlightAlpha * 160f).toInt().coerceIn(0, 255)
                    canvas.drawRoundRect(shadowRect, (cornerPx - inset).coerceAtLeast(0f), (cornerPx - inset).coerceAtLeast(0f), highlightGlowPaint)
                }
                highlightPaint.strokeWidth = hlWidthPx
                highlightPaint.shader = hlShader
                canvas.drawRoundRect(shadowRect, (cornerPx - inset).coerceAtLeast(0f), (cornerPx - inset).coerceAtLeast(0f), highlightPaint)
            }

            canvas.restoreToCount(saved)

            if (glassStyle.border && glassStyle.borderAlpha > 0f) {
                shadowRect.set(
                    cardRect.left + borderHalf,
                    cardRect.top + borderHalf,
                    cardRect.right - borderHalf,
                    cardRect.bottom - borderHalf,
                )
                borderPaint.shader =
                    LinearGradient(
                        0f,
                        shadowRect.top,
                        0f,
                        shadowRect.bottom,
                        borderTop,
                        borderBottom,
                        Shader.TileMode.CLAMP,
                    )
                canvas.drawRoundRect(
                    shadowRect,
                    (cornerPx - borderHalf).coerceAtLeast(0f),
                    (cornerPx - borderHalf).coerceAtLeast(0f),
                    borderPaint,
                )
            }
        }
    }
}
