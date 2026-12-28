/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.henshin

import android.content.Context
import android.database.ContentObserver
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.net.Uri
import android.os.Handler
import android.provider.Settings
import android.view.View
import androidx.core.content.ContextCompat
import com.android.settings.R

/**
 * Single source of truth for Settings card material (Liquid Glass vs Solid).
 *
 * Linked to ["henshin_panel_material"] (`0` = Liquid Glass, `1` = Solid) and
 * [GlassStyle.KEY] (`henshin_glass_style`).
 */
object HenshinCardMaterial {

    const val MATERIAL_KEY = "henshin_panel_material"

    fun isSolid(context: Context): Boolean =
        Settings.Secure.getInt(context.contentResolver, MATERIAL_KEY, 0) != 0

    fun cornerRadiusPx(context: Context, style: GlassStyle): Float {
        val density = context.resources.displayMetrics.density
        return if (style.corner == GlassStyle.DEFAULT_CORNER) {
            context.resources.getDimension(R.dimen.settingslib_preference_corner_radius)
        } else {
            (10f + (style.corner.coerceIn(0, 100) / 100f) * 22f) * density
        }
    }

    fun applyCards(context: Context, vararg cards: View) {
        val solid = isSolid(context)
        val style = HenshinGlassFragment.readStyle(context)
        val density = context.resources.displayMetrics.density
        val cornerPx = cornerRadiusPx(context, style)
        val surfaceColor =
            if (!solid && style.surfaceColor != null) style.surfaceColor
            else ContextCompat.getColor(context, R.color.henshin_card)

        if (solid) {
            cards.forEach { card ->
                card.background =
                    GradientDrawable().apply {
                        setColor(surfaceColor)
                        cornerRadius = cornerPx
                    }
            }
            return
        }

        val rimTop =
            withAlpha(
                style.highlightColor ?: ContextCompat.getColor(context, R.color.henshin_glass_rim_top),
                if (style.border) style.borderAlpha.coerceIn(0f, 1f) else 0f,
            )
        val rimBottom =
            withAlpha(
                style.borderColor ?: ContextCompat.getColor(context, R.color.henshin_glass_rim_bottom),
                if (style.border) style.borderAlpha.coerceIn(0f, 1f) else 0f,
            )
        val sheenTop =
            withAlpha(
                ContextCompat.getColor(context, R.color.henshin_glass_sheen),
                if (style.highlight) style.highlightAlpha.coerceIn(0f, 1f) else 0f,
            )
        val strokePx = if (style.border) (1f * density).toInt().coerceAtLeast(1) else 0

        cards.forEach { card ->
            val rim =
                GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(rimTop, rimBottom))
                    .apply { cornerRadius = cornerPx }
            val fill =
                GradientDrawable().apply {
                    setColor(surfaceColor)
                    cornerRadius = (cornerPx - strokePx).coerceAtLeast(0f)
                }
            val sheen =
                GradientDrawable(
                        GradientDrawable.Orientation.TOP_BOTTOM,
                        intArrayOf(sheenTop, Color.TRANSPARENT),
                    )
                    .apply { cornerRadius = (cornerPx - strokePx).coerceAtLeast(0f) }
            card.background =
                LayerDrawable(arrayOf(rim, fill, sheen)).apply {
                    setLayerInset(1, strokePx, strokePx, strokePx, strokePx)
                    setLayerInset(2, strokePx, strokePx, strokePx, strokePx)
                }
        }
    }

    fun observe(context: Context, handler: Handler, onChange: () -> Unit): ContentObserver {
        val observer =
            object : ContentObserver(handler) {
                override fun onChange(selfChange: Boolean, uri: Uri?) {
                    onChange()
                }
            }
        val cr = context.contentResolver
        cr.registerContentObserver(Settings.Secure.getUriFor(GlassStyle.KEY), false, observer)
        cr.registerContentObserver(Settings.Secure.getUriFor(MATERIAL_KEY), false, observer)
        return observer
    }

    fun withAlpha(color: Int, factor: Float): Int {
        val alpha = (Color.alpha(color) * factor).toInt().coerceIn(0, 255)
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))
    }
}
