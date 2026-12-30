/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.henshin.compose

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt

private val ThumbWidth = 40.dp
private val ThumbHeight = 26.dp
private val TrackHeight = 6.dp

/** How far each layer of the shadow grows and drops in dp, and how dark it is. */
private val ThumbShadow =
    listOf(Triple(4f, 2f, .03f), Triple(2.5f, 1.5f, .04f), Triple(1.25f, 1f, .06f), Triple(.5f, 0f, .1f))

/** A slider holds on to its detent this close to it, as a part of the whole way. */
private const val DETENT = .025f

/**
 * The slider of the glass pages with a track of [colors]. It does not catch a finger that scrolls
 * the page: only a drag along the track or a tap moves it.
 *
 * @param intervals how many steps the way has, or 0 when it has none
 * @param detent the value where the thumb settles by itself
 */
@Composable
fun HenshinSlider(
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    label: String,
    valueText: String,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    onFinished: () -> Unit = {},
    intervals: Int = 0,
    detent: Float? = null,
    colors: List<Color> = emptyList(),
) {
    val view = LocalView.current
    val thumbHeight = with(LocalDensity.current) { ThumbHeight.toPx() }
    val current by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    val finish by rememberUpdatedState(onFinished)
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val plain = MaterialTheme.colorScheme.onSurface.copy(alpha = .2f)
    val span = (range.endInclusive - range.start).coerceAtLeast(.0001f)

    fun settle(raw: Float): Float {
        val inRange = raw.coerceIn(range)
        return when {
            intervals > 0 -> {
                val step = span / intervals
                range.start + ((inRange - range.start) / step).roundToInt() * step
            }
            detent != null && abs(inRange - detent) < span * DETENT -> detent
            else -> inRange
        }
    }

    Box(
        modifier
            .fillMaxWidth()
            .height(48.dp)
            // A thumb at the end of the track would start the back gesture instead.
            .systemGestureExclusion { place ->
                val inset = (place.size.height - thumbHeight) / 2
                Rect(0f, inset, place.size.width.toFloat(), place.size.height - inset)
            }
            .semantics {
                contentDescription = label
                stateDescription = valueText
                progressBarRangeInfo =
                    ProgressBarRangeInfo(value, range, (intervals - 1).coerceAtLeast(0))
                setProgress { target ->
                    val settled = settle(target)
                    if (settled == current) return@setProgress false
                    change(settled)
                    finish()
                    true
                }
            }
            .pointerInput(range.start, range.endInclusive, intervals, detent, isRtl) {
                val thumb = ThumbWidth.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val length = (size.width - thumb).coerceAtLeast(1f)
                    var raw = current
                    var last = current
                    fun report() {
                        val next = settle(raw)
                        if (next == last) return
                        last = next
                        if (intervals > 0 || next == detent) {
                            view.performHapticFeedback(HapticFeedbackConstants.SEGMENT_TICK)
                        }
                        change(next)
                    }
                    fun move(delta: Float) {
                        raw = (raw + (if (isRtl) -delta else delta) / length * span).coerceIn(range)
                        report()
                    }
                    val start =
                        awaitTouchSlopOrCancellation(down.id) { pointer, over ->
                            if (abs(over.x) >= abs(over.y)) {
                                pointer.consume()
                                view.keepTouches()
                                move(over.x)
                            }
                        }
                    if (start != null) {
                        drag(start.id) {
                            move(it.position.x - it.previousPosition.x)
                            it.consume()
                        }
                        finish()
                    } else {
                        // Not a drag, so either a tap or the page that scrolls.
                        val up = currentEvent.changes.firstOrNull { it.id == down.id }
                        if (up != null && up.changedToUp()) {
                            val part = ((up.position.x - thumb / 2) / length).coerceIn(0f, 1f)
                            raw = range.start + (if (isRtl) 1f - part else part) * span
                            report()
                            finish()
                        }
                    }
                }
            }
            .drawBehind {
                val thumb = Size(ThumbWidth.toPx(), ThumbHeight.toPx())
                val track = TrackHeight.toPx()
                val part = ((value - range.start) / span).coerceIn(0f, 1f)
                val x = (size.width - thumb.width) * if (isRtl) 1f - part else part
                val top = Offset(0f, (size.height - track) / 2)
                val area = Size(size.width, track)
                if (colors.size > 1) {
                    val brush = Brush.horizontalGradient(if (isRtl) colors.reversed() else colors)
                    drawRoundRect(brush, top, area, CornerRadius(track / 2))
                } else {
                    drawRoundRect(plain, top, area, CornerRadius(track / 2))
                }
                val place = Offset(x, (size.height - thumb.height) / 2)
                val round = CornerRadius(thumb.height / 2)
                // A white card would hide the white thumb.
                for ((grow, drop, alpha) in ThumbShadow) {
                    val by = grow.dp.toPx()
                    drawRoundRect(
                        Color.Black.copy(alpha = alpha),
                        place + Offset(-by, drop.dp.toPx() - by),
                        Size(thumb.width + 2 * by, thumb.height + 2 * by),
                        CornerRadius(round.x + by),
                    )
                }
                drawRoundRect(Color.White, place, thumb, round)
            }
    )
}

private fun View.keepTouches() = parent?.requestDisallowInterceptTouchEvent(true)

/** The name and the value of something above the control that changes it. */
@Composable
fun HenshinControlTitle(title: String, value: String, modifier: Modifier = Modifier) {
    Row(
        // The control tells both.
        modifier.fillMaxWidth().clearAndSetSemantics {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            title,
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

/** What both ends of a slider mean. */
@Composable
fun HenshinSliderEnds(start: String, end: String) {
    Row(Modifier.fillMaxWidth().clearAndSetSemantics {}) {
        val style = MaterialTheme.typography.bodySmall
        val color = MaterialTheme.colorScheme.onSurfaceVariant
        Text(start, Modifier.weight(1f), style = style, color = color, maxLines = 1)
        Text(end, style = style, color = color, maxLines = 1)
    }
}

/** A round button with a minus or a plus. */
@Composable
fun HenshinStepButton(isPlus: Boolean, description: String, enabled: Boolean, onClick: () -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurface
    Box(
        Modifier.size(44.dp)
            .alpha(if (enabled) 1f else .4f)
            .clip(CircleShape)
            .background(ink.copy(alpha = .12f))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(14.dp)) {
            val line = 2.dp.toPx()
            drawLine(ink, Offset(0f, center.y), Offset(size.width, center.y), line, StrokeCap.Round)
            if (isPlus) {
                drawLine(ink, Offset(center.x, 0f), Offset(center.x, size.height), line, StrokeCap.Round)
            }
        }
    }
}

/** A slider of a card with its name, its value and what both ends mean. */
@Composable
fun HenshinSliderRow(
    title: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    detent: Float? = null,
    colors: List<Color> = emptyList(),
    ends: Pair<String, String>? = null,
) {
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 8.dp)) {
        HenshinControlTitle(title, valueText)
        HenshinSlider(value, range, title, valueText, onChange, detent = detent, colors = colors)
        if (ends != null) {
            Box(Modifier.padding(bottom = 6.dp)) { HenshinSliderEnds(ends.first, ends.second) }
        }
    }
}
