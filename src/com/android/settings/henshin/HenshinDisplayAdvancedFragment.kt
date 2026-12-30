/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.henshin

import android.app.settings.SettingsEnums
import android.content.Context
import com.android.settings.R
import com.android.settings.dashboard.DashboardFragment
import com.android.settings.display.CameraGesturePreferenceController
import com.android.settings.display.LiftToWakePreferenceController
import com.android.settings.display.ShowOperatorNamePreferenceController
import com.android.settings.display.TapToWakePreferenceController
import com.android.settings.display.ThemePreferenceController
import com.android.settings.display.VrDisplayPreferenceController
import com.android.settings.search.BaseSearchIndexProvider
import com.android.settingslib.core.AbstractPreferenceController
import com.android.settingslib.drawer.CategoryKey
import com.android.settingslib.drawer.Tile
import com.android.settingslib.search.SearchIndexable

/** The settings of the screen that are changed once and then left alone. */
@SearchIndexable
class HenshinDisplayAdvancedFragment : DashboardFragment() {
    override fun getLogTag() = "HenshinDisplayAdvanced"

    override fun getMetricsCategory() = SettingsEnums.DISPLAY

    override fun getPreferenceScreenResId() = R.xml.henshin_display_advanced

    /** The rows which other apps add to the Display page. */
    override fun getCategoryKey() = CategoryKey.CATEGORY_DISPLAY

    /** LiveDisplay is with the screen color. */
    override fun displayTile(tile: Tile) =
        !tile.componentName.endsWith(LIVE_DISPLAY)

    override fun createPreferenceControllers(context: Context) = controllers(context)

    companion object {
        private const val LIVE_DISPLAY = ".livedisplay.LiveDisplaySettings"

        private fun controllers(context: Context): List<AbstractPreferenceController> =
            listOf(
                CameraGesturePreferenceController(context),
                LiftToWakePreferenceController(context),
                TapToWakePreferenceController(context),
                VrDisplayPreferenceController(context),
                ShowOperatorNamePreferenceController(context),
                ThemePreferenceController(context),
            )

        /** The rows of the Android page that this page has instead. */
        @JvmField
        val MOVED_KEYS: List<String> =
            listOf(
                "hdr_preference",
                "ambient_display_external_settings",
                "fold_lock_behavior",
                "live_display_color_profile",
                "color_contrast",
                "auto_rotate",
                "device_state_auto_rotate",
                "rotation",
                "screen_resolution",
                "display_white_balance",
                "max_refresh_rate",
                "min_refresh_rate",
                "peak_refresh_rate",
                "show_operator_name",
                "long_screen_settings",
                "screensaver",
                "camera_gesture",
                "lift_to_wake",
                "tap_to_wake",
                "proximity_on_wake",
                "double_tap_sleep_gesture",
                "wake_when_plugged_or_unplugged",
                "high_touch_polling_rate_enable",
                "high_touch_sensitivity_enable",
                "theme",
                "vr_display_pref",
                // The apps that fill the screen are in Apps, and these are in Appearance.
                "dark_ui_mode",
                "text_reading_options",
            )

        @JvmField
        val SEARCH_INDEX_DATA_PROVIDER: BaseSearchIndexProvider =
            object : BaseSearchIndexProvider(R.xml.henshin_display_advanced) {
                override fun isPageSearchEnabled(context: Context) = HenshinPages.isEnabled(context)

                override fun createPreferenceControllers(context: Context) = controllers(context)
            }
    }
}
