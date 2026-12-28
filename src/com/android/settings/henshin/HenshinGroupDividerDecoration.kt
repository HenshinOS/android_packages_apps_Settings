/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.henshin

import android.content.Context
import android.database.ContentObserver
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import android.provider.Settings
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
 * Draws an iOS-style hairline between rows of the same preference group, and applies the global
 * Liquid Glass specular rim and top sheen around every contiguous card group when
 * [HenshinMaterialPreference.MATERIAL] is set to Liquid Glass (`0`). When Solid (`1`) is chosen,
 * cards stay clean and flat.
 */
class HenshinGroupDividerDecoration(private val context: Context) : RecyclerView.ItemDecoration() {

    private val paint = Paint().apply { color = context.getColor(R.color.henshin_separator) }
    private val rimPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = context.resources.displayMetrics.density.coerceAtLeast(1f)
        }
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val cardRect = RectF()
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
    private val startInset =
        endInset + context.resources.getDimensionPixelSize(R.dimen.henshin_text_inset)
    private val groupGap = context.resources.getDimensionPixelSize(R.dimen.henshin_group_gap)
    private val titleBounds = Rect()

    private var solid: Boolean = HenshinCardMaterial.isSolid(context)
    private var glassStyle: GlassStyle = HenshinGlassFragment.readStyle(context)
    private var attachedViewRef: WeakReference<RecyclerView>? = null
    private var observer: ContentObserver? = null

    private fun refreshStyle(recyclerView: RecyclerView?) {
        solid = HenshinCardMaterial.isSolid(context)
        glassStyle = HenshinGlassFragment.readStyle(context)
        recyclerView?.invalidateItemDecorations()
    }

    private fun ensureObserved(parent: RecyclerView) {
        if (attachedViewRef?.get() === parent && observer != null) return
        attachedViewRef = WeakReference(parent)
        val obs =
            HenshinCardMaterial.observe(context, Handler(Looper.getMainLooper())) {
                refreshStyle(attachedViewRef?.get())
            }
        observer = obs
        parent.addOnAttachStateChangeListener(
            object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {
                    refreshStyle(v as? RecyclerView)
                }

                override fun onViewDetachedFromWindow(v: View) {
                    observer?.let {
                        runCatching { context.contentResolver.unregisterContentObserver(it) }
                    }
                    observer = null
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
        if (position > 0 && startsTouchingCard(item, adapter.getItem(position - 1))) {
            outRect.top = groupGap
            return
        }
        if (item !is PreferenceCategory || !item.title.isNullOrEmpty()) return
        val next = if (position + 1 < adapter.itemCount) adapter.getItem(position + 1) else null
        if (next == null || next is PreferenceCategory) {
            outRect.top = -groupGap
        }
    }

    private fun startsTouchingCard(item: Preference, previous: Preference?): Boolean =
        previous != null &&
            item.parent !== previous.parent &&
            item.parent !is Expandable &&
            previous.parent !is Expandable &&
            isCardRow(item) &&
            isCardRow(previous)

    private fun isCardRow(item: Preference): Boolean =
        item !is PreferenceCategory && item !is GroupSectionDividerMixin && item !is SpacePreference

    override fun onDrawOver(canvas: Canvas, parent: RecyclerView, state: RecyclerView.State) {
        ensureObserved(parent)
        val adapter = parent.adapter as? PreferenceGroupAdapter ?: return

        // 1. Draw internal row hairlines.
        for (index in 0 until parent.childCount) {
            val child = parent.getChildAt(index)
            val position = parent.getChildAdapterPosition(child)
            if (position == RecyclerView.NO_POSITION || position + 1 >= adapter.itemCount) {
                continue
            }
            val item = adapter.getItem(position)
            val nextItem = adapter.getItem(position + 1)
            if (
                item == null ||
                    nextItem == null ||
                    item is PreferenceCategory ||
                    nextItem is PreferenceCategory ||
                    nextItem.parent !== item.parent ||
                    child.background == null
            ) {
                continue
            }
            val next = parent.findViewHolderForAdapterPosition(position + 1)?.itemView
            if (next != null && (next.background == null || next.top != child.bottom)) {
                continue
            }
            val title = child.findViewById<View>(android.R.id.title)
            if (title != null) {
                if (!title.isShown) continue
                titleBounds.set(0, 0, title.width, title.height)
                parent.offsetDescendantRectToMyCoords(title, titleBounds)
            } else {
                if (item !is ComposePreference || child.height == 0) continue
                titleBounds.left = child.left + startInset
            }
            val bottom = child.bottom + child.translationY
            canvas.drawRect(
                titleBounds.left.toFloat(),
                bottom - lineHeight,
                (child.right - endInset).toFloat(),
                bottom,
                paint,
            )
        }

        // 2. Draw global Liquid Glass rim & sheen around contiguous card groups when Liquid is on.
        if (solid || (!glassStyle.border && !glassStyle.highlight)) return
        val cornerPx = HenshinCardMaterial.cornerRadiusPx(context, glassStyle)
        val halfStroke = rimPaint.strokeWidth / 2f
        val rimTop =
            HenshinCardMaterial.withAlpha(
                glassStyle.highlightColor
                    ?: ContextCompat.getColor(context, R.color.henshin_glass_rim_top),
                if (glassStyle.border) glassStyle.borderAlpha.coerceIn(0f, 1f) else 0f,
            )
        val rimBottom =
            HenshinCardMaterial.withAlpha(
                glassStyle.borderColor
                    ?: ContextCompat.getColor(context, R.color.henshin_glass_rim_bottom),
                if (glassStyle.border) glassStyle.borderAlpha.coerceIn(0f, 1f) else 0f,
            )
        val sheenTop =
            HenshinCardMaterial.withAlpha(
                ContextCompat.getColor(context, R.color.henshin_glass_sheen),
                if (glassStyle.highlight) glassStyle.highlightAlpha.coerceIn(0f, 1f) else 0f,
            )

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
            if (firstItem == null || firstItem is PreferenceCategory || first.background == null) {
                i++
                continue
            }

            var left = first.left.toFloat()
            var right = first.right.toFloat()
            var top = first.top + first.translationY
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
                        item is PreferenceCategory ||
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
                cardRect.set(
                    left + cardStartInset + halfStroke,
                    top + halfStroke,
                    right - endInset - halfStroke,
                    bottom - halfStroke,
                )
                if (glassStyle.highlight && Color.alpha(sheenTop) > 0) {
                    val sheenH = minOf((bottom - top) * 0.45f, 72f * density)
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
                if (glassStyle.border) {
                    rimPaint.shader =
                        LinearGradient(
                            0f,
                            cardRect.top,
                            0f,
                            cardRect.bottom,
                            rimTop,
                            rimBottom,
                            Shader.TileMode.CLAMP,
                        )
                    canvas.drawRoundRect(cardRect, cornerPx, cornerPx, rimPaint)
                }
            }
            i = j
        }
    }
}
