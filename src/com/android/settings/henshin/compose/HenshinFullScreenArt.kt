/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.henshin.compose

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.android.settings.R

/** The same app on two phones: with black bars and on the whole screen. */
@Composable
fun FullScreenAppsArt() {
    Row(
        Modifier.fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = 12.dp, vertical = 20.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        Phone(R.string.henshin_full_screen_art_before, hasBars = true, Modifier.weight(1f))
        Phone(R.string.henshin_full_screen_art_after, hasBars = false, Modifier.weight(1f))
    }
}

@Composable
private fun Phone(label: Int, hasBars: Boolean, modifier: Modifier) {
    val frame = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .55f)
    Column(
        modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Canvas(Modifier.size(78.dp, 162.dp)) {
            val corner = CornerRadius(15.dp.toPx())
            val edge = 1.5.dp.toPx()
            val screen =
                Path().apply {
                    addRoundRect(RoundRect(edge, edge, size.width - edge, size.height - edge, corner))
                }
            val bar = if (hasBars) size.height * .115f else 0f
            clipPath(screen) {
                drawRect(Color.Black)
                clipRect(top = bar, bottom = size.height - bar) { drawApp(bar) }
            }
            drawPath(screen, frame, style = Stroke(edge * 2))
        }
        Text(
            stringResource(label),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/** A sea at night from [top] to the same distance from the lower end. */
private fun DrawScope.drawApp(top: Float) {
    val height = size.height - top * 2
    val width = size.width
    drawRect(
        Brush.verticalGradient(listOf(Color(0xFF06141F), Color(0xFF0C2D45)), top, top + height),
        Offset(0f, top),
        Size(width, height),
    )
    drawCircle(Color(0xFFE7F7FF), width * .115f, Offset(width * .78f, top + height * .37f))
    fun wave(from: Float, color: Long) {
        val y = top + height * from
        val bend = height * .06f
        drawPath(
            Path().apply {
                moveTo(0f, y)
                cubicTo(width * .3f, y - bend, width * .45f, y + bend, width * .7f, y)
                quadraticTo(width * .85f, y - bend * .7f, width, y - bend)
                lineTo(width, top + height)
                lineTo(0f, top + height)
                close()
            },
            Color(color),
        )
    }
    wave(.5f, 0xFF1777A8)
    wave(.64f, 0xFF34A5C4)
    wave(.81f, 0xFF0D3350)
}
