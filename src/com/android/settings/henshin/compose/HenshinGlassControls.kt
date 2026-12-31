/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.henshin.compose

import android.widget.SeekBar
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.android.settings.henshin.HenshinLiquidSeekBar
import kotlin.math.roundToInt

/**
 * One row of a group with a name and a value, above the control that changes it.
 *
 * @param value what the control shows at its end, such as "50%"
 */
@Composable
fun GlassSliderRow(
    title: String,
    value: String,
    from: Float,
    to: Float,
    current: Float,
    onChange: (Float) -> Unit,
    steps: Int = 0,
    onChangeFinished: () -> Unit = {},
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = title,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LiquidSeekBar(title, from, to, current, onChange, steps, onChangeFinished)
    }
}

/** A slider without a number: [low] and [high] say what is to be found at its ends. */
@Composable
fun GlassFeelRow(
    title: String,
    low: String,
    high: String,
    current: Float,
    onChange: (Float) -> Unit,
    from: Float = 0f,
    to: Float = 1f,
) {
    val quiet = MaterialTheme.typography.bodySmall
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 14.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        LiquidSeekBar(title, from, to, current, onChange, modifier = Modifier.reach(BAR_INSET))
        Row(
            // The bar says how far along it is, which is more than these do.
            Modifier.fillMaxWidth().clearAndSetSemantics {},
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(low, style = quiet, color = color)
            Text(high, style = quiet, color = color)
        }
    }
}

@Composable
private fun LiquidSeekBar(
    title: String,
    from: Float,
    to: Float,
    current: Float,
    onChange: (Float) -> Unit,
    steps: Int = 0,
    onChangeFinished: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val currentOnChange by rememberUpdatedState(onChange)
    val onChangeFinishedCurrent by rememberUpdatedState(onChangeFinished)
    // A SeekBar steps in ints; use the real steps for a stepped slider and fine increments
    // otherwise so the float values keep their precision through the round trip.
    val rangeMax = if (steps > 0) steps + 1 else 10_000
    fun progressOf(value: Float): Int {
        val fraction = if (to > from) ((value - from) / (to - from)).coerceIn(0f, 1f) else 0f
        return (fraction * rangeMax).roundToInt()
    }
    AndroidView(
        factory = { context ->
            HenshinLiquidSeekBar(context, null).apply {
                max = rangeMax
                contentDescription = title
                setOnSeekBarChangeListener(
                    object : SeekBar.OnSeekBarChangeListener {
                        override fun onProgressChanged(
                            seekBar: SeekBar?,
                            progress: Int,
                            fromUser: Boolean,
                        ) {
                            if (fromUser) {
                                currentOnChange(
                                    (from + progress.toFloat() / rangeMax * (to - from))
                                        .coerceIn(from, to)
                                )
                            }
                        }

                        override fun onStartTrackingTouch(seekBar: SeekBar?) {}

                        override fun onStopTrackingTouch(seekBar: SeekBar?) {
                            onChangeFinishedCurrent()
                        }
                    }
                )
            }
        },
        update = { seekBar -> seekBar.progress = progressOf(current) },
        modifier = modifier.fillMaxWidth().height(48.dp),
    )
}

/** What a bar keeps free for its thumb, less what is left so that the thumb stays on the card. */
private val BAR_INSET = 14.dp

/** Wider by [more] on both sides than there is room for. */
private fun Modifier.reach(more: Dp) =
    layout { measurable, constraints ->
        val extra = more.roundToPx()
        val wide = constraints.maxWidth + 2 * extra
        val placeable = measurable.measure(constraints.copy(minWidth = wide, maxWidth = wide))
        layout(constraints.maxWidth, placeable.height) { placeable.place(-extra, 0) }
    }

/** A switch row of a group. The whole row toggles. */
@Composable
fun GlassSwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .toggleable(checked, role = Role.Switch, onValueChange = onChange)
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .heightIn(min = 44.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        HenshinSwitch(checked)
    }
}

/** One of a few named choices, as a row of chips. */
@Composable
fun GlassChoiceRow(
    title: String,
    choices: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            choices.forEachIndexed { index, choice ->
                val isSelected = index == selected
                Box(
                    modifier =
                        Modifier.weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (isSelected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceVariant
                            )
                            .clickable(role = Role.RadioButton) { onSelect(index) }
                            .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = choice,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        color =
                            if (isSelected) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
