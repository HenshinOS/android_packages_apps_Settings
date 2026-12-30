/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.henshin.compose

import android.content.res.Configuration
import androidx.annotation.StringRes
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.settings.R
import com.android.settings.henshin.HenshinTextSizeState
import com.android.settingslib.Utils
import kotlin.math.roundToInt

/**
 * A chat with the sizes of the sliders, before they are set. The card keeps its height, so that the
 * sliders stay below the finger.
 */
@Composable
fun TextSizeSample(state: HenshinTextSizeState) {
    val context = LocalContext.current
    val sized =
        remember(context, state.fontScale, state.sizeDpi) {
            val configuration =
                Configuration(context.resources.configuration).apply {
                    fontScale = state.fontScale
                    densityDpi = state.sizeDpi
                }
            Density(context.createConfigurationContext(configuration))
        }
    Box(Modifier.fillMaxWidth().height(226.dp).clipToBounds()) {
        CompositionLocalProvider(LocalDensity provides sized) {
            Column(
                Modifier.fillMaxWidth()
                    .wrapContentHeight(Alignment.Top, unbounded = true)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val name = stringResource(R.string.henshin_text_sample_name)
                    Box(
                        Modifier.size(34.dp).background(Color(0xFF7355C5), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            name.take(1),
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Text(
                        name,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                }
                Message(R.string.henshin_text_sample_1, isMine = false)
                Message(R.string.henshin_text_sample_2, isMine = true)
                Message(R.string.henshin_text_sample_3, isMine = false)
            }
        }
    }
}

@Composable
private fun Message(@StringRes text: Int, isMine: Boolean) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.fillMaxWidth(),
        contentAlignment = if (isMine) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Text(
            stringResource(text),
            Modifier.widthIn(max = 280.dp)
                .background(
                    if (isMine) colors.primary else colors.onSurface.copy(alpha = .12f),
                    RoundedCornerShape(20.dp),
                )
                .padding(horizontal = 14.dp, vertical = 9.dp),
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
            color = if (isMine) colors.onPrimary else colors.onSurface,
        )
    }
}

@Composable
fun FontSizeRow(state: HenshinTextSizeState, onSave: () -> Unit) {
    StepRow(
        title = R.string.henshin_text_size,
        valueText = Utils.formatPercentage(state.fontScale.toDouble()),
        index = state.font,
        count = state.fontScales.size,
        onMove = { state.font = it },
        onSave = onSave,
    )
}

@Composable
fun DisplaySizeRow(state: HenshinTextSizeState, onSave: () -> Unit) {
    StepRow(
        title = R.string.henshin_display_zoom,
        valueText = state.sizes.getOrNull(state.size)?.second.orEmpty(),
        index = state.size,
        count = state.sizes.size,
        onMove = { state.size = it },
        onSave = onSave,
    )
}

/** A slider with a few steps between a minus and a plus. */
@Composable
private fun StepRow(
    @StringRes title: Int,
    valueText: String,
    index: Int,
    count: Int,
    onMove: (Int) -> Unit,
    onSave: () -> Unit,
) {
    val name = stringResource(title)
    fun step(to: Int) {
        onMove(to)
        onSave()
    }
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 10.dp)) {
        HenshinControlTitle(name, valueText, Modifier.padding(bottom = 4.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            HenshinStepButton(
                isPlus = false,
                stringResource(R.string.henshin_text_smaller, name),
                enabled = index > 0,
            ) {
                step(index - 1)
            }
            HenshinSlider(
                value = index.toFloat(),
                range = 0f..(count - 1).coerceAtLeast(1).toFloat(),
                label = name,
                valueText = valueText,
                onChange = { onMove(it.roundToInt()) },
                modifier = Modifier.weight(1f),
                onFinished = onSave,
                intervals = (count - 1).coerceAtLeast(1),
            )
            HenshinStepButton(
                isPlus = true,
                stringResource(R.string.henshin_text_larger, name),
                enabled = index < count - 1,
            ) {
                step(index + 1)
            }
        }
    }
}

private const val WIDTH_STEP_DP = 10

/** The display size as the smallest width, which Android only has in the developer options. */
@Composable
fun SmallestWidthCard(state: HenshinTextSizeState, onApply: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current
    val dpi = state.writtenDpi
    val written = state.width.toIntOrNull() ?: state.widthOf(state.dpi)
    val name = stringResource(R.string.henshin_width_title)
    fun step(by: Int) {
        state.width = (written + by).coerceIn(state.widths).toString()
    }
    Column(
        Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column {
            Text(name, style = MaterialTheme.typography.bodyLarge, color = colors.onSurface)
            Text(
                stringResource(R.string.henshin_width_description),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            HenshinStepButton(
                isPlus = false,
                stringResource(R.string.henshin_text_smaller, name),
                enabled = written > state.widths.first,
            ) {
                step(-WIDTH_STEP_DP)
            }
            Row(
                Modifier.weight(1f)
                    .heightIn(min = 54.dp)
                    .background(colors.onSurface.copy(alpha = .07f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                val numberStyle =
                    MaterialTheme.typography.titleLarge.copy(
                        fontSize = 24.sp,
                        lineHeight = 30.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface,
                        textAlign = TextAlign.End,
                    )
                // As wide as the number, so that the unit stays next to it in the middle.
                val numberWidth =
                    with(LocalDensity.current) {
                        rememberTextMeasurer().measure(state.width, numberStyle).size.width.toDp()
                    }
                BasicTextField(
                    value = state.width,
                    onValueChange = { text -> state.width = text.filter(Char::isDigit).take(4) },
                    modifier =
                        Modifier.width((numberWidth + 4.dp).coerceAtLeast(24.dp)).semantics {
                            contentDescription = name
                        },
                    textStyle = numberStyle,
                    keyboardOptions =
                        KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Done,
                        ),
                    keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                    singleLine = true,
                    cursorBrush = SolidColor(colors.primary),
                )
                Text(
                    stringResource(R.string.henshin_width_unit),
                    Modifier.padding(start = 6.dp),
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.onSurfaceVariant,
                )
            }
            HenshinStepButton(
                isPlus = true,
                stringResource(R.string.henshin_text_larger, name),
                enabled = written < state.widths.last,
            ) {
                step(WIDTH_STEP_DP)
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                if (dpi == null) {
                    stringResource(
                        R.string.henshin_width_limits,
                        state.widths.first,
                        state.widths.last,
                    )
                } else {
                    stringResource(R.string.henshin_width_dpi, dpi)
                },
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                color = if (dpi == null) colors.error else colors.onSurfaceVariant,
            )
            val isNew = dpi != null && dpi != state.dpi
            Text(
                stringResource(
                    if (dpi == state.dpi) R.string.henshin_width_applied
                    else R.string.henshin_width_apply
                ),
                Modifier.clip(CircleShape)
                    .background(if (isNew) colors.primary else colors.onSurface.copy(alpha = .1f))
                    .clickable(enabled = isNew, role = Role.Button) {
                        focus.clearFocus()
                        onApply()
                    }
                    .padding(horizontal = 22.dp, vertical = 12.dp),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = if (isNew) colors.onPrimary else colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
