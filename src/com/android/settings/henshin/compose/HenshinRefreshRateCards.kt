/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.henshin.compose

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.settings.R
import com.android.settings.henshin.HenshinRefreshRateState
import com.android.settings.henshin.HenshinRefreshRates
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** The dial, the choices and what the choice means. */
@Composable
fun RefreshRateChoiceCard(state: HenshinRefreshRateState, onChoose: (Int) -> Unit) {
    val card = rememberHenshinCard(Unit)
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        RefreshRateDial(state)
        ChoiceBar(state, card, onChoose)
        Text(
            choiceDescription(state),
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            style =
                MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 16.sp,
                    lineHeight = 22.sp,
                    lineBreak = LineBreak.Heading,
                ),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            minLines = 2,
        )
        EstimateCard(state, card)
    }
}

private const val DIAL_START = 150f
private const val DIAL_SWEEP = 240f
private const val DIAL_TICKS = 48

/** The arc is the highest rate of the choice, and the number is the rate of the screen now. */
@Composable
private fun RefreshRateDial(state: HenshinRefreshRateState) {
    val rates = state.rates
    fun part(rate: Int) =
        ((rate - rates.lowest).toFloat() / (rates.highest - rates.lowest).coerceAtLeast(1))
            .coerceIn(0f, 1f)
    // Only a new choice moves the arc. Moving it with the rate would raise the rate again.
    val reach = remember { Animatable(part(rates.ceiling(state.choice))) }
    LaunchedEffect(state.choice) {
        reach.animateTo(
            part(rates.ceiling(state.choice)),
            spring(dampingRatio = .75f, stiffness = 140f),
        )
    }
    val colors = MaterialTheme.colorScheme
    val rateColor = rateColor()
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.bodyMedium
    Box(
        Modifier.widthIn(max = 380.dp)
            .padding(top = 6.dp)
            .fillMaxWidth()
            // The arc is open at the bottom, where the box ends earlier than the circle.
            .aspectRatio(1.22f),
        contentAlignment = Alignment.TopCenter,
    ) {
        Canvas(Modifier.fillMaxSize().clearAndSetSemantics {}) {
            val line = 12.dp.toPx()
            val radius = minOf(size.width / 2, size.height / 1.54f) - line
            val center = Offset(size.width / 2, radius + line)
            val corner = Offset(center.x - radius, center.y - radius)
            val square = Size(radius * 2, radius * 2)
            val stroke = Stroke(line, cap = StrokeCap.Round)
            fun at(part: Float, distance: Float): Offset {
                val angle = Math.toRadians((DIAL_START + DIAL_SWEEP * part).toDouble())
                return center + Offset(cos(angle).toFloat(), sin(angle).toFloat()) * distance
            }
            drawArc(
                colors.onSurface.copy(alpha = .1f),
                DIAL_START,
                DIAL_SWEEP,
                useCenter = false,
                topLeft = corner,
                size = square,
                style = stroke,
            )
            drawArc(
                rateColor,
                DIAL_START,
                DIAL_SWEEP * reach.value.coerceIn(.002f, 1f),
                useCenter = false,
                topLeft = corner,
                size = square,
                style = stroke,
            )
            val outer = radius - line * 1.3f
            for (tick in 0..DIAL_TICKS) {
                val part = tick.toFloat() / DIAL_TICKS
                drawLine(
                    colors.onSurfaceVariant.copy(alpha = .4f),
                    at(part, outer),
                    at(part, outer - 11.dp.toPx()),
                    1.5.dp.toPx(),
                    StrokeCap.Round,
                )
            }
            for (rate in rates.rates) {
                val inner = outer - 20.dp.toPx()
                drawLine(
                    colors.onSurface.copy(alpha = .8f),
                    at(part(rate), outer),
                    at(part(rate), inner),
                    2.dp.toPx(),
                    StrokeCap.Round,
                )
                val text = measurer.measure(rate.toString(), labelStyle)
                val middle = at(part(rate), inner - 17.dp.toPx())
                drawText(
                    text,
                    colors.onSurfaceVariant,
                    middle - Offset(text.size.width / 2f, text.size.height / 2f),
                )
            }
        }
        Column(
            Modifier.fillMaxHeight(.845f),
            verticalArrangement = Arrangement.Bottom,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                state.now.toString(),
                style = bigNumber(104.dp),
                color = colors.onSurface,
                maxLines = 1,
                softWrap = false,
            )
            Text(
                if (state.choice > 0) "Hz"
                else "Hz, " + choiceName(state.choice, isShort = false).lowercase(),
                style =
                    MaterialTheme.typography.titleLarge.copy(
                        fontSize = 18.sp,
                        lineHeight = 24.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                color = colors.onSurfaceVariant,
            )
        }
    }
}

