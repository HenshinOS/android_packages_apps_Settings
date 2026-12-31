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

    /** How round a tile is compared to the card around it. */
    private const val TILE_CORNER = 0.6f

    fun isSolid(context: Context): Boolean =
        Settings.Secure.getInt(context.contentResolver, MATERIAL_KEY, 0) != 0

    fun isDark(context: Context): Boolean =
        (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

    /** Controlled by Appearance > Corners > Settings cards (`8dp -> 26dp -> 40dp`). */
    fun cornerRadiusPx(context: Context): Float {
        val density = context.resources.displayMetrics.density
        return HenshinControlsShape.corner(HenshinControlsShape.readCard(context)) * density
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
            val blendWeight = (style.surfaceTint * if (dark) 0.42f else 0.30f).coerceIn(0f, 0.85f)
            base = ColorUtils.blendARGB(base, style.tint, blendWeight)
        }
        if (style.brightness != 0f) {
            val shift = (style.brightness.coerceIn(-1f, 1f) * 0.22f)
            base =
                if (shift > 0f) ColorUtils.blendARGB(base, Color.WHITE, shift)
                else ColorUtils.blendARGB(base, Color.BLACK, -shift)
        }
        if (style.surfaceColor == null) {
            // Nothing lies behind a card, so it does not get any clearer with clear glass.
            val intensity =
                if (style.isClear) HenshinGlassIntensity.DEFAULT
                else HenshinGlassIntensity.intensity(style.blur)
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
        // Clear glass floats high above a wallpaper, but a card lies on a plain page.
        val lift = if (style.isClear) 0.4f else 1.0f
        val factor = (style.shadowAlpha * lift * if (dark) 0.6f else 1.0f).coerceIn(0f, 0.6f)
        return withAlpha(base, factor)
    }

    /** Makes [cards] look like the groups of a preference list. */
    fun applyCards(context: Context, vararg cards: View) {
        val painter = HenshinCardPainter(context)
        val style = painter.style
        val hasShadow =
            !painter.solid && style.shadow && style.shadowRadius > 0f && style.shadowAlpha > 0f
        val density = context.resources.displayMetrics.density
        val shadowTint = shadowColor(style, isDark(context))
        cards.forEach { card ->
            card.background = HenshinCardDrawable(painter)
            card.elevation =
                if (hasShadow) (style.shadowRadius * 0.45f * density).coerceIn(0f, 18f * density)
                else 0f
            if (hasShadow) {
                card.outlineAmbientShadowColor = shadowTint
                card.outlineSpotShadowColor = shadowTint
            }
        }
    }

    /** Makes [tiles], such as the buttons inside a card, follow the same style and corners. */
    fun applyTiles(context: Context, vararg tiles: View) {
        val style = HenshinGlassFragment.readStyle(context).onPage()
        val solid = isSolid(context)
        val density = context.resources.displayMetrics.density
        val ground = ContextCompat.getColor(context, R.color.henshin_aurora_tile)
        // A tile stays a step away from its card, whatever color the glass has.
        val step = ContextCompat.getColor(context, R.color.henshin_label)
        val fill =
            if (solid || (style.surfaceColor == null && style.tint == null)) ground
            else ColorUtils.blendARGB(surfaceColor(context, style, false), step, 0.08f)
        val edge =
            when {
                solid || !style.border -> Color.TRANSPARENT
                style.borderColor != null -> withAlpha(style.borderColor, style.borderAlpha * 0.4f)
                else ->
                    withAlpha(
                        ContextCompat.getColor(context, R.color.henshin_aurora_tile_stroke),
                        style.borderAlpha,
                    )
            }
        tiles.forEach { tile ->
            tile.background =
                GradientDrawable().apply {
                    setColor(fill)
                    setStroke(density.roundToInt().coerceAtLeast(1), edge)
                    cornerRadius = cornerRadiusPx(context) * TILE_CORNER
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
        cr.registerContentObserver(Settings.Secure.getUriFor(HenshinControlsShape.CARD_KEY), false, observer)
        return observer
    }

    fun withAlpha(color: Int, factor: Float): Int {
        val alpha = (Color.alpha(color) * factor).toInt().coerceIn(0, 255)
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))
    }
}
