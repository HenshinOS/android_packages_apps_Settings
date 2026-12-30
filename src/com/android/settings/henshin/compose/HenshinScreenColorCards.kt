/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.henshin.compose

import android.graphics.BitmapFactory
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.settings.R
import com.android.settings.henshin.HenshinScreenColorState
import com.android.settings.henshin.HenshinTuning
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val Pictures =
    listOf(
        R.drawable.color_mode_preview1,
        R.drawable.color_mode_preview2,
        R.drawable.color_mode_preview3,
    )

/** Photos with many colors to compare on. */
@Composable
fun ScreenColorPictures() {
    val description = stringResource(R.string.colors_viewpager_content_description)
    val pager = rememberPagerState { Pictures.size }
    Box(
        Modifier.padding(horizontal = 16.dp)
            .fillMaxWidth()
            .height(230.dp)
            .clip(rememberHenshinCard(Unit).shape)
            .background(MaterialTheme.colorScheme.surface)
            .semantics { contentDescription = description }
    ) {
        HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
            picture(Pictures[page])?.let {
                Image(
                    it,
                    contentDescription = null,
                    Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }
        }
        Row(
            Modifier.align(Alignment.BottomCenter)
                .padding(bottom = 10.dp)
                .background(Color.Black.copy(alpha = .35f), CircleShape)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            repeat(Pictures.size) {
                val alpha = if (it == pager.currentPage) 1f else .45f
                Box(Modifier.size(6.dp).background(Color.White.copy(alpha = alpha), CircleShape))
            }
        }
    }
}

/** The photos have twice the width of a card, so half of it is enough. */
@Composable
private fun picture(id: Int): ImageBitmap? {
    val resources = LocalContext.current.resources
    val image by
        produceState<ImageBitmap?>(null, id) {
            value =
                withContext(Dispatchers.IO) {
                    val options = BitmapFactory.Options().apply { inSampleSize = 2 }
                    BitmapFactory.decodeResource(resources, id, options)?.asImageBitmap()
                }
        }
    return image
}

/** The color modes of the device, three in a row. */
@Composable
fun ScreenColorModes(state: HenshinScreenColorState, onPick: (Int) -> Unit) {
    val modes = state.modes
    val columns = if (modes.size == 4) 2 else modes.size.coerceIn(1, 3)
    val (thumb, onThumb) = activeColors()
    val shape = RoundedCornerShape(20.dp)
    Column(Modifier.fillMaxWidth().padding(7.dp).selectableGroup()) {
        modes.chunked(columns).forEach { row ->
            Row {
                row.forEach { (mode, name) ->
                    val isSelected = mode == state.mode
                    Box(
                        Modifier.weight(1f)
                            .heightIn(min = 52.dp)
                            .clip(shape)
                            .background(if (isSelected) thumb else Color.Transparent)
                            .selectable(isSelected, role = Role.RadioButton) { onPick(mode) }
                            .padding(horizontal = 6.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            name,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = if (isSelected) onThumb else MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                            autoSize = TextAutoSize.StepBased(11.sp, 16.sp, .5.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
fun ScreenColorTemperature(state: HenshinScreenColorState, onTune: (HenshinTuning, Int) -> Unit) {
    val value = state[HenshinTuning.TEMPERATURE]
    TuningRow(
        HenshinTuning.TEMPERATURE,
        state,
        onTune,
        title = R.string.henshin_color_temperature,
        valueText =
            when {
                value == 0 -> stringResource(R.string.henshin_color_neutral)
                value < 0 -> stringResource(R.string.henshin_color_warm_value, abs(value))
                else -> stringResource(R.string.henshin_color_cool_value, value)
            },
        colors = listOf(Color(0xFFFFA94D), Color(0xFFF4F1EA), Color(0xFF8CC4FF)),
        ends =
            stringResource(R.string.henshin_color_warm) to stringResource(R.string.henshin_color_cool),
    )
}

@Composable
fun ScreenColorSaturation(state: HenshinScreenColorState, onTune: (HenshinTuning, Int) -> Unit) {
    TuningRow(
        HenshinTuning.SATURATION,
        state,
        onTune,
        title = R.string.henshin_color_saturation,
        valueText = percent(state[HenshinTuning.SATURATION]),
        colors = listOf(Color(0xFF8E8E93), Color(0xFFE0A03A), Color(0xFFFF453A), Color(0xFFBF5AF2)),
        ends =
            stringResource(R.string.henshin_color_gray) to stringResource(R.string.henshin_color_rich),
    )
}

/** Red, green and blue. They are for calibration, so they are folded at first. */
@Composable
fun ScreenColorPrimaries(state: HenshinScreenColorState, onTune: (HenshinTuning, Int) -> Unit) {
    val isOpen = state.showsPrimaries
    val turn by animateFloatAsState(if (isOpen) 90f else 0f, label = "primariesChevron")
    val status =
        stringResource(if (isOpen) R.string.henshin_color_expanded else R.string.henshin_color_folded)
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth()
                .clickable(role = Role.Button) { state.showsPrimaries = !isOpen }
                .semantics { stateDescription = status }
                .heightIn(min = 56.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                stringResource(R.string.henshin_color_primaries),
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            HenshinChevron(Modifier.rotate(turn))
        }
        AnimatedVisibility(isOpen) {
            Column {
                Primary(HenshinTuning.RED, R.string.henshin_color_red, 0xFFFF453A, state, onTune)
                Primary(HenshinTuning.GREEN, R.string.henshin_color_green, 0xFF30D158, state, onTune)
                Primary(HenshinTuning.BLUE, R.string.henshin_color_blue, 0xFF0A84FF, state, onTune)
            }
        }
    }
}

@Composable
private fun Primary(
    which: HenshinTuning,
    @StringRes title: Int,
    color: Long,
    state: HenshinScreenColorState,
    onTune: (HenshinTuning, Int) -> Unit,
) {
    val full = Color(color)
    TuningRow(which, state, onTune, title, percent(state[which]), listOf(full.copy(alpha = .2f), full))
}

@Composable
private fun TuningRow(
    which: HenshinTuning,
    state: HenshinScreenColorState,
    onTune: (HenshinTuning, Int) -> Unit,
    @StringRes title: Int,
    valueText: String,
    colors: List<Color>,
    ends: Pair<String, String>? = null,
) {
    HenshinSliderRow(
        title = stringResource(title),
        valueText = valueText,
        value = state[which].toFloat(),
        range = which.range.first.toFloat()..which.range.last.toFloat(),
        onChange = { onTune(which, it.roundToInt()) },
        // The primaries are neutral at the end, where the slider stops anyway.
        detent = which.neutral.toFloat().takeIf { which.neutral < which.range.last },
        colors = colors,
        ends = ends,
    )
}

@Composable
private fun percent(value: Int) = stringResource(R.string.henshin_color_percent, value)

/** The last thing on a page: a button that brings back what the device came with. */
@Composable
fun HenshinResetButton(@StringRes label: Int, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            stringResource(label),
            Modifier.alpha(if (enabled) 1f else .4f)
                .clip(CircleShape)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .padding(horizontal = 24.dp, vertical = 13.dp),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.Center,
        )
    }
}