/** The choices in one bar, with a thumb that slides to the chosen one. */
@Composable
private fun ChoiceBar(state: HenshinRefreshRateState, card: HenshinCard, onChoose: (Int) -> Unit) {
    val choices = state.rates.choices
    val selected = choices.indexOf(state.choice).coerceAtLeast(0)
    val place by
        animateFloatAsState(
            selected.toFloat(),
            spring(dampingRatio = .78f, stiffness = 480f),
            label = "refreshRateThumb",
        )
    val (thumb, onThumb) = activeColors()
    BoxWithConstraints(
        Modifier.fillMaxWidth().height(62.dp).then(card.ground()).padding(7.dp)
    ) {
        val width = maxWidth / choices.size
        val shape = RoundedCornerShape(20.dp)
        Box(
            Modifier.offset(x = width * place).width(width).height(48.dp).clip(shape).background(thumb)
        )
        Row(Modifier.fillMaxSize().selectableGroup()) {
            choices.forEachIndexed { index, choice ->
                Box(
                    Modifier.weight(1f)
                        .height(48.dp)
                        .clip(shape)
                        .selectable(
                            selected = index == selected,
                            role = Role.RadioButton,
                            onClick = { onChoose(choice) },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        choiceName(choice, isShort = choices.size > 4),
                        Modifier.padding(horizontal = 2.dp),
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 16.sp),
                        fontWeight = FontWeight.Medium,
                        color =
                            if (index == selected) onThumb else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun choiceName(choice: Int, isShort: Boolean): String =
    when {
        choice == HenshinRefreshRates.AUTOMATIC -> stringResource(R.string.henshin_refresh_rate_auto)
        choice == HenshinRefreshRates.HIGHEST -> stringResource(R.string.henshin_refresh_rate_high)
        isShort -> choice.toString()
        else -> stringResource(R.string.henshin_refresh_rate_hz, choice)
    }

@Composable
private fun choiceDescription(state: HenshinRefreshRateState): String {
    val highest = state.rates.highest
    return when {
        state.batterySaver -> stringResource(R.string.henshin_refresh_rate_saver)
        state.choice == HenshinRefreshRates.AUTOMATIC ->
            stringResource(R.string.henshin_refresh_rate_auto_description, highest)
        state.choice == HenshinRefreshRates.HIGHEST ->
            stringResource(R.string.henshin_refresh_rate_high_description, highest)
        state.choice == HenshinRefreshRates.STANDARD ->
            stringResource(R.string.henshin_refresh_rate_standard_description, state.choice)
        else -> stringResource(R.string.henshin_refresh_rate_limit_description, state.choice)
    }
}

private const val LEVELS = 4

/** How smooth the choice is and how much power it needs, compared with the other choices. */
@Composable
private fun EstimateCard(state: HenshinRefreshRateState, card: HenshinCard) {
    val rates = state.rates
    val smooth =
        (LEVELS.toFloat() * rates.ceiling(state.choice) / rates.highest).roundToInt().coerceIn(1, 4)
    val power =
        when (state.choice) {
            HenshinRefreshRates.HIGHEST -> LEVELS
            HenshinRefreshRates.AUTOMATIC -> LEVELS - 1
            else -> (smooth - 1).coerceAtLeast(1)
        }
    Row(
        Modifier.fillMaxWidth().then(card.ground()).padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        Estimate(
            stringResource(R.string.henshin_refresh_rate_smoothness),
            smooth,
            rateColor(),
            Modifier.weight(1f),
        )
        Estimate(
            stringResource(R.string.henshin_refresh_rate_battery),
            power,
            Color(0xFFFF9F0A),
            Modifier.weight(1f),
        )
    }
}

@Composable
private fun Estimate(name: String, level: Int, color: Color, modifier: Modifier) {
    val description = stringResource(R.string.henshin_refresh_rate_level, name, level, LEVELS)
    Column(
        modifier.clearAndSetSemantics { contentDescription = description },
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            name,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(LEVELS) {
                Box(
                    Modifier.weight(1f)
                        .height(7.dp)
                        .clip(CircleShape)
                        .background(
                            if (it < level) color
                            else MaterialTheme.colorScheme.onSurface.copy(alpha = .14f)
                        )
                )
            }
        }
    }
}

/** The switch of the indicator in the status bar and its three styles. */
@Composable
fun RefreshRateIndicatorCard(
    state: HenshinRefreshRateState,
    onShow: (Boolean) -> Unit,
    onStyle: (Int) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth()
                .toggleable(value = state.indicator, role = Role.Switch, onValueChange = onShow)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    stringResource(R.string.henshin_refresh_rate_indicator_show),
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.onSurface,
                )
                Text(
                    stringResource(
                        if (state.indicatorAtIcons) R.string.henshin_refresh_rate_indicator_at_icons
                        else R.string.henshin_refresh_rate_indicator_at_clock
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            }
            HenshinSwitch(state.indicator)
        }
        Row(
            Modifier.fillMaxWidth()
                .alpha(if (state.indicator) 1f else .4f)
                .selectableGroup()
                .padding(start = 14.dp, end = 14.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            StyleTile(RefreshRateArt.STYLE_CLASSIC, R.string.henshin_refresh_rate_style_classic, state, onStyle)
            StyleTile(RefreshRateArt.STYLE_LINES, R.string.henshin_refresh_rate_style_lines, state, onStyle)
            StyleTile(RefreshRateArt.STYLE_BADGE, R.string.henshin_refresh_rate_style_badge, state, onStyle)
        }
    }
}

@Composable
private fun RowScope.StyleTile(
    style: Int,
    name: Int,
    state: HenshinRefreshRateState,
    onStyle: (Int) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val isSelected = state.indicatorStyle == style
    val shape = RoundedCornerShape(18.dp)
    Column(
        Modifier.weight(1f)
            .clip(shape)
            .background(
                if (isSelected) colors.primary.copy(alpha = .16f)
                else colors.onSurface.copy(alpha = .05f)
            )
            .border(
                2.dp,
                if (isSelected) colors.primary else colors.onSurface.copy(alpha = .12f),
                shape,
            )
            .selectable(
                selected = isSelected,
                enabled = state.indicator,
                role = Role.RadioButton,
                onClick = { onStyle(style) },
            )
            .padding(start = 4.dp, end = 4.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Box(Modifier.height(56.dp).padding(top = 4.dp), contentAlignment = Alignment.Center) {
            RefreshRateSample(
                style,
                rate = state.rates.highest,
                highest = state.rates.highest,
                automatic = state.choice == HenshinRefreshRates.AUTOMATIC,
                color = colors.onSurface,
                scale = 1.3f,
            )
        }
        Text(
            stringResource(name),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurface,
            autoSize = TextAutoSize.StepBased(11.sp, 14.sp, .5.sp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
