/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.henshin.compose

import android.graphics.RectF
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import com.android.settings.henshin.HenshinCardPainter

/** A card with the glass and the corners of the groups in a preference list. */
class HenshinCard(val painter: HenshinCardPainter, val shape: Shape) {
    private val bounds = RectF()

    fun ground(withLight: Boolean = true): Modifier =
        Modifier.drawBehind {
            bounds.set(0f, 0f, size.width, size.height)
            drawIntoCanvas {
                painter.drawBed(it.nativeCanvas, bounds, withShadow = true)
                if (withLight) painter.drawLight(it.nativeCanvas, bounds)
            }
        }
}

/** @param look changes when the settings of the glass have to be read again */
@Composable
fun rememberHenshinCard(look: Any): HenshinCard {
    val context = LocalContext.current
    val density = LocalDensity.current
    val isDark = isSystemInDarkTheme()
    return remember(context, look, isDark) {
        val painter = HenshinCardPainter(context)
        HenshinCard(painter, RoundedCornerShape(with(density) { painter.cornerPx.toDp() }))
    }
}

/** The color of the refresh rate in the graph, the dial and the bars. */
@Composable
internal fun rateColor(): Color =
    if (isSystemInDarkTheme()) Color(0xFF64D2FF) else MaterialTheme.colorScheme.primary

/** The ground of something that is on, and what is written on it. */
@Composable
internal fun activeColors(): Pair<Color, Color> =
    if (isSystemInDarkTheme()) Color.White to Color.Black
    else MaterialTheme.colorScheme.primary to Color.White

/** Digits of [height] whatever the font size is, all with the same width. */
@Composable
internal fun bigNumber(height: Dp): TextStyle {
    val size = with(LocalDensity.current) { height.toSp() }
    return MaterialTheme.typography.titleLarge.copy(
        fontSize = size,
        lineHeight = size * 1.1f,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = size * -.04f,
        fontFeatureSettings = "tnum",
    )
}
