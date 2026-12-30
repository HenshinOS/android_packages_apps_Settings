/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.henshin

import android.app.settings.SettingsEnums
import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.DisplayMetrics
import android.view.WindowManager
import androidx.appcompat.app.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.preference.TwoStatePreference
import com.android.settings.R
import com.android.settings.accessibility.TextReadingPreferenceFragment
import com.android.settings.accessibility.textreading.data.BoldTextDataStore
import com.android.settings.accessibility.textreading.data.DisplaySizeDataStore
import com.android.settings.accessibility.textreading.data.FontSizeDataStore
import com.android.settings.accessibility.textreading.data.OutlineTextDataStore
import com.android.settings.dashboard.DashboardFragment
import com.android.settings.henshin.compose.DisplaySizeRow
import com.android.settings.henshin.compose.FontSizeRow
import com.android.settings.henshin.compose.HenshinResetButton
import com.android.settings.henshin.compose.SmallestWidthCard
import com.android.settings.henshin.compose.TextSizeSample
import com.android.settings.search.BaseSearchIndexProvider
import com.android.settings.spa.preference.ComposePreference
import com.android.settingslib.Utils
import com.android.settingslib.display.DisplayDensityUtils
import com.android.settingslib.search.SearchIndexable

/** What the page of the text and display size shows. */
class HenshinTextSizeState {
    var fontScales by mutableStateOf(listOf(1f))
    var font by mutableIntStateOf(0)
    /** The display sizes from the smallest with their names. */
    var sizes by mutableStateOf(emptyList<Pair<Int, String>>())
    var size by mutableIntStateOf(0)

    /** The size the display has now, in dpi. */
    var dpi by mutableIntStateOf(DisplayMetrics.DENSITY_MEDIUM)
    /** The shorter side of the display in pixels. */
    var shortSide by mutableIntStateOf(0)
    /** What is written in the field of the smallest width. */
    var width by mutableStateOf("")

    val fontScale
        get() = fontScales.getOrElse(font) { 1f }

    val sizeDpi
        get() = sizes.getOrNull(size)?.first ?: dpi

    /** The widths a display of this size can have in a way that Android and the user can live with. */
    val widths: IntRange
        get() = MIN_WIDTH_DP..maxOf(MIN_WIDTH_DP, widthOf(MIN_DPI))

    fun widthOf(dpi: Int) = shortSide * DisplayMetrics.DENSITY_MEDIUM / dpi.coerceAtLeast(1)

    /** The dpi of the written width, or null when it is not one of the [widths]. */
    val writtenDpi: Int?
        get() =
            width.toIntOrNull()?.takeIf { it in widths }?.let {
                // Several sizes may round to one width, and the page starts with the one in use.
                if (it == widthOf(dpi)) dpi else shortSide * DisplayMetrics.DENSITY_MEDIUM / it
            }

    private companion object {
        /** Apps may expect at least this much, see the compatibility definition of Android. */
        const val MIN_WIDTH_DP = 320
        const val MIN_DPI = 120
    }
}

/** The size and the look of text, and the size of everything else, on one page. */
@SearchIndexable
class HenshinTextSizeFragment : DashboardFragment() {
    private val state = HenshinTextSizeState()
    private val fonts by lazy { FontSizeDataStore(requireContext(), entryPoint = ENTRY) }
    private val bold by lazy { BoldTextDataStore(requireContext(), ENTRY) }
    private val outline by lazy { OutlineTextDataStore(requireContext(), ENTRY) }
    private var density: DisplayDensityUtils? = null
    private var question: AlertDialog? = null
    private val handler = Handler(Looper.getMainLooper())
    private val tick = Runnable { askToKeep() }

    override fun getLogTag() = "HenshinTextSize"

    override fun getMetricsCategory() = SettingsEnums.ACCESSIBILITY_TEXT_READING_OPTIONS

