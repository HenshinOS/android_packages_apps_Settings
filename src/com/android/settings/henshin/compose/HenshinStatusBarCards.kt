/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.henshin.compose

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.settings.R
import com.android.settings.henshin.HenshinStatusBarEditor
import com.android.settings.henshin.StatusBarGuide
import com.android.settings.henshin.StatusBarSample
import kotlin.math.roundToInt

private val StageShape = RoundedCornerShape(20.dp)
private val TileShape = RoundedCornerShape(16.dp)

/** The top of the screen in its real size, with every choice of the page in effect. */
@Composable
fun StatusBarPreviewCard(editor: HenshinStatusBarEditor) {
    val sample = editor.sample
    val guide = editor.guide
    val dark = isSystemInDarkTheme()
    val ink = if (dark) Color.White else Color.Black
    val accent = MaterialTheme.colorScheme.primary
    val wallpaper =
        Brush.linearGradient(
            if (dark) listOf(Color(0xFF253E89), Color(0xFF63479D), Color(0xFFB2606D))
            else listOf(Color(0xFF6BA9FF), Color(0xFFB4AEFF), Color(0xFFFFB18A))
        )
    Box(
        Modifier.fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 12.dp)
            .height(116.dp)
            .clip(StageShape)
            .background(wallpaper)
    ) {
        Canvas(Modifier.fillMaxSize()) {
            inDp { width, _ -> drawStatusBar(sample, guide, width, ink, accent, dark) }
        }
        Text(
            text = guide?.let { guideText(it, sample) }
                ?: stringResource(R.string.henshin_status_bar_preview),
            modifier =
                Modifier.align(Alignment.BottomCenter)
                    .padding(bottom = 8.dp)
                    .clip(CircleShape)
                    .background(if (dark) Color(0x59000000) else Color(0x99FFFFFF))
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            color = ink,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun guideText(guide: StatusBarGuide, sample: StatusBarSample): String {
    val value =
        when (guide) {
            StatusBarGuide.CLUSTER -> dp(sample.clusterSizeDp)
            StatusBarGuide.ROW_2 -> dp(sample.row2HeightDp)
            StatusBarGuide.HEIGHT -> signedDp(sample.heightOffsetDp)
            StatusBarGuide.SIDE -> dp(sample.effectiveSideDp)
            StatusBarGuide.TOP -> signedDp(sample.topOffsetDp)
            StatusBarGuide.ICONS -> signedDp(sample.iconSpacingDp)
            StatusBarGuide.NOTIFICATIONS -> signedDp(sample.notifSpacingDp)
        }
    return "${stringResource(guide.title)}  $value"
}

@Composable
private fun dp(value: Int) = stringResource(R.string.henshin_status_bar_value_dp, value)

@Composable
private fun signedDp(value: Int) =
    if (value > 0) stringResource(R.string.henshin_status_bar_value_dp_plus, value) else dp(value)

/** The space the rounded corners of the screen take from both ends. */
private const val SCREEN_CORNER = 12f

/** The size of the notification icons and the space between them. */
private fun notificationSize(isCompact: Boolean) = if (isCompact) 12f else 15f

private fun notificationGap(isCompact: Boolean) = if (isCompact) 3.2f else 7f

private const val CLOCK_SIZE = 15f

private fun DrawScope.drawStatusBar(
    sample: StatusBarSample,
    guide: StatusBarGuide?,
    width: Float,
    ink: Color,
    accent: Color,
    dark: Boolean,
) {
    val row1 = sample.row1HeightDp
    val top = sample.topOffsetDp.coerceAtLeast(0)
    val bottom = (-sample.topOffsetDp).coerceAtLeast(0)
    val cy = top + (row1 - top - bottom) / 2f
    val side = SCREEN_CORNER + sample.effectiveSideDp
    val paper = if (dark) Color.Black else Color.White

    fun has(which: StatusBarGuide) = guide == which
    fun line(y: Float) = drawLine(accent, Offset(0f, y), Offset(width, y), 1.5f)

    // The guides are below the icons, so that the icons stay readable.
    if (has(StatusBarGuide.HEIGHT)) {
        drawBand(Rect(0f, 0f, width, row1), accent)
        line(row1)
    }
    if (has(StatusBarGuide.ROW_2) && sample.dualBar) {
        drawBand(Rect(0f, row1, width, row1 + sample.row2HeightDp), accent)
        line(row1)
        line(row1 + sample.row2HeightDp)
    }
    if (has(StatusBarGuide.SIDE)) {
        val end = width - SCREEN_CORNER
        drawBand(Rect(SCREEN_CORNER, 0f, side, row1), accent)
        drawBand(Rect(width - side, 0f, end, row1), accent)
        for (x in floatArrayOf(side, width - side)) {
            drawLine(accent, Offset(x, 0f), Offset(x, row1), 1.5f)
        }
    }
    if (has(StatusBarGuide.TOP)) {
        drawLine(ink.copy(alpha = .3f), Offset(0f, row1 / 2), Offset(width, row1 / 2), 1f)
        line(cy)
    }

    /** The space between two icons. Icons that overlap have no space to show. */
    fun gap(which: StatusBarGuide, from: Float, to: Float, y: Float) {
        if (has(which)) {
            drawBand(Rect(minOf(from, to), y - 9f, maxOf(from, to), y + 9f), accent)
            drawLine(accent, Offset(from, y - 9f), Offset(from, y + 9f), 1f)
            drawLine(accent, Offset(to, y - 9f), Offset(to, y + 9f), 1f)
        }
    }

    if (sample.cutoutInCenter) {
        drawCircle(Color.Black, 6f, Offset(width / 2, sample.cutoutHeightDp / 2))
    }

    // The clock.
    val time = if (sample.clockSeconds) "9:41:30" else "9:41"
    val weight = if (sample.style == 1) 600 else if (sample.style == 0) 500 else 400
    val clockWidth = labelWidth(time, CLOCK_SIZE, weight)
    var left = side
    var right = width - side
    when (sample.clockPosition) {
        StatusBarSample.CLOCK_LEFT -> {
            drawLabel(time, left, cy, CLOCK_SIZE, ink, weight)
            left += clockWidth + 7f
        }
        StatusBarSample.CLOCK_RIGHT -> {
            right -= clockWidth
            drawLabel(time, right, cy, CLOCK_SIZE, ink, weight)
            right -= 6f
        }
        else -> drawLabel(time, (width - clockWidth) / 2, cy, CLOCK_SIZE, ink, weight)
    }

    // The notifications, in the row they are in.
    val notifY = if (sample.dualBar) row1 + sample.row2HeightDp / 2f else cy
    var x = if (sample.dualBar) side else left
    val notifSize = notificationSize(sample.compactNotifs)
    val notifGap = notificationGap(sample.compactNotifs) + sample.notifSpacingDp
    for (i in 0 until if (sample.compactNotifs) 5 else 3) {
        if (i > 0) {
            gap(StatusBarGuide.NOTIFICATIONS, x, x + notifGap, notifY)
            x += notifGap
        }
        drawNotification(i, x, notifY, notifSize, ink, paper, sample.coloredNotifs)
        x += notifSize
    }

    // The end side, from the edge to the middle.
    val iconGap =
        ((if (sample.style == 1) 3f else if (sample.style == 0) 5f else 6f) + sample.iconSpacingDp)
            .coerceAtLeast(0f)
    fun space() {
        gap(StatusBarGuide.ICONS, right - iconGap, right, cy)
        right -= iconGap
    }
    if (sample.hasCluster) {
        val size = minOf(sample.clusterSizeDp.toFloat(), row1 - 2f)
        val clusterWidth = clusterWidth(sample.cluster, size)
        if (has(StatusBarGuide.CLUSTER)) {
            val area = Rect(right - clusterWidth, cy - size / 2, right, cy + size / 2).inflate(1.5f)
            drawBand(area, accent)
            drawRoundRect(accent, area.topLeft, area.size, CornerRadius(3f), style = Stroke(1.2f))
        }
        drawCluster(sample.cluster, right - clusterWidth, cy, size, ink, dark)
        right -= clusterWidth
        if (sample.batteryPercent != 0 && sample.cluster != CLUSTER_PILL) {
            right -= 4f + labelWidth("78", 13f, 600)
            drawLabel("78", right, cy, 13f, ink, 600)
        }
    } else {
        right -= 25f
        val inside = sample.style == 1 || sample.batteryPercent == 1
        drawBattery(sample.style, right, cy, ink, paper, dark, inside)
        if (sample.style != 1 && sample.batteryPercent == 2) {
            right -= 4f + labelWidth("78", 13f, 600)
            drawLabel("78", right, cy, 13f, ink, 600)
        }
        space()
        right -= 14f
        drawSignal(right, cy, ink)
        space()
        right -= 14f
        drawWifi(right + 7f, cy + 4.6f, 1.6f, ink, thick = false)
    }
    space()
    right -= 12f
    drawAlarm(right + 6f, cy, ink)
    space()
    right -= 12f
    drawSilent(right + 6f, cy, ink)
}

/** Off and the three shapes of the cluster, each with its picture, and how large the shape is. */
@Composable
fun StatusBarClusterCard(
    editor: HenshinStatusBarEditor,
    onShape: (Int) -> Unit,
    onSize: (Int) -> Unit,
) {
    val sample = editor.sample
    val dark = isSystemInDarkTheme()
    val enabled = sample.style != StatusBarSample.STYLE_OEM
    CardColumn(
        slider = {
            if (sample.hasCluster) {
                val isDefault = sample.clusterSizeDp == StatusBarSample.DEFAULT_CLUSTER_SIZE_DP
                GlassSliderRow(
                    title = stringResource(R.string.henshin_status_bar_cluster_size_title),
                    value =
                        if (isDefault)
                            stringResource(
                                R.string.henshin_status_bar_value_dp_default,
                                sample.clusterSizeDp,
                            )
                        else dp(sample.clusterSizeDp),
                    from = StatusBarSample.MIN_CLUSTER_SIZE_DP.toFloat(),
                    to = StatusBarSample.MAX_CLUSTER_SIZE_DP.toFloat(),
                    current = sample.clusterSizeDp.toFloat(),
                    steps =
                        StatusBarSample.MAX_CLUSTER_SIZE_DP - StatusBarSample.MIN_CLUSTER_SIZE_DP - 1,
                    onChange = { onSize(it.roundToInt()) },
                )
            }
        }
    ) {
        PictureChoice(
            labels =
                listOf(
                    stringResource(R.string.henshin_status_bar_unified_off),
                    stringResource(R.string.henshin_status_bar_unified_ring),
                    stringResource(R.string.henshin_status_bar_unified_halo),
                    stringResource(R.string.henshin_status_bar_unified_pill),
                ),
            selected = sample.cluster,
            enabled = enabled,
            onSelect = onShape,
        ) { mode, width, height, ink, paper ->
            val cy = height / 2
            if (mode == CLUSTER_OFF) {
                val left = (width - 51f) / 2
                drawSignal(left, cy, ink)
                drawWifi(left + 20f, cy + 3.6f, 1.25f, ink, thick = false)
                drawBattery(sample.style, left + 29f, cy, ink, paper, dark, percentInside = false)
            } else {
                val size = if (mode == CLUSTER_PILL) minOf(26f, (width - 8f) * 22f / 56f) else 36f
                drawCluster(mode, (width - clusterWidth(mode, size)) / 2, cy, size, ink, dark)
            }
        }
        if (!enabled) Caption(stringResource(R.string.henshin_status_bar_cluster_oem_note))
    }
}

/** One row or two, each as the top of a small screen. */
@Composable
fun StatusBarRowsCard(
    editor: HenshinStatusBarEditor,
    onDual: (Boolean) -> Unit,
    onRow2Height: (Int) -> Unit,
    onRow2HeightDone: () -> Unit,
) {
    val sample = editor.sample
    CardColumn(
        slider = {
            if (sample.dualBar) {
                GlassSliderRow(
                    title = stringResource(R.string.henshin_status_bar_row2_height_title),
                    value = dp(sample.row2HeightDp),
                    from = 16f,
                    to = 30f,
                    current = sample.row2HeightDp.toFloat(),
                    steps = 13,
                    onChange = { onRow2Height(it.roundToInt()) },
                    onChangeFinished = onRow2HeightDone,
                )
            }
        }
    ) {
        PictureChoice(
            labels =
                listOf(
                    stringResource(R.string.henshin_status_bar_row_single),
                    stringResource(R.string.henshin_status_bar_row_double),
                ),
            selected = if (sample.dualBar) 1 else 0,
            onSelect = { onDual(it == 1) },
        ) { rows, width, _, ink, paper ->
            val left = 14f
            val y = 17f
            drawLabel("9:41", left, y, 12f, ink, 600)
            drawCircle(ink, 3.2f, Offset(width / 2, y))
            drawBattery(sample.style, width - left - 25f, y, ink, paper, ink == Color.White, false)
            drawSignal(width - left - 44f, y, ink)
            val notifY = if (rows == 1) 40f else y
            val start = if (rows == 1) left else left + 31f
            for (i in 0 until if (rows == 1) 4 else 2) {
                drawNotification(i, start + i * 15f, notifY, 12f, ink, paper, sample.coloredNotifs)
            }
        }
        Caption(stringResource(R.string.henshin_status_bar_dual_bar_summary))
    }
}

/** How close the icons of notifications are, and if they have the colors of their apps. */
@Composable
fun StatusBarNotificationsCard(
    editor: HenshinStatusBarEditor,
    onCompact: (Boolean) -> Unit,
    onColored: (Boolean) -> Unit,
) {
    val sample = editor.sample
    CardColumn {
        PictureChoice(
            labels =
                listOf(
                    stringResource(R.string.henshin_status_bar_notif_compact),
                    stringResource(R.string.henshin_status_bar_notif_normal),
                ),
            selected = if (sample.compactNotifs) 0 else 1,
            onSelect = { onCompact(it == 0) },
        ) { normal, width, height, ink, paper ->
            // The same part of the bar in both, so that the number of icons can be compared.
            val size = notificationSize(normal == 0)
            val step = size + notificationGap(normal == 0)
            val y = height / 2
            val clock = labelWidth("9:41", CLOCK_SIZE, 600)
            var x = 14f
            drawLabel("9:41", x, y, CLOCK_SIZE, ink, 600)
            x += clock + 6f
            var i = 0
            while (x + size <= width - 12f) {
                drawNotification(i++, x, y, size, ink, paper, sample.coloredNotifs)
                x += step
            }
        }
        Caption(stringResource(R.string.henshin_status_bar_notif_compact_summary))
        PictureChoice(
            labels =
                listOf(
                    stringResource(R.string.henshin_status_bar_notif_mono),
                    stringResource(R.string.henshin_status_bar_notif_colored),
                ),
            selected = if (sample.coloredNotifs) 1 else 0,
            onSelect = { onColored(it == 1) },
        ) { colored, width, height, ink, paper ->
            val left = (width - 3 * 24f - 2 * 8f) / 2
            for (i in 0 until 3) {
                drawNotification(i, left + i * 32f, height / 2, 24f, ink, paper, colored == 1)
            }
        }
        Caption(stringResource(R.string.henshin_status_bar_colored_notifs_summary))
    }
}

/** The measures of the bar. The preview marks the one that is being changed. */
@Composable
fun StatusBarLayoutCard(
    editor: HenshinStatusBarEditor,
    onChange: (StatusBarGuide, Int) -> Unit,
    onHeightDone: () -> Unit,
) {
    val sample = editor.sample
    Column(Modifier.fillMaxWidth()) {
        MeasureRow(StatusBarGuide.HEIGHT, sample.heightOffsetDp, -8..16, onChange, onHeightDone)
        MeasureRow(StatusBarGuide.TOP, sample.topOffsetDp, -4..8, onChange)
        MeasureRow(
            StatusBarGuide.SIDE,
            sample.effectiveSideDp,
            0..20,
            onChange,
            value =
                if (sample.sidePaddingDp < 0) {
                    stringResource(
                        R.string.henshin_status_bar_value_dp_default,
                        sample.effectiveSideDp,
                    )
                } else {
                    dp(sample.sidePaddingDp)
                },
        )
        MeasureRow(StatusBarGuide.ICONS, sample.iconSpacingDp, -2..8, onChange)
        MeasureRow(StatusBarGuide.NOTIFICATIONS, sample.notifSpacingDp, -2..8, onChange)
    }
}

@Composable
private fun MeasureRow(
    guide: StatusBarGuide,
    current: Int,
    range: IntRange,
    onChange: (StatusBarGuide, Int) -> Unit,
    onDone: () -> Unit = {},
    value: String = signedDp(current),
) {
    GlassSliderRow(
        title = stringResource(guide.title),
        value = value,
        from = range.first.toFloat(),
        to = range.last.toFloat(),
        current = current.toFloat(),
        steps = range.last - range.first - 1,
        onChange = { onChange(guide, it.roundToInt()) },
        onChangeFinished = onDone,
    )
}

@Composable
private fun CardColumn(slider: @Composable () -> Unit = {}, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            content()
        }
        // It has the margins of the other sliders.
        slider()
    }
}

