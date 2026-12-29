/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.henshin

import android.content.Context
import android.content.res.Configuration
import android.database.ContentObserver
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.net.Uri
import android.os.Handler
import android.provider.Settings
import android.view.View
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.android.settings.R
import kotlin.math.roundToInt

/**
 * Single source of truth for Settings card material (Liquid Glass vs Solid).
 *
 * Linked to [MATERIAL_KEY] (`0` = Liquid Glass, `1` = Solid), [GlassStyle.KEY]
 * (`henshin_glass_style`), and [SHARED_INTENSITY_KEY] (`henshin_glass_intensity`).
 */
object HenshinCardMaterial {

    const val MATERIAL_KEY = "henshin_panel_material"
    const val SHARED_INTENSITY_KEY = "henshin_glass_intensity"

    fun isSolid(context: Context): Boolean =
        Settings.Secure.getInt(context.contentResolver, MATERIAL_KEY, 0) != 0

    fun isDark(context: Context): Boolean =
        (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

    /** Matches SystemUI and HenshinGlass.kt (`8dp -> 26dp -> 40dp` curve). */
    fun cornerRadiusPx(context: Context, style: GlassStyle): Float {
        val density = context.resources.displayMetrics.density
        return HenshinGlassIntensity.corner(style.corner).value * density
    }

    /**
     * Resolves the card surface fill color applying [GlassStyle.surfaceColor],
     * [GlassStyle.tint] + [GlassStyle.tintAlpha], subtle [GlassStyle.brightness] shift,
     * and [GlassStyle.blur]-linked opacity when in Liquid Glass mode.
     */
    fun surfaceColor(context: Context, style: GlassStyle, solid: Boolean): Int {
        val defaultCard = ContextCompat.getColor(context, R.color.henshin_card)
        if (solid) return defaultCard
        val dark = isDark(context)
        var base = style.surfaceColor ?: defaultCard
        if (style.tint != null && style.tintAlpha > 0f) {
            val blendWeight = (style.tintAlpha * if (dark) 0.42f else 0.30f).coerceIn(0f, 0.85f)
            base = ColorUtils.blendARGB(base, style.tint, blendWeight)
        }
        if (style.brightness != 0f) {
            val shift = (style.brightness.coerceIn(-1f, 1f) * 0.22f)
            base =
                if (shift > 0f) ColorUtils.blendARGB(base, Color.WHITE, shift)
                else ColorUtils.blendARGB(base, Color.BLACK, -shift)
        }
        if (style.surfaceColor == null) {
            val intensity = HenshinGlassIntensity.intensity(style.blur)
            val baseAlpha = Color.alpha(base) / 255f
            val targetAlpha =
                if (dark) HenshinGlassIntensity.opacity(intensity, 0.92f, 0.72f, 1.0f)
                else HenshinGlassIntensity.opacity(intensity, 0.96f, 0.78f, 1.0f)
            base =
                ColorUtils.setAlphaComponent(
                    base,
                    (baseAlpha * targetAlpha * 255f).roundToInt().coerceIn(0, 255),
                )
        }
        return base
    }

    fun highlightTopColor(context: Context, style: GlassStyle): Int =
        if (!style.highlight) Color.TRANSPARENT
        else
            withAlpha(
                style.highlightColor ?: ContextCompat.getColor(context, R.color.henshin_glass_rim_top),
                style.highlightAlpha.coerceIn(0f, 1f),
            )

    fun borderBottomColor(context: Context, style: GlassStyle): Int =
        if (!style.border) Color.TRANSPARENT
        else
            withAlpha(
                style.borderColor ?: ContextCompat.getColor(context, R.color.henshin_glass_rim_bottom),
                style.borderAlpha.coerceIn(0f, 1f),
            )

    fun sheenTopColor(context: Context, style: GlassStyle): Int =
        if (!style.highlight) Color.TRANSPARENT
        else
            withAlpha(
                style.highlightColor ?: ContextCompat.getColor(context, R.color.henshin_glass_sheen),
                if (style.highlightColor != null) {
                    (style.highlightAlpha * 0.20f).coerceIn(0f, 0.35f)
                } else {
                    style.highlightAlpha.coerceIn(0f, 1f)
                },
            )

    fun shadowColor(style: GlassStyle, dark: Boolean): Int {
        if (!style.shadow || style.shadowAlpha <= 0f) return Color.TRANSPARENT
        val base = style.shadowColor ?: 0xFF0B1220.toInt()
        val factor = (style.shadowAlpha * if (dark) 0.6f else 1.0f).coerceIn(0f, 0.6f)
        return withAlpha(base, factor)
    }

    fun applyCards(context: Context, vararg cards: View) {
        val solid = isSolid(context)
        val style = HenshinGlassFragment.readStyle(context)
        val dark = isDark(context)
        val density = context.resources.displayMetrics.density
        val cornerPx = if (solid) {
            context.resources.getDimension(R.dimen.settingslib_preference_corner_radius)
        } else {
            cornerRadiusPx(context, style)
        }
        val fillColor = surfaceColor(context, style, solid)

        if (solid) {
            cards.forEach { card ->
                card.elevation = 0f
                card.background =
                    GradientDrawable().apply {
                        setColor(fillColor)
                        cornerRadius = cornerPx
                    }
            }
            return
        }

        val rimTop =
            if (style.highlight && style.highlightWidth > 0f) highlightTopColor(context, style)
            else if (style.border) {
                withAlpha(
                    style.borderColor ?: ContextCompat.getColor(context, R.color.henshin_glass_rim_top),
                    style.borderAlpha.coerceIn(0f, 1f),
                )
            } else {
                Color.TRANSPARENT
            }
        val rimBottom =
            if (style.border) borderBottomColor(context, style)
            else if (style.highlight) withAlpha(highlightTopColor(context, style), 0.3f)
            else Color.TRANSPARENT
        val sheenTop = sheenTopColor(context, style)
        val strokePx =
            when {
                style.highlight && style.highlightWidth > 0f ->
                    (style.highlightWidth * density).roundToInt().coerceAtLeast(1)
                style.border && style.borderAlpha > 0f ->
                    (1f * density).roundToInt().coerceAtLeast(1)
                else -> 0
            }
        val elevationPx =
            if (style.shadow && style.shadowRadius > 0f && style.shadowAlpha > 0f) {
                (style.shadowRadius * 0.45f * density).coerceIn(0f, 18f * density)
            } else {
                0f
            }
        val shadowTint = shadowColor(style, dark)

        cards.forEach { card ->
            val rim =
                GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(rimTop, rimBottom))
                    .apply { cornerRadius = cornerPx }
            val fill =
                GradientDrawable().apply {
                    setColor(fillColor)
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
            card.elevation = elevationPx
            if (elevationPx > 0f) {
                card.outlineAmbientShadowColor = shadowTint
                card.outlineSpotShadowColor = shadowTint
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
        cr.registerContentObserver(Settings.Secure.getUriFor(SHARED_INTENSITY_KEY), false, observer)
        return observer
    }

    fun withAlpha(color: Int, factor: Float): Int {
        val alpha = (Color.alpha(color) * factor).toInt().coerceIn(0, 255)
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))
    }
}