    override fun getPreferenceScreenResId() = R.xml.henshin_text_size

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        super.onCreatePreferences(savedInstanceState, rootKey)
        card("henshin_text_sample") { TextSizeSample(state) }
        card("henshin_text_font") { FontSizeRow(state, ::saveFont) }
        card("henshin_text_display") { DisplaySizeRow(state, ::saveSize) }
        card("henshin_text_width") { SmallestWidthCard(state, ::tryWidth) }
        card("henshin_text_reset") {
            HenshinResetButton(R.string.henshin_text_reset, enabled = true, ::confirmReset)
        }
        switch("henshin_text_bold").setOnPreferenceChangeListener { _, isOn ->
            bold.setBoolean(BoldTextDataStore.KEY, isOn as Boolean)
            true
        }
        switch("henshin_text_outline").setOnPreferenceChangeListener { _, isOn ->
            outline.setBoolean(KEY_OUTLINE, isOn as Boolean)
            true
        }
    }

    private fun card(key: String, content: @Composable () -> Unit) {
        requireNotNull(findPreference<ComposePreference>(key)).setContent(content)
    }

    private fun switch(key: String) = requireNotNull(findPreference<TwoStatePreference>(key))

    override fun onStart() {
        super.onStart()
        read()
        askToKeep()
    }

    override fun onStop() {
        handler.removeCallbacks(tick)
        question?.dismiss()
        question = null
        super.onStop()
    }

    private fun read() {
        val context = requireContext()
        val font = fonts.fontSizeData.value
        state.fontScales = font.values.toList()
        state.font = font.currentIndex

        val sizes = DisplayDensityUtils(context)
        density = sizes
        val dpis = sizes.values
        val names = sizes.entries
        if (dpis != null && names != null) {
            // A custom size is the last one there, and here it is at its place.
            state.sizes = dpis.zip(names).sortedBy { it.first }
            state.dpi = dpis.getOrElse(sizes.currentIndex) { sizes.defaultDensity }
            state.size = state.sizes.indexOfFirst { it.first == state.dpi }
        }
        val bounds =
            requireNotNull(context.getSystemService(WindowManager::class.java))
                .maximumWindowMetrics
                .bounds
        state.shortSide = minOf(bounds.width(), bounds.height())
        state.width = state.widthOf(state.dpi).toString()

        switch("henshin_text_bold").isChecked = bold.getBoolean(BoldTextDataStore.KEY) == true
        switch("henshin_text_outline").isChecked = outline.getBoolean(KEY_OUTLINE) == true
    }

    private fun saveFont() {
        fonts.setInt(KEY_FONT, state.font)
    }

    private fun saveSize() {
        val density = density ?: return
        val dpi = state.sizeDpi
        if (dpi == state.dpi) return
        if (dpi == density.defaultDensity) {
            density.clearForcedDisplayDensity()
        } else {
            density.setForcedDisplayDensity(density.values?.indexOf(dpi) ?: return)
        }
    }

    private fun tryWidth() {
        val dpi = state.writtenDpi ?: return
        val default = density?.defaultDensity ?: return
        if (dpi == state.dpi) return
        HenshinDisplaySizeTrial.start(dpi, state.dpi, default)
        // The page starts again with the new size and asks then. This is for when it does not.
        handler.postDelayed(tick, 1000)
    }

    /** Asks whether to keep the size on trial, and counts down until it is too late. */
    private fun askToKeep() {
        handler.removeCallbacks(tick)
        if (!HenshinDisplaySizeTrial.isRunning) {
            question?.dismiss()
            question = null
            return
        }
        val seconds = HenshinDisplaySizeTrial.secondsLeft
        val message =
            resources.getQuantityString(R.plurals.henshin_width_keep_message, seconds, seconds)
        val shown = question
        if (shown == null) {
            question =
                AlertDialog.Builder(requireContext())
                    .setTitle(R.string.henshin_width_keep_title)
                    .setMessage(message)
                    .setCancelable(false)
                    .setPositiveButton(R.string.henshin_width_keep) { _, _ ->
                        HenshinDisplaySizeTrial.keep()
                        question = null
                    }
                    .setNegativeButton(R.string.henshin_width_revert) { _, _ ->
                        HenshinDisplaySizeTrial.revert()
                        question = null
                    }
                    .show()
        } else {
            shown.setMessage(message)
        }
        handler.postDelayed(tick, 250)
    }

    private fun confirmReset() {
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.accessibility_text_reading_confirm_dialog_title)
            .setMessage(R.string.accessibility_text_reading_confirm_dialog_message)
            .setPositiveButton(R.string.accessibility_text_reading_confirm_dialog_reset_button) { _, _ ->
                bold.setBoolean(BoldTextDataStore.KEY, false)
                outline.setBoolean(KEY_OUTLINE, false)
                fonts.resetToDefault()
                DisplaySizeDataStore(requireContext(), entryPoint = ENTRY).resetToDefault()
                read()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    companion object {
        private const val ENTRY = TextReadingPreferenceFragment.EntryPoint.DISPLAY_SETTINGS
        private const val KEY_FONT = "font_size"
        private const val KEY_OUTLINE = Settings.Secure.ACCESSIBILITY_HIGH_TEXT_CONTRAST_ENABLED

        /** The sizes in a few words for the row that opens the page. */
        fun summary(context: Context): String {
            val font = Utils.formatPercentage(context.resources.configuration.fontScale.toDouble())
            val sizes = DisplayDensityUtils(context)
            val size = sizes.entries?.getOrNull(sizes.currentIndex) ?: return font
            return context.getString(R.string.henshin_text_size_summary, font, size)
        }

        @JvmField
        val SEARCH_INDEX_DATA_PROVIDER: BaseSearchIndexProvider =
            object : BaseSearchIndexProvider(R.xml.henshin_text_size) {
                override fun isPageSearchEnabled(context: Context) = HenshinPages.isEnabled(context)
            }
    }
}