@Composable
private fun Caption(text: String) {
    Text(
        text = text,
        modifier = Modifier.padding(horizontal = 4.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    )
}

/** Choices side by side, each a picture with its name below. [picture] draws in dp. */
@Composable
private fun PictureChoice(
    labels: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    enabled: Boolean = true,
    picture: DrawScope.(index: Int, width: Float, height: Float, ink: Color, paper: Color) -> Unit,
) {
    val ink = MaterialTheme.colorScheme.onSurface
    val paper = MaterialTheme.colorScheme.surfaceVariant
    val accent = MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier.fillMaxWidth().selectableGroup().alpha(if (enabled) 1f else .4f),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        labels.forEachIndexed { index, label ->
            val isSelected = index == selected
            Column(
                Modifier.weight(1f)
                    .clip(TileShape)
                    .selectable(
                        selected = isSelected,
                        enabled = enabled,
                        role = Role.RadioButton,
                        onClick = { onSelect(index) },
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Canvas(
                    Modifier.fillMaxWidth()
                        .height(58.dp)
                        .clip(TileShape)
                        .background(paper)
                        .then(
                            if (isSelected) Modifier.border(2.dp, accent, TileShape) else Modifier
                        )
                ) {
                    inDp { width, height -> picture(index, width, height, ink, paper) }
                }
                Text(
                    text = label,
                    modifier = Modifier.padding(horizontal = 2.dp, vertical = 6.dp),
                    color = if (isSelected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    lineHeight = 15.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
