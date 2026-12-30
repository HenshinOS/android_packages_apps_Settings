/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.henshin.compose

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
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.settings.R
import com.android.settings.henshin.HenshinDisplayState
import com.android.settings.henshin.HenshinDisplayTile
import com.android.settings.henshin.HenshinRefreshRateState
import com.android.settings.henshin.HenshinRefreshRates
import kotlin.math.abs
import kotlin.math.roundToInt

private val Gap = 12.dp
private val TopHeight = 272.dp

/** The text of a tile, a little smaller than that of a row. */
@Composable
private fun tileTitle() =
    MaterialTheme.typography.bodyLarge.copy(
        fontSize = 16.sp,
        lineHeight = 21.sp,
        fontWeight = FontWeight.Medium,
    )

@Composable
private fun tileStatus() =
    MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 19.sp)

/** The refresh rate, the brightness and the tiles at the top of the Display page. */
@Composable
fun DisplayDashboard(
    state: HenshinDisplayState,
    refresh: HenshinRefreshRateState,
    onBrightness: (Int) -> Unit,
    onBrightnessBlocked: () -> Unit,
    onRefresh: () -> Unit,
) {
    val card = rememberHenshinCard(state.look)
    Column(
        Modifier.fillMaxWidth().padding(start = 16.dp, top = 4.dp, end = 16.dp),
        verticalArrangement = Arrangement.spacedBy(Gap),
    ) {
        if (refresh.rates.isAdjustable) {
            Row(
                Modifier.fillMaxWidth().height(TopHeight),
                horizontalArrangement = Arrangement.spacedBy(Gap),
            ) {
                RefreshRateTile(refresh, card, onRefresh, Modifier.weight(1f).fillMaxHeight())
                BrightnessSlab(
                    state,
                    card,
                    isVertical = true,
                    onBrightness,
                    onBrightnessBlocked,
                    Modifier.width(104.dp).fillMaxHeight(),
                )
            }
        } else {
            BrightnessSlab(
                state,
                card,
                isVertical = false,
                onBrightness,
                onBrightnessBlocked,
                Modifier.fillMaxWidth().height(76.dp),
            )
        }
        state.tiles.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(Gap)) {
                pair.forEach { DisplayTile(it, card, Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun RefreshRateTile(
    state: HenshinRefreshRateState,
    card: HenshinCard,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier
            .then(card.ground())
            .clip(card.shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.henshin_refresh_rate),
                Modifier.weight(1f),
                style = tileTitle(),
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            HenshinChevron()
        }
        Row(Modifier.weight(1f).padding(top = 14.dp)) {
            Text(
                state.now.toString(),
                Modifier.alignByBaseline(),
                // The tile has a fixed height, so the number does not grow with the font size.
                style = bigNumber(92.dp),
                color = colors.onSurface,
                maxLines = 1,
                softWrap = false,
            )
            Text(
                "Hz",
                Modifier.alignByBaseline().padding(start = 8.dp),
                style = MaterialTheme.typography.titleLarge,
                color = colors.onSurfaceVariant,
            )
        }
        RateHistory(state, Modifier.fillMaxWidth().height(46.dp))
        Text(
            refreshRateSummary(state),
            Modifier.padding(top = 10.dp),
            style = tileStatus(),
            color = colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun refreshRateSummary(state: HenshinRefreshRateState): String =
    when (state.choice) {
        HenshinRefreshRates.AUTOMATIC -> stringResource(R.string.henshin_refresh_rate_auto_summary)
        HenshinRefreshRates.HIGHEST ->
            stringResource(R.string.henshin_refresh_rate_high_summary, state.rates.highest)
        else -> stringResource(R.string.henshin_refresh_rate_limit_summary, state.choice)
    }

/** The last changes of the rate. It is only drawn at a change, as drawing raises the rate. */
@Composable
private fun RateHistory(state: HenshinRefreshRateState, modifier: Modifier) {
    val accent = rateColor()
    val guide = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .35f)
    val rates = state.rates
    val history = state.history
    val path = remember { Path() }
    Canvas(modifier.clearAndSetSemantics {}) {
        val inset = 3.dp.toPx()
        val height = size.height - inset * 2
        fun y(rate: Int): Float {
            val span = (rates.highest - rates.lowest).coerceAtLeast(1)
            return inset + height * (1f - ((rate - rates.lowest).toFloat() / span).coerceIn(0f, 1f))
        }
        val dashes = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 6.dp.toPx()))
        for (rate in rates.rates) {
            drawLine(guide, Offset(0f, y(rate)), Offset(size.width, y(rate)), 1f, pathEffect = dashes)
        }
        if (history.isEmpty()) return@Canvas
        val step = (size.width - inset * 2) / history.size
        val bend = step * .3f
        path.rewind()
        path.moveTo(inset, y(history.first()))
        history.forEachIndexed { index, rate ->
            val from = inset + step * index
            if (index > 0) {
                val before = y(history[index - 1])
                path.cubicTo(from, before, from, y(rate), from + bend, y(rate))
            }
            val isLast = index == history.lastIndex
            path.lineTo(from + step - if (isLast) 0f else bend, y(rate))
        }
        drawPath(
            path,
            accent,
            style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

/**
 * The brightness as a slab that fills up. A drag moves it from where it is, so that touching it
 * while scrolling the page changes nothing.
 */
@Composable
private fun BrightnessSlab(
    state: HenshinDisplayState,
    card: HenshinCard,
    isVertical: Boolean,
    onBrightness: (Int) -> Unit,
    onBlocked: () -> Unit,
    modifier: Modifier,
) {
    val view = LocalView.current
    val change by rememberUpdatedState(onBrightness)
    val blocked by rememberUpdatedState(onBlocked)
    // While the finger moves, the slab follows the finger and not the rounded setting.
    var dragged by remember { mutableStateOf<Float?>(null) }
    val percent = dragged ?: state.brightness.toFloat()
    val shown = percent.roundToInt()
    val (fill, onFill) = activeColors()
    val label = stringResource(R.string.brightness)
    val ink = MaterialTheme.colorScheme.onSurface
    val isRtl =
        LocalLayoutDirection.current ==
            LayoutDirection.Rtl
    Box(
        modifier
            .then(card.ground())
            .clip(card.shape)
            .drawBehind {
                drawRect(ink, alpha = .07f)
                val part = percent / 100f
                if (isVertical) {
                    val height = size.height * part
                    drawRect(fill, Offset(0f, size.height - height), Size(size.width, height))
                } else {
                    val width = size.width * part
                    drawRect(
                        fill,
                        Offset(if (isRtl) size.width - width else 0f, 0f),
                        Size(width, size.height),
                    )
                }
            }
            .pointerInput(isVertical, isRtl, state.brightnessEnabled) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    if (!state.brightnessEnabled) {
                        blocked()
                        return@awaitEachGesture
                    }
                    if (isVertical) view.keepGesture()
                    var value = state.brightness.toFloat()
                    fun move(delta: Offset) {
                        val part =
                            if (isVertical) -delta.y / size.height
                            else (if (isRtl) -delta.x else delta.x) / size.width
                        val before = value.roundToInt()
                        value = (value + part * 100f).coerceIn(0f, 100f)
                        dragged = value
                        if (value.roundToInt() != before) change(value.roundToInt())
                    }
                    val start =
                        awaitTouchSlopOrCancellation(down.id) { pointer, over ->
                            val along = if (isVertical) over.y else over.x
                            val across = if (isVertical) over.x else over.y
                            if (abs(along) >= abs(across)) {
                                pointer.consume()
                                view.keepGesture()
                                move(over)
                            }
                        } ?: return@awaitEachGesture
                    try {
                        drag(start.id) {
                            move(it.position - it.previousPosition)
                            it.consume()
                        }
                    } finally {
                        dragged = null
                    }
                }
            }
            .clearAndSetSemantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(percent, 0f..100f)
                if (state.brightnessEnabled) {
                    setProgress {
                        change(it.roundToInt().coerceIn(0, 100))
                        true
                    }
                } else {
                    disabled()
                }
            }
    ) {
        SlabLabels(shown, isVertical, ink)
        // The same on top of the light, only where the light is.
        SlabLabels(
            shown,
            isVertical,
            onFill,
            Modifier.drawWithContent {
                val dark = 1f - percent / 100f
                val left = if (!isVertical && isRtl) size.width * dark else 0f
                val right = if (!isVertical && !isRtl) size.width * (1f - dark) else size.width
                val top = if (isVertical) size.height * dark else 0f
                clipRect(left, top, right, size.height) { this@drawWithContent.drawContent() }
            },
        )
    }
}

@Composable
private fun BoxScope.SlabLabels(
    percent: Int,
    isVertical: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Box(modifier.matchParentSize()) {
        Text(
            "$percent%",
            if (isVertical) Modifier.align(Alignment.TopCenter).padding(top = 18.dp)
            else Modifier.align(Alignment.CenterEnd).padding(end = 20.dp),
            style = tileTitle(),
            color = color,
            maxLines = 1,
        )
        Icon(
            painterResource(R.drawable.henshin_glyph_display),
            contentDescription = null,
            modifier =
                (if (isVertical) Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp)
                    else Modifier.align(Alignment.CenterStart).padding(start = 20.dp))
                    .size(30.dp),
            tint = color,
        )
    }
}

private fun View.keepGesture() = parent?.requestDisallowInterceptTouchEvent(true)

@Composable
private fun DisplayTile(tile: HenshinDisplayTile, card: HenshinCard, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val isOn = tile.checked == true
    val (ground, onGround) = activeColors()
    val ink = if (isOn) onGround else colors.onSurface
    val status =
        tile.status
            ?: stringResource(if (isOn) R.string.switch_on_text else R.string.switch_off_text)
    val touch =
        if (tile.checked == null) {
            Modifier.clickable(role = Role.Button, onClick = tile.onToggle)
        } else {
            Modifier.toggleable(value = isOn, role = Role.Switch) { tile.onToggle() }
        }
    Box(
        modifier
            .then(card.ground(withLight = !isOn))
            .clip(card.shape)
            .background(if (isOn) ground else Color.Transparent)
            .then(touch)
            .heightIn(min = 116.dp)
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            Icon(
                painterResource(tile.icon),
                contentDescription = null,
                modifier = Modifier.size(24.dp),
                tint = ink,
            )
            Spacer(Modifier.height(24.dp))
            Text(
                stringResource(tile.title),
                // The same height for a title that had to shrink.
                modifier =
                    Modifier.heightIn(min = with(LocalDensity.current) { 21.sp.toDp() }),
                style = tileTitle(),
                color = ink,
                autoSize = TextAutoSize.StepBased(13.sp, 16.sp, .5.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                status,
                style = tileStatus(),
                color = if (isOn) ink.copy(alpha = .7f) else colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (tile.checked == null) {
            ColorStrip(Modifier.align(Alignment.TopEnd).padding(16.dp))
        } else if (tile.onOpen != null) {
            // The rest of a tile with a switch does not open its page.
            val description =
                stringResource(R.string.henshin_display_open, stringResource(tile.title))
            Box(
                Modifier.align(Alignment.TopEnd)
                    .size(52.dp)
                    .clip(CircleShape)
                    .clickable(
                        onClickLabel = description,
                        role = Role.Button,
                        onClick = tile.onOpen,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(
                    Modifier.size(7.dp, 12.dp).clearAndSetSemantics {
                        contentDescription = description
                    }
                ) {
                    val path = Path()
                    val start = if (isRtl()) size.width else 0f
                    path.moveTo(start, 0f)
                    path.lineTo(size.width - start, size.height / 2)
                    path.lineTo(start, size.height)
                    drawPath(
                        path,
                        ink.copy(alpha = .55f),
                        style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }
            }
        }
    }
}

private val StripColors =
    listOf(0xFFFF453A, 0xFFFFB02E, 0xFF34C759, 0xFF0A84FF, 0xFFBF5AF2).map { Color(it) }

/** The colors that the page behind the tile changes. */
@Composable
private fun ColorStrip(modifier: Modifier) {
    Canvas(modifier.size(65.dp, 21.dp).clip(RoundedCornerShape(6.dp))) {
        val part = size.width / StripColors.size
        StripColors.forEachIndexed { index, color ->
            drawRect(color, Offset(part * index, 0f), Size(part + 1f, size.height))
        }
    }
}

private fun DrawScope.isRtl() =
    layoutDirection == LayoutDirection.Rtl
