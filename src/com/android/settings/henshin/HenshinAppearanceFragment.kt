/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.henshin

import android.app.settings.SettingsEnums
import android.content.Context
import android.os.Bundle
import android.os.PowerManager
import android.util.AttributeSet
import android.widget.RadioButton
import androidx.appcompat.app.AlertDialog
import androidx.preference.DropDownPreference
import androidx.preference.Preference
import androidx.preference.PreferenceViewHolder
import androidx.preference.TwoStatePreference
import com.android.settings.R
import com.android.settings.SettingsActivity
import com.android.settings.accessibility.TextReadingPreferenceFragment
import com.android.settings.accessibility.textreading.data.BoldTextDataStore
import com.android.settings.dashboard.DashboardFragment
import com.android.settings.display.darkmode.DarkModeObserver
import com.android.settings.display.darkmode.DarkModeSchedulePreference
import com.android.settings.display.darkmode.DarkModeScheduleStorage
import com.android.settings.display.darkmode.DarkModeStorage
import com.android.settings.search.BaseSearchIndexProvider
import com.android.settings.system.ShadePanelsPreferenceController
import com.android.settings.system.ShadePanelsPreferenceController.Companion.isDualShadeEnabled
import com.android.settingslib.Utils
import com.android.settingslib.display.DisplayDensityUtils
import com.android.settingslib.search.SearchIndexable

/** Theme and viewing preferences backed by the same stores as the Android detail pages. */
@SearchIndexable
class HenshinAppearanceFragment : DashboardFragment() {
    private val mode by lazy { DarkModeStorage(requireContext()) }
    private val schedule by lazy { DarkModeScheduleStorage(requireContext()) }
    private val bold by lazy {
        BoldTextDataStore(
            requireContext(),
            TextReadingPreferenceFragment.EntryPoint.DISPLAY_SETTINGS,
        )
    }
    private val picker
        get() = requireNotNull(findPreference<HenshinThemePickerPreference>("henshin_theme_picker"))

    private val automatic
        get() = requireNotNull(findPreference<TwoStatePreference>("henshin_automatic"))

    private val boldText
        get() = requireNotNull(findPreference<TwoStatePreference>("henshin_bold"))

    private var choices: AlertDialog? = null
    private val observer by lazy { DarkModeObserver(requireContext()) }

    override fun getLogTag() = "HenshinAppearance"

    override fun getMetricsCategory() = SettingsEnums.DISPLAY

