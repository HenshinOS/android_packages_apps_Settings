/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.henshin

import android.app.settings.SettingsEnums
import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.hardware.display.ColorDisplayManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.preference.Preference
import com.android.settings.R
import com.android.settings.dashboard.DashboardFragment
import com.android.settings.display.ColorModeUtils
import com.android.settings.henshin.compose.HenshinResetButton
import com.android.settings.henshin.compose.ScreenColorModes
import com.android.settings.henshin.compose.ScreenColorPictures
import com.android.settings.henshin.compose.ScreenColorPrimaries
import com.android.settings.henshin.compose.ScreenColorSaturation
import com.android.settings.henshin.compose.ScreenColorTemperature
import com.android.settings.search.BaseSearchIndexProvider
import com.android.settings.spa.preference.ComposePreference
import com.android.settingslib.search.SearchIndexable

/** One number of the color tuning. ColorDisplayService reads the same keys and limits. */
enum class HenshinTuning(val key: String, val range: IntRange, val neutral: Int) {
    TEMPERATURE("henshin_color_temperature", -100..100, 0),
    SATURATION("henshin_color_saturation", 0..150, 100),
    RED("henshin_color_red", 50..100, 100),
    GREEN("henshin_color_green", 50..100, 100),
    BLUE("henshin_color_blue", 50..100, 100),
}

/** What the page of the screen color shows. */
class HenshinScreenColorState {
    /** The color modes of this device with their names. */
    var modes by mutableStateOf(emptyList<Pair<Int, String>>())
    var mode by mutableIntStateOf(0)
    var tuning by mutableStateOf(HenshinTuning.entries.associateWith { it.neutral })
    var showsPrimaries by mutableStateOf(false)

    val isNeutral
        get() = tuning.all { (which, value) -> value == which.neutral }

    operator fun get(which: HenshinTuning): Int = tuning[which] ?: which.neutral
}

/** The color mode of the screen and the colors that are tuned on top of it. */
@SearchIndexable
class HenshinScreenColorFragment : DashboardFragment() {
    private val state = HenshinScreenColorState()
    private val observer =
        object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) = readMode()
        }

    override fun getLogTag() = "HenshinScreenColor"

    override fun getMetricsCategory() = SettingsEnums.COLOR_MODE_SETTINGS

    override fun getPreferenceScreenResId() = R.xml.henshin_screen_color

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        super.onCreatePreferences(savedInstanceState, rootKey)
        card("henshin_color_pictures") { ScreenColorPictures() }
        card("henshin_color_modes") {
            ScreenColorModes(state) {
                state.mode = it
                requireContext().getSystemService(ColorDisplayManager::class.java)?.colorMode = it
            }
        }
        card("henshin_color_temperature") { ScreenColorTemperature(state, ::tune) }
        card("henshin_color_saturation") { ScreenColorSaturation(state, ::tune) }
        card("henshin_color_primaries") { ScreenColorPrimaries(state, ::tune) }
        card("henshin_color_reset") {
            HenshinResetButton(R.string.henshin_color_reset, enabled = !state.isNeutral) {
                HenshinTuning.entries.forEach { tune(it, it.neutral) }
            }
        }
        val canTune = canTune(requireContext())
        for (key in
            listOf("henshin_color_tuning", "henshin_color_primaries_card", "henshin_color_reset")) {
            findPreference<Preference>(key)?.isVisible = canTune
        }
    }

    private fun card(key: String, content: @Composable () -> Unit) {
        requireNotNull(findPreference<ComposePreference>(key)).setContent(content)
    }

    override fun onStart() {
        super.onStart()
        val resolver = requireContext().contentResolver
        for (uri in
            listOf(
                Settings.System.getUriFor(Settings.System.DISPLAY_COLOR_MODE),
                Settings.Secure.getUriFor(Settings.Secure.ACCESSIBILITY_DISPLAY_INVERSION_ENABLED),
                Settings.Secure.getUriFor(Settings.Secure.ACCESSIBILITY_DISPLAY_DALTONIZER_ENABLED),
            )) {
            resolver.registerContentObserver(uri, false, observer)
        }
        readMode()
        state.tuning =
            HenshinTuning.entries.associateWith {
                Settings.Secure.getInt(resolver, it.key, it.neutral).coerceIn(it.range)
            }
    }

    override fun onResume() {
        super.onResume()
        val context = requireContext()
        findPreference<HenshinValuePreference>("henshin_color_night")?.apply {
            isVisible = ColorDisplayManager.isNightDisplayAvailable(context)
            val isOn =
                context.getSystemService(ColorDisplayManager::class.java)?.isNightDisplayActivated
            value = getString(if (isOn == true) R.string.switch_on_text else R.string.switch_off_text)
        }
        findPreference<Preference>("henshin_color_live")?.apply {
            val page = Intent(ACTION_LIVE_DISPLAY)
            intent = page
            isVisible = page.resolveActivity(context.packageManager) != null
        }
    }

    override fun onStop() {
        requireContext().contentResolver.unregisterContentObserver(observer)
        super.onStop()
    }

    private fun readMode() {
        val context = context ?: return
        state.modes = modes(context)
        state.mode = ColorModeUtils.getColorMode(context)
        findPreference<Preference>("henshin_color_modes_group")?.isVisible =
            state.modes.isNotEmpty()
    }

    private fun tune(which: HenshinTuning, value: Int) {
        if (state[which] == value) return
        state.tuning += which to value
        Settings.Secure.putInt(requireContext().contentResolver, which.key, value)
    }

    companion object {
        const val ACTION_LIVE_DISPLAY = "org.lineageos.lineageparts.LIVEDISPLAY_SETTINGS"

        /** Whether the display can transform its colors without the GPU. */
        @JvmStatic
        fun canTune(context: Context) = ColorDisplayManager.isColorTransformAccelerated(context)

        /** The modes can not be changed while an accessibility service changes the colors. */
        private fun modes(context: Context): List<Pair<Int, String>> {
            val manager = context.getSystemService(ColorDisplayManager::class.java)
            if (
                manager?.isDeviceColorManaged != true ||
                    ColorDisplayManager.areAccessibilityTransformsEnabled(context)
            ) {
                return emptyList()
            }
            val names = ColorModeUtils.getColorModeMapping(context.resources)
            return ColorModeUtils.getAvailableColorModes(context).toList().mapNotNull { mode ->
                names[mode]?.let { mode to it }
            }
        }

        @JvmField
        val SEARCH_INDEX_DATA_PROVIDER: BaseSearchIndexProvider =
            object : BaseSearchIndexProvider(R.xml.henshin_screen_color) {
                override fun isPageSearchEnabled(context: Context) =
                    HenshinPages.isEnabled(context) && canTune(context)
            }
    }
}
