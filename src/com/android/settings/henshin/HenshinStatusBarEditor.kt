/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.henshin

import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.android.settings.R

/** What the pictures of the status bar page show. The measures are in dp. */
data class StatusBarSample(
    val style: Int = 0,
    val cluster: Int = 0,
    val clusterSizeDp: Int = DEFAULT_CLUSTER_SIZE_DP,
    val dualBar: Boolean = false,
    val row2HeightDp: Int = 22,
    val heightOffsetDp: Int = 0,
    /** -1 is the padding of the style. */
    val sidePaddingDp: Int = -1,
    val topOffsetDp: Int = 0,
    val iconSpacingDp: Int = 0,
    val notifSpacingDp: Int = 0,
    val coloredNotifs: Boolean = false,
    val compactNotifs: Boolean = true,
    val clockPosition: Int = CLOCK_LEFT,
    val clockSeconds: Boolean = false,
    /** 0 is hidden, 1 is inside the icon and 2 is next to it. */
    val batteryPercent: Int = 0,
    /** The height of the bar of this device before it is changed here. */
    val baseHeightDp: Float = 28f,
    val cutoutHeightDp: Float = 0f,
    val cutoutInCenter: Boolean = false,
) {
    val hasCluster: Boolean
        get() = cluster != 0 && style != STYLE_OEM

    val effectiveSideDp: Int
        get() = if (sidePaddingDp >= 0) sidePaddingDp else if (style == 1) 6 else 4

    /** The same limits as StatusBarTuning of SystemUI: the bar is never lower than the cutout. */
    val row1HeightDp: Float
        get() = maxOf(baseHeightDp + heightOffsetDp, cutoutHeightDp, 24f)

    companion object {
        const val STYLE_OEM = 2
        const val CLOCK_RIGHT = 0
        const val CLOCK_LEFT = 2

        // The same values as StatusBarTuning of SystemUI.
        const val DEFAULT_CLUSTER_SIZE_DP = 28
        const val MIN_CLUSTER_SIZE_DP = 20
        const val MAX_CLUSTER_SIZE_DP = 32
    }
}

/** The measure that the preview marks. */
enum class StatusBarGuide(@StringRes val title: Int) {
    CLUSTER(R.string.henshin_status_bar_cluster_size_title),
    ROW_2(R.string.henshin_status_bar_row2_height_title),
    HEIGHT(R.string.henshin_status_bar_height_offset_title),
    TOP(R.string.henshin_status_bar_top_offset_title),
    SIDE(R.string.henshin_status_bar_side_padding_title),
    ICONS(R.string.henshin_status_bar_system_spacing_title),
    NOTIFICATIONS(R.string.henshin_status_bar_notif_spacing_title),
}

/** What the status bar page edits, shared by its cards and the preview. */
class HenshinStatusBarEditor {
    var sample by mutableStateOf(StatusBarSample())

    /** The measure that was changed last, or null when none was. */
    var guide by mutableStateOf<StatusBarGuide?>(null)
}