    override fun getPreferenceScreenResId() = R.xml.henshin_appearance

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        super.onCreatePreferences(savedInstanceState, rootKey)
        picker.choose = { dark ->
            mode.setBoolean("dark_ui_mode", dark)
            refreshTheme()
        }
        automatic.setOnPreferenceChangeListener { _, enabled ->
            if (enabled == true) chooseSchedule()
            else setSchedule(getString(R.string.dark_ui_auto_mode_never))
            false // Show only the confirmed schedule.
        }
        val panels = findPreference<Preference>("henshin_panels")
        findPreference<Preference>("henshin_panels_category")?.isVisible = panels?.isVisible == true
        for (key in listOf("henshin_controls_category", "henshin_controls_note")) findPreference<
                Preference
            >(
                key
            )
            ?.isVisible = panels?.isVisible == true
        explainPanels(!requireContext().contentResolver.isDualShadeEnabled())
        findPreference<Preference>("henshin_status_note")?.setTitle(R.string.henshin_status_note)
        panels?.setOnPreferenceChangeListener { _, combined ->
            explainPanels(combined as Boolean)
            true
        }
        boldText.setOnPreferenceChangeListener { _, enabled ->
            bold.setBoolean(BoldTextDataStore.KEY, enabled as Boolean)
            boldText.isChecked = bold.getBoolean(BoldTextDataStore.KEY) == true
            false
        }
        for ((key, target) in listOf("henshin_size" to "font_size", "henshin_zoom" to "display_size")) {
            findPreference<Preference>(key)?.extras?.apply {
                putInt(
                    TextReadingPreferenceFragment.EXTRA_LAUNCHED_FROM,
                    TextReadingPreferenceFragment.EntryPoint.DISPLAY_SETTINGS,
                )
                putString(SettingsActivity.EXTRA_FRAGMENT_ARG_KEY, target)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        observer.subscribe(::refreshTheme)
    }

    override fun onResume() {
        super.onResume()
        HenshinGlassIntensity.publish(requireContext())
        refreshTheme()
        boldText.isChecked = bold.getBoolean(BoldTextDataStore.KEY) == true
        val display = DisplayDensityUtils(requireContext())
        findPreference<Preference>("henshin_zoom")?.summary =
            display.entries?.getOrNull(display.currentIndex)
        findPreference<Preference>("henshin_size")?.summary =
            Utils.formatPercentage(resources.configuration.fontScale.toDouble())
        findPreference<Preference>("henshin_glass")?.summary =
            Utils.formatPercentage(HenshinGlassIntensity.read(requireContext()))
    }

    override fun onStop() {
        observer.unsubscribe()
        super.onStop()
    }

    override fun onDestroyView() {
        choices?.dismiss()
        choices = null
        super.onDestroyView()
    }

    private fun explainPanels(combined: Boolean) {
        findPreference<Preference>("henshin_panels_note")?.apply {
            isVisible = ShadePanelsPreferenceController.isDualShadeAvailable(requireContext())
            setTitle(
                if (combined) R.string.shade_panels_combined_summary
                else R.string.shade_panels_separate_summary
            )
        }
    }

    private fun refreshTheme() {
        val saver =
            requireContext().getSystemService(PowerManager::class.java)?.isPowerSaveMode == true
        if (saver) choices?.dismiss()
        picker.isEnabled = !saver
        picker.dark = mode.getBoolean("dark_ui_mode") == true
        automatic.isEnabled = !saver
        val selected = schedule.getString(DarkModeScheduleStorage.KEY)
        automatic.isChecked = selected != getString(R.string.dark_ui_auto_mode_never)
        findPreference<Preference>("henshin_schedule_note")?.apply {
            isVisible = saver || automatic.isChecked
            title = if (saver) getString(R.string.henshin_theme_saver) else selected
        }
    }

    private fun setSchedule(value: String) {
        schedule.setString(DarkModeScheduleStorage.KEY, value)
        refreshTheme()
    }

    private fun chooseSchedule() {
        val context = requireContext()
        val selector =
            DarkModeSchedulePreference(context, isUiOnly = true, scheduleStorage = schedule)
        val options = resources.getStringArray(selector.values).drop(1).toTypedArray()
        val validation = DropDownPreference(context).apply { isPersistent = false }
        choices =
            AlertDialog.Builder(context)
                .setTitle(R.string.dark_ui_auto_mode_title)
                .setItems(options) { _, index ->
                    val value = options[index]
                    if (selector.onPreferenceChange(validation, value)) {
                        setSchedule(value)
                        if (value == getString(R.string.dark_ui_auto_mode_custom)) {
                            findPreference<Preference>("henshin_dark_options")?.performClick()
                        }
                    }
                }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
    }

    companion object {
        @JvmField
        val SEARCH_INDEX_DATA_PROVIDER: BaseSearchIndexProvider =
            object : BaseSearchIndexProvider(R.xml.henshin_appearance) {
                override fun isPageSearchEnabled(context: Context) = HenshinPages.isEnabled(context)
            }
    }
}

class HenshinThemePickerPreference(context: Context, attrs: AttributeSet) : Preference(context, attrs) {
    init {
        layoutResource = R.layout.henshin_appearance_picker
    }

    var choose: ((Boolean) -> Unit)? = null
    var dark = false
        set(value) {
            field = value
            notifyChanged()
        }

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        for (isDark in listOf(false, true)) {
            val id = if (isDark) R.id.henshin_theme_dark else R.id.henshin_theme_light
            (holder.findViewById(id) as RadioButton).apply {
                isChecked = dark == isDark
                isEnabled = this@HenshinThemePickerPreference.isEnabled
                setCompoundDrawablesWithIntrinsicBounds(
                    null,
                    HenshinThemePreview(context, isDark),
                    null,
                    HenshinSelectionMark(context, isChecked),
                )
                setOnClickListener { if (dark != isDark) choose?.invoke(isDark) }
            }
        }
    }
}
