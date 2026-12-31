/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.kyant.backdrop.effects

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.FloatRange
import androidx.annotation.RequiresApi
import com.kyant.backdrop.BackdropEffectScope
import com.kyant.backdrop.LiquidGlassShaderString
import com.kyant.backdrop.LiquidRimShaderString
import kotlin.math.ceil

/**
 * The [lens] of a pane that is not quite even, like glass that was poured and not cut: what is
 * behind it also sways softly over the whole pane.
 *
 * @param wave how far it sways from one side to the other, in pixels
 */
fun BackdropEffectScope.liquid(
    @FloatRange(from = 0.0) refractionHeight: Float,
    @FloatRange(from = 0.0) refractionAmount: Float,
    @FloatRange(from = 0.0) wave: Float,
    depthEffect: Boolean = false,
    chromaticAberration: Boolean = false,
) {
    if (wave <= 0f) {
        lens(refractionHeight, refractionAmount, depthEffect, chromaticAberration)
        return
    }
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val radii = requireNotNull(cornerRadii) { "The shape has to be a rounded rectangle" }
    // The edge sees what is a little beside the pane.
    padding = ceil(maxOf(padding, wave / 2))
    val shader = obtainRuntimeShader("Liquid", LiquidGlassShaderString)
    shader.setLiquid(
        size.width,
        size.height,
        padding,
        radii,
        refractionHeight,
        refractionAmount,
        wave,
        density,
        depthEffect,
        chromaticAberration,
    )
    effect(RenderEffect.createRuntimeShaderEffect(shader, "content"))
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal fun RuntimeShader.setLiquid(
    width: Float,
    height: Float,
    padding: Float,
    radii: FloatArray,
    refractionHeight: Float,
    refractionAmount: Float,
    wave: Float,
    density: Float,
    depthEffect: Boolean = false,
    chromaticAberration: Boolean = false,
) {
    setFloatUniform("size", width, height)
    setFloatUniform("offset", -padding, -padding)
    setFloatUniform("extent", width + 2 * padding, height + 2 * padding)
    setFloatUniform("cornerRadii", radii)
    setFloatUniform("refractionHeight", refractionHeight)
    setFloatUniform("refractionAmount", refractionAmount)
    setFloatUniform("wave", wave)
    setFloatUniform("density", density)
    setFloatUniform("depthEffect", if (depthEffect) 1f else 0f)
    setFloatUniform("rainbow", if (chromaticAberration) .35f else 0f)
}

/** The light on the edge of a pane: a crisp line that is brightest towards the light above it. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
class GlassRim {
    private val shader = RuntimeShader(LiquidRimShaderString)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    /**
     * All in pixels, but for [strength], which is 1 for the brightest edge. With another
     * [bottomRadius] the canvas has to be clipped to the pane.
     */
    fun draw(
        canvas: Canvas,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        radius: Float,
        strength: Float,
        density: Float,
        bottomRadius: Float = radius,
    ) {
        if (strength <= 0f || right <= left || bottom <= top) return
        val most = minOf(right - left, bottom - top) / 2
        val corner = radius.coerceIn(0f, most)
        val lower = bottomRadius.coerceIn(0f, most)
        shader.setFloatUniform("place", left, top)
        shader.setFloatUniform("size", (right - left) / density, (bottom - top) / density)
        shader.setFloatUniform("corners", corner / density, lower / density)
        shader.setFloatUniform("density", density)
        shader.setFloatUniform("strength", strength)
        paint.shader = shader
        if (corner == lower) canvas.drawRoundRect(left, top, right, bottom, corner, corner, paint)
        else canvas.drawRect(left, top, right, bottom, paint)
    }
}
