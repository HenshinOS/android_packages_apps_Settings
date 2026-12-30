/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.henshin

import android.app.settings.SettingsEnums
import android.content.ContentResolver
import android.content.Context
import android.database.ContentObserver
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.text.format.DateFormat
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.preference.ListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.SwitchPreferenceCompat
import com.android.internal.policy.SystemBarUtils
import com.android.settings.R
import com.android.settings.Utils
import com.android.settings.dashboard.DashboardFragment
import com.android.settings.henshin.compose.StatusBarClusterCard
import com.android.settings.henshin.compose.StatusBarLayoutCard
import com.android.settings.henshin.compose.StatusBarNotificationsCard
import com.android.settings.henshin.compose.StatusBarPreviewCard
import com.android.settings.henshin.compose.StatusBarRowsCard
import com.android.settings.search.BaseSearchIndexProvider
import com.android.settings.spa.preference.ComposePreference
import com.android.settingslib.search.SearchIndexable
import lineageos.providers.LineageSettings

private object HenshinStatusBarUtils {
    const val KEY_STATUS_STYLE = "henshin_status_style"
    const val STYLE_HENSHIN = 0
    const val STYLE_IOS = 1

    const val KEY_COLORED_NOTIF = "henshin_sb_colored_notifs"
    const val KEY_COMPACT_NOTIF = "henshin_sb_compact_notifs"
    const val KEY_DUAL_BAR = "henshin_sb_dual_bar"
    const val KEY_UNIFIED_CLUSTER = "henshin_sb_unified_cluster"
    const val KEY_DUAL_ROW2_HEIGHT_DP = "henshin_sb_row2_height_dp"
    const val KEY_HEIGHT_OFFSET_DP = "henshin_sb_height_offset_dp"
    const val KEY_SIDE_PADDING_DP = "henshin_sb_padding_side_dp"
    const val KEY_TOP_OFFSET_DP = "henshin_sb_padding_top_dp"
    const val KEY_SYSTEM_ICON_SPACING_DP = "henshin_sb_icon_spacing_dp"
    const val KEY_NOTIF_ICON_SPACING_DP = "henshin_sb_notif_spacing_dp"
    const val KEY_CLUSTER_SIZE_DP = "henshin_sb_cluster_size_dp"

    const val KEY_ICON_BLACKLIST = "icon_blacklist"
    const val KEY_CLOCK_SECONDS = "clock_seconds"

    const val CLOCK_POSITION_CENTER = 1
    const val CLOCK_POSITION_LEFT = 2
    const val BATTERY_STYLE_TEXT = 2
    const val QS_SLIDER_HIDDEN = 0

    fun isRtl(context: Context): Boolean =
        context.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL

    fun hasCenteredCutout(context: Context): Boolean {
        val wm = context.getSystemService(WindowManager::class.java) ?: return false
        val metrics = wm.currentWindowMetrics
        val cutout = metrics.windowInsets.displayCutout ?: return false
        val centerX = metrics.bounds.width() / 2
        return cutout.boundingRectTop.let {
            !it.isEmpty && it.left <= centerX && it.right >= centerX
        }
    }

    fun statusStyle(resolver: ContentResolver): Int =
        Settings.Secure.getInt(resolver, KEY_STATUS_STYLE, 0)
}

/** Native Settings subscreen replacing LineageParts' StatusBarSettings, styled like Tampilan. */
@SearchIndexable
class HenshinStatusBarFragment : DashboardFragment() {
    private val styleObserver =
        object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                if (context != null) refreshState()
            }
        }

    private lateinit var quickPulldown: ListPreference
    private lateinit var clockCategory: PreferenceCategory
    private lateinit var clockPosition: ListPreference
    private lateinit var clockSeconds: SwitchPreferenceCompat
    private lateinit var clockAutoHide: SwitchPreferenceCompat
    private lateinit var clockAmPm: ListPreference
    private lateinit var clockNote: Preference
    private lateinit var batteryCategory: PreferenceCategory
    private lateinit var batteryStyle: ListPreference
    private lateinit var batteryPercent: ListPreference
    private lateinit var batteryNote: Preference
    private lateinit var brightnessSlider: ListPreference
    private lateinit var brightnessPosition: ListPreference
    private lateinit var autoBrightness: SwitchPreferenceCompat
    private lateinit var layoutReset: Preference

    private val editor = HenshinStatusBarEditor()

    override fun getLogTag() = "HenshinStatusBar"

    override fun getMetricsCategory() = SettingsEnums.DISPLAY

    override fun getPreferenceScreenResId() = R.xml.henshin_status_bar

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        super.onCreatePreferences(savedInstanceState, rootKey)
        val resolver = requireContext().contentResolver

        quickPulldown = requireNotNull(findPreference("qs_quick_pulldown"))
        clockCategory = requireNotNull(findPreference("henshin_status_bar_clock_category"))
        clockPosition = requireNotNull(findPreference("status_bar_clock"))
        clockSeconds = requireNotNull(findPreference(HenshinStatusBarUtils.KEY_CLOCK_SECONDS))
        clockAutoHide = requireNotNull(findPreference("status_bar_clock_auto_hide"))
        clockAmPm = requireNotNull(findPreference("status_bar_am_pm"))
        clockNote = requireNotNull(findPreference("henshin_status_bar_clock_note"))
        batteryCategory = requireNotNull(findPreference("henshin_status_bar_battery_category"))
        batteryStyle = requireNotNull(findPreference("status_bar_battery_style"))
        batteryPercent = requireNotNull(findPreference("status_bar_show_battery_percent"))
        batteryNote = requireNotNull(findPreference("henshin_status_bar_battery_note"))
        brightnessSlider = requireNotNull(findPreference("qs_show_brightness_slider"))
        brightnessPosition = requireNotNull(findPreference("qs_brightness_slider_position"))
        autoBrightness = requireNotNull(findPreference("qs_show_auto_brightness"))
        layoutReset = requireNotNull(findPreference("henshin_status_bar_layout_reset"))

        quickPulldown.setSummaryProvider { pref ->
            val value = (pref as ListPreference).value?.toIntOrNull() ?: 0
            val res = pref.context.resources
            when (value) {
                0 -> res.getString(R.string.henshin_status_bar_quick_pulldown_off)
                1, 2 -> {
                    val isLeft = (value == 2) xor HenshinStatusBarUtils.isRtl(pref.context)
                    val side =
                        res.getString(
                            if (isLeft) R.string.henshin_status_bar_left
                            else R.string.henshin_status_bar_right
                        )
                    res.getString(R.string.henshin_status_bar_quick_pulldown_summary, side)
                }
                else -> ""
            }
        }
        quickPulldown.setOnPreferenceChangeListener { _, newValue ->
            LineageSettings.System.putInt(
                resolver,
                LineageSettings.System.STATUS_BAR_QUICK_QS_PULLDOWN,
                (newValue as String).toInt(),
            )
            true
        }

        clockPosition.setOnPreferenceChangeListener { _, newValue ->
            val pos = (newValue as String).toInt()
            LineageSettings.System.putInt(resolver, LineageSettings.System.STATUS_BAR_CLOCK, pos)
            updateClockNote(HenshinStatusBarUtils.statusStyle(resolver), pos)
            editor.sample = editor.sample.copy(clockPosition = pos)
            true
        }
        clockSeconds.setOnPreferenceChangeListener { _, newValue ->
            Settings.Secure.putInt(
                resolver,
                HenshinStatusBarUtils.KEY_CLOCK_SECONDS,
                if (newValue as Boolean) 1 else 0,
            )
            editor.sample = editor.sample.copy(clockSeconds = newValue)
            true
        }
        clockAutoHide.setOnPreferenceChangeListener { _, newValue ->
            LineageSettings.System.putInt(
                resolver,
                LineageSettings.System.STATUS_BAR_CLOCK_AUTO_HIDE,
                if (newValue as Boolean) 1 else 0,
            )
            true
        }
        clockAmPm.setOnPreferenceChangeListener { _, newValue ->
            LineageSettings.System.putInt(
                resolver,
                LineageSettings.System.STATUS_BAR_AM_PM,
                (newValue as String).toInt(),
            )
            true
        }

        batteryStyle.setOnPreferenceChangeListener { _, newValue ->
            val style = (newValue as String).toInt()
            LineageSettings.System.putInt(
                resolver,
                LineageSettings.System.STATUS_BAR_BATTERY_STYLE,
                style,
            )
            updateBatteryState(HenshinStatusBarUtils.statusStyle(resolver), style)
            true
        }
        batteryPercent.setOnPreferenceChangeListener { _, newValue ->
            val percent = (newValue as String).toInt()
            LineageSettings.System.putInt(
                resolver,
                LineageSettings.System.STATUS_BAR_SHOW_BATTERY_PERCENT,
                percent,
            )
            editor.sample = editor.sample.copy(batteryPercent = percent)
            true
        }

        brightnessSlider.setOnPreferenceChangeListener { _, newValue ->
            val mode = (newValue as String).toInt()
            LineageSettings.Secure.putInt(
                resolver,
                LineageSettings.Secure.QS_SHOW_BRIGHTNESS_SLIDER,
                mode,
            )
            updateBrightnessDependents(mode)
            true
        }
        brightnessPosition.setOnPreferenceChangeListener { _, newValue ->
            LineageSettings.Secure.putInt(
                resolver,
                LineageSettings.Secure.QS_BRIGHTNESS_SLIDER_POSITION,
                (newValue as String).toInt(),
            )
            true
        }
        autoBrightness.isVisible =
            resources.getBoolean(com.android.internal.R.bool.config_automatic_brightness_available)
        autoBrightness.setOnPreferenceChangeListener { _, newValue ->
            LineageSettings.Secure.putInt(
                resolver,
                LineageSettings.Secure.QS_SHOW_AUTO_BRIGHTNESS,
                if (newValue as Boolean) 1 else 0,
            )
            true
        }

        layoutReset.setOnPreferenceClickListener {
            val defaults = StatusBarSample()
            put(HenshinStatusBarUtils.KEY_DUAL_ROW2_HEIGHT_DP, defaults.row2HeightDp)
            put(HenshinStatusBarUtils.KEY_HEIGHT_OFFSET_DP, defaults.heightOffsetDp)
            put(HenshinStatusBarUtils.KEY_SIDE_PADDING_DP, defaults.sidePaddingDp)
            put(HenshinStatusBarUtils.KEY_TOP_OFFSET_DP, defaults.topOffsetDp)
            put(HenshinStatusBarUtils.KEY_SYSTEM_ICON_SPACING_DP, defaults.iconSpacingDp)
            put(HenshinStatusBarUtils.KEY_NOTIF_ICON_SPACING_DP, defaults.notifSpacingDp)
            editor.guide = null
            loadSample()
            true
        }

        card(HenshinStatusBarUtils.KEY_UNIFIED_CLUSTER) {
            StatusBarClusterCard(
                editor,
                onShape = {
                    put(HenshinStatusBarUtils.KEY_UNIFIED_CLUSTER, it)
                    editor.sample = editor.sample.copy(cluster = it)
                    editor.guide = null
                },
                onSize = {
                    put(HenshinStatusBarUtils.KEY_CLUSTER_SIZE_DP, it)
                    editor.sample = editor.sample.copy(clusterSizeDp = it)
                    editor.guide = StatusBarGuide.CLUSTER
                },
            )
        }
        card(HenshinStatusBarUtils.KEY_DUAL_BAR) {
            StatusBarRowsCard(
                editor,
                onDual = {
                    put(HenshinStatusBarUtils.KEY_DUAL_BAR, if (it) 1 else 0)
                    editor.sample = editor.sample.copy(dualBar = it)
                    editor.guide = null
                },
                onRow2Height = {
                    editor.sample = editor.sample.copy(row2HeightDp = it)
                    editor.guide = StatusBarGuide.ROW_2
                },
                // The height of the bar moves every window, so it is saved once.
                onRow2HeightDone = {
                    put(
                        HenshinStatusBarUtils.KEY_DUAL_ROW2_HEIGHT_DP,
                        editor.sample.row2HeightDp,
                    )
                },
            )
        }
        card("henshin_status_bar_layout_sliders") {
            StatusBarLayoutCard(
                editor,
                onChange = ::changeMeasure,
                onHeightDone = {
                    put(HenshinStatusBarUtils.KEY_HEIGHT_OFFSET_DP, editor.sample.heightOffsetDp)
                },
            )
        }
        card(HenshinStatusBarUtils.KEY_COLORED_NOTIF) {
            StatusBarNotificationsCard(
                editor,
                onCompact = {
                    put(HenshinStatusBarUtils.KEY_COMPACT_NOTIF, if (it) 1 else 0)
                    editor.sample = editor.sample.copy(compactNotifs = it)
                    editor.guide = null
                },
                onColored = {
                    put(HenshinStatusBarUtils.KEY_COLORED_NOTIF, if (it) 1 else 0)
                    editor.sample = editor.sample.copy(coloredNotifs = it)
                },
            )
        }
    }

    private fun card(key: String, content: @Composable () -> Unit) {
        requireNotNull(findPreference<ComposePreference>(key)).setContent(content)
    }

    private fun put(key: String, value: Int) {
        Settings.Secure.putInt(requireContext().contentResolver, key, value)
    }

    private fun changeMeasure(guide: StatusBarGuide, value: Int) {
        val sample = editor.sample
        editor.guide = guide
        editor.sample =
            when (guide) {
                StatusBarGuide.HEIGHT -> sample.copy(heightOffsetDp = value)
                StatusBarGuide.TOP -> {
                    put(HenshinStatusBarUtils.KEY_TOP_OFFSET_DP, value)
                    sample.copy(topOffsetDp = value)
                }
                StatusBarGuide.SIDE -> {
                    put(HenshinStatusBarUtils.KEY_SIDE_PADDING_DP, value)
                    sample.copy(sidePaddingDp = value)
                }
                StatusBarGuide.ICONS -> {
                    put(HenshinStatusBarUtils.KEY_SYSTEM_ICON_SPACING_DP, value)
                    sample.copy(iconSpacingDp = value)
                }
                StatusBarGuide.NOTIFICATIONS -> {
                    put(HenshinStatusBarUtils.KEY_NOTIF_ICON_SPACING_DP, value)
                    sample.copy(notifSpacingDp = value)
                }
                StatusBarGuide.CLUSTER,
                StatusBarGuide.ROW_2 -> sample
            }
    }

    /** Reads everything that the pictures show. */
    private fun loadSample() {
        val context = requireContext()
        val resolver = context.contentResolver
        val density = resources.displayMetrics.density
        val cutout =
            context
                .getSystemService(WindowManager::class.java)
                ?.currentWindowMetrics
                ?.windowInsets
                ?.displayCutout
        val defaults = StatusBarSample()
        fun get(key: String, fallback: Int) = Settings.Secure.getInt(resolver, key, fallback)
        editor.sample =
            StatusBarSample(
                style = HenshinStatusBarUtils.statusStyle(resolver),
                cluster = get(HenshinStatusBarUtils.KEY_UNIFIED_CLUSTER, defaults.cluster),
                clusterSizeDp =
                    get(HenshinStatusBarUtils.KEY_CLUSTER_SIZE_DP, defaults.clusterSizeDp)
                        .coerceIn(
                            StatusBarSample.MIN_CLUSTER_SIZE_DP,
                            StatusBarSample.MAX_CLUSTER_SIZE_DP,
                        ),
                dualBar = get(HenshinStatusBarUtils.KEY_DUAL_BAR, 0) != 0,
                row2HeightDp =
                    get(HenshinStatusBarUtils.KEY_DUAL_ROW2_HEIGHT_DP, defaults.row2HeightDp),
                heightOffsetDp =
                    get(HenshinStatusBarUtils.KEY_HEIGHT_OFFSET_DP, defaults.heightOffsetDp),
                sidePaddingDp =
                    get(HenshinStatusBarUtils.KEY_SIDE_PADDING_DP, defaults.sidePaddingDp),
                topOffsetDp = get(HenshinStatusBarUtils.KEY_TOP_OFFSET_DP, defaults.topOffsetDp),
                iconSpacingDp =
                    get(HenshinStatusBarUtils.KEY_SYSTEM_ICON_SPACING_DP, defaults.iconSpacingDp),
                notifSpacingDp =
                    get(HenshinStatusBarUtils.KEY_NOTIF_ICON_SPACING_DP, defaults.notifSpacingDp),
                coloredNotifs = get(HenshinStatusBarUtils.KEY_COLORED_NOTIF, 0) != 0,
                compactNotifs = get(HenshinStatusBarUtils.KEY_COMPACT_NOTIF, 1) != 0,
                clockPosition =
                    LineageSettings.System.getInt(
                        resolver,
                        LineageSettings.System.STATUS_BAR_CLOCK,
                        HenshinStatusBarUtils.CLOCK_POSITION_LEFT,
                    ),
                clockSeconds = get(HenshinStatusBarUtils.KEY_CLOCK_SECONDS, 0) != 0,
                batteryPercent =
                    LineageSettings.System.getInt(
                        resolver,
                        LineageSettings.System.STATUS_BAR_SHOW_BATTERY_PERCENT,
                        0,
                    ),
                baseHeightDp = SystemBarUtils.getStatusBarHeight(context) / density,
                cutoutHeightDp = (cutout?.safeInsetTop ?: 0) / density,
                cutoutInCenter = HenshinStatusBarUtils.hasCenteredCutout(context),
            )
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val list = super.onCreateView(inflater, container, savedInstanceState)
        // A low window has no room for a preview that stays.
        if (resources.configuration.screenHeightDp < 480) return list
        return HenshinPinnedPreview.above(list) { StatusBarPreviewCard(editor) }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        HenshinPinnedPreview.clipList(view, listView)
    }

    override fun onStart() {
        super.onStart()
        requireContext()
            .contentResolver
            .registerContentObserver(
                Settings.Secure.getUriFor(HenshinStatusBarUtils.KEY_STATUS_STYLE),
                false,
                styleObserver,
            )
    }

    override fun onResume() {
        super.onResume()
        refreshState()
    }

    override fun onStop() {
        requireContext().contentResolver.unregisterContentObserver(styleObserver)
        super.onStop()
    }

    private fun refreshState() {
        val context = requireContext()
        val resolver = context.contentResolver
        val isRtl = HenshinStatusBarUtils.isRtl(context)
        val statusStyle = HenshinStatusBarUtils.statusStyle(resolver)
        val blacklist = Settings.Secure.getString(resolver, HenshinStatusBarUtils.KEY_ICON_BLACKLIST)

        quickPulldown.setEntries(
            if (isRtl) R.array.henshin_status_bar_quick_pulldown_entries_rtl
            else R.array.henshin_status_bar_quick_pulldown_entries
        )
        quickPulldown.value =
            LineageSettings.System.getInt(
                    resolver,
                    LineageSettings.System.STATUS_BAR_QUICK_QS_PULLDOWN,
                    0,
                )
                .toString()

        val hideClock = TextUtils.delimitedStringContains(blacklist, ',', "clock")
        clockCategory.isVisible = !hideClock

        val trafficMode =
            LineageSettings.Secure.getInt(resolver, LineageSettings.Secure.NETWORK_TRAFFIC_MODE, 0)
        val trafficPos =
            LineageSettings.Secure.getInt(
                resolver,
                LineageSettings.Secure.NETWORK_TRAFFIC_POSITION,
                1,
            )
        val disallowCenter =
            HenshinStatusBarUtils.hasCenteredCutout(context) ||
                (trafficMode != 0 && trafficPos == HenshinStatusBarUtils.CLOCK_POSITION_CENTER)

        if (disallowCenter) {
            clockPosition.setEntries(
                if (isRtl) R.array.henshin_status_bar_clock_position_entries_notch_rtl
                else R.array.henshin_status_bar_clock_position_entries_notch
            )
            clockPosition.setEntryValues(R.array.henshin_status_bar_clock_position_values_notch)
        } else {
            clockPosition.setEntries(
                if (isRtl) R.array.henshin_status_bar_clock_position_entries_rtl
                else R.array.henshin_status_bar_clock_position_entries
            )
            clockPosition.setEntryValues(R.array.henshin_status_bar_clock_position_values)
        }

        val currentClockPos =
            LineageSettings.System.getInt(
                resolver,
                LineageSettings.System.STATUS_BAR_CLOCK,
                HenshinStatusBarUtils.CLOCK_POSITION_LEFT,
            )
        clockPosition.value = currentClockPos.toString()
        clockSeconds.isChecked =
            Settings.Secure.getInt(resolver, HenshinStatusBarUtils.KEY_CLOCK_SECONDS, 0) != 0
        clockAutoHide.isChecked =
            LineageSettings.System.getInt(
                resolver,
                LineageSettings.System.STATUS_BAR_CLOCK_AUTO_HIDE,
                0,
            ) != 0

        if (DateFormat.is24HourFormat(context)) {
            clockAmPm.isEnabled = false
            clockAmPm.summaryProvider =
                Preference.SummaryProvider<ListPreference> {
                    context.getString(R.string.henshin_status_bar_am_pm_info)
                }
        } else {
            clockAmPm.isEnabled = true
            clockAmPm.summaryProvider = ListPreference.SimpleSummaryProvider.getInstance()
            clockAmPm.value =
                LineageSettings.System.getInt(resolver, LineageSettings.System.STATUS_BAR_AM_PM, 2)
                    .toString()
        }
        updateClockNote(statusStyle, currentClockPos)

        val hideBattery =
            !Utils.isBatteryPresent(context) ||
                TextUtils.delimitedStringContains(blacklist, ',', "battery")
        batteryCategory.isVisible = !hideBattery
        val currentBatteryStyle =
            LineageSettings.System.getInt(
                resolver,
                LineageSettings.System.STATUS_BAR_BATTERY_STYLE,
                0,
            )
        batteryStyle.value = currentBatteryStyle.toString()
        batteryPercent.value =
            LineageSettings.System.getInt(
                    resolver,
                    LineageSettings.System.STATUS_BAR_SHOW_BATTERY_PERCENT,
                    0,
                )
                .toString()
        updateBatteryState(statusStyle, currentBatteryStyle)

        val sliderMode =
            LineageSettings.Secure.getInt(
                resolver,
                LineageSettings.Secure.QS_SHOW_BRIGHTNESS_SLIDER,
                1,
            )
        brightnessSlider.value = sliderMode.toString()
        brightnessPosition.value =
            LineageSettings.Secure.getInt(
                    resolver,
                    LineageSettings.Secure.QS_BRIGHTNESS_SLIDER_POSITION,
                    0,
                )
                .toString()
        autoBrightness.isChecked =
            LineageSettings.Secure.getInt(
                resolver,
                LineageSettings.Secure.QS_SHOW_AUTO_BRIGHTNESS,
                1,
            ) != 0
        updateBrightnessDependents(sliderMode)
        loadSample()
    }

    private fun updateClockNote(statusStyle: Int, clockPos: Int) {
        // Android (style 2) now defaults to the left clock position, so no centered-clock note.
        clockNote.isVisible = false
    }

    private fun updateBatteryState(statusStyle: Int, batteryIconStyle: Int) {
        when (statusStyle) {
            HenshinStatusBarUtils.STYLE_HENSHIN -> {
                batteryStyle.isEnabled = false
                batteryPercent.isEnabled = true
                batteryNote.setTitle(R.string.henshin_status_bar_battery_henshin_note)
                batteryNote.isVisible = batteryCategory.isVisible
            }
            HenshinStatusBarUtils.STYLE_IOS -> {
                batteryStyle.isEnabled = false
                batteryPercent.isEnabled = false
                batteryNote.setTitle(R.string.henshin_status_bar_battery_classic_note)
                batteryNote.isVisible = batteryCategory.isVisible
            }
            else -> {
                batteryStyle.isEnabled = true
                batteryPercent.isEnabled =
                    batteryIconStyle != HenshinStatusBarUtils.BATTERY_STYLE_TEXT
                batteryNote.isVisible = false
            }
        }
    }

    private fun updateBrightnessDependents(sliderMode: Int) {
        val enabled = sliderMode != HenshinStatusBarUtils.QS_SLIDER_HIDDEN
        brightnessPosition.isEnabled = enabled
        autoBrightness.isEnabled = enabled
    }

    companion object {
        @JvmField
        val SEARCH_INDEX_DATA_PROVIDER: BaseSearchIndexProvider =
            object : BaseSearchIndexProvider(R.xml.henshin_status_bar) {
                override fun isPageSearchEnabled(context: Context) = HenshinPages.isEnabled(context)
            }
    }
}

/** Native Settings subscreen replacing LineageParts' NetworkTrafficSettings. */
@SearchIndexable
class HenshinNetworkTrafficFragment : DashboardFragment() {
    private lateinit var modePref: ListPreference
    private lateinit var positionPref: ListPreference
    private lateinit var autoHidePref: SwitchPreferenceCompat
    private lateinit var hideArrowsPref: SwitchPreferenceCompat
    private lateinit var unitsPref: ListPreference
    private lateinit var showUnitsPref: ListPreference

    override fun getLogTag() = "HenshinNetworkTraffic"

    override fun getMetricsCategory() = SettingsEnums.DISPLAY

    override fun getPreferenceScreenResId() = R.xml.henshin_network_traffic

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        super.onCreatePreferences(savedInstanceState, rootKey)
        val context = requireContext()
        val resolver = context.contentResolver

        modePref = requireNotNull(findPreference(LineageSettings.Secure.NETWORK_TRAFFIC_MODE))
        positionPref =
            requireNotNull(findPreference(LineageSettings.Secure.NETWORK_TRAFFIC_POSITION))
        autoHidePref =
            requireNotNull(findPreference(LineageSettings.Secure.NETWORK_TRAFFIC_AUTOHIDE))
        hideArrowsPref =
            requireNotNull(findPreference(LineageSettings.Secure.NETWORK_TRAFFIC_HIDE_ARROWS))
        unitsPref = requireNotNull(findPreference(LineageSettings.Secure.NETWORK_TRAFFIC_UNITS))
        showUnitsPref =
            requireNotNull(findPreference(LineageSettings.Secure.NETWORK_TRAFFIC_SHOW_UNITS))

        val mode =
            LineageSettings.Secure.getInt(resolver, LineageSettings.Secure.NETWORK_TRAFFIC_MODE, 0)
        modePref.value = mode.toString()
        modePref.setOnPreferenceChangeListener { _, newValue ->
            val next = (newValue as String).toInt()
            LineageSettings.Secure.putInt(
                resolver,
                LineageSettings.Secure.NETWORK_TRAFFIC_MODE,
                next,
            )
            updateEnabled(next)
            true
        }

        val clockPos =
            LineageSettings.System.getInt(
                resolver,
                LineageSettings.System.STATUS_BAR_CLOCK,
                HenshinStatusBarUtils.CLOCK_POSITION_LEFT,
            )
        val disallowCenter =
            HenshinStatusBarUtils.hasCenteredCutout(context) ||
                clockPos == HenshinStatusBarUtils.CLOCK_POSITION_CENTER
        val isRtl = HenshinStatusBarUtils.isRtl(context)
        if (disallowCenter) {
            positionPref.setEntries(
                if (isRtl) R.array.henshin_net_traffic_position_entries_notch_rtl
                else R.array.henshin_net_traffic_position_entries_notch
            )
            positionPref.setEntryValues(R.array.henshin_net_traffic_position_values_notch)
        } else {
            positionPref.setEntries(
                if (isRtl) R.array.henshin_net_traffic_position_entries_rtl
                else R.array.henshin_net_traffic_position_entries
            )
            positionPref.setEntryValues(R.array.henshin_net_traffic_position_values)
        }

        var pos =
            LineageSettings.Secure.getInt(
                resolver,
                LineageSettings.Secure.NETWORK_TRAFFIC_POSITION,
                POSITION_CENTER,
            )
        if (disallowCenter && pos == POSITION_CENTER) {
            pos = POSITION_END
            LineageSettings.Secure.putInt(
                resolver,
                LineageSettings.Secure.NETWORK_TRAFFIC_POSITION,
                pos,
            )
        }
        positionPref.value = pos.toString()
        positionPref.setOnPreferenceChangeListener { _, newValue ->
            LineageSettings.Secure.putInt(
                resolver,
                LineageSettings.Secure.NETWORK_TRAFFIC_POSITION,
                (newValue as String).toInt(),
            )
            true
        }

        autoHidePref.isChecked =
            LineageSettings.Secure.getInt(
                resolver,
                LineageSettings.Secure.NETWORK_TRAFFIC_AUTOHIDE,
                0,
            ) != 0
        autoHidePref.setOnPreferenceChangeListener { _, newValue ->
            LineageSettings.Secure.putInt(
                resolver,
                LineageSettings.Secure.NETWORK_TRAFFIC_AUTOHIDE,
                if (newValue as Boolean) 1 else 0,
            )
            true
        }

        hideArrowsPref.isChecked =
            LineageSettings.Secure.getInt(
                resolver,
                LineageSettings.Secure.NETWORK_TRAFFIC_HIDE_ARROWS,
                0,
            ) != 0
        hideArrowsPref.setOnPreferenceChangeListener { _, newValue ->
            LineageSettings.Secure.putInt(
                resolver,
                LineageSettings.Secure.NETWORK_TRAFFIC_HIDE_ARROWS,
                if (newValue as Boolean) 1 else 0,
            )
            true
        }

        val units =
            LineageSettings.Secure.getInt(
                resolver,
                LineageSettings.Secure.NETWORK_TRAFFIC_UNITS,
                UNITS_KILOBYTES,
            )
        unitsPref.value = units.toString()
        unitsPref.setOnPreferenceChangeListener { _, newValue ->
            val next = (newValue as String).toInt()
            LineageSettings.Secure.putInt(
                resolver,
                LineageSettings.Secure.NETWORK_TRAFFIC_UNITS,
                next,
            )
            adjustShowUnits(next, resolver)
            true
        }

        showUnitsPref.setOnPreferenceChangeListener { _, newValue ->
            LineageSettings.Secure.putInt(
                resolver,
                LineageSettings.Secure.NETWORK_TRAFFIC_SHOW_UNITS,
                (newValue as String).toInt(),
            )
            true
        }
        adjustShowUnits(units, resolver)
        updateEnabled(mode)
    }

    private fun adjustShowUnits(units: Int, resolver: ContentResolver) {
        var showUnits =
            LineageSettings.Secure.getInt(
                resolver,
                LineageSettings.Secure.NETWORK_TRAFFIC_SHOW_UNITS,
                SHOW_UNITS_ON,
            )
        when (units) {
            UNITS_KILOBYTES,
            UNITS_MEGABYTES -> {
                showUnitsPref.setEntries(R.array.henshin_net_traffic_show_units_entries)
                showUnitsPref.setEntryValues(R.array.henshin_net_traffic_show_units_values)
            }
            UNITS_AUTOBYTES -> {
                if (showUnits == SHOW_UNITS_OFF) {
                    showUnits = SHOW_UNITS_COMPACT
                    LineageSettings.Secure.putInt(
                        resolver,
                        LineageSettings.Secure.NETWORK_TRAFFIC_SHOW_UNITS,
                        showUnits,
                    )
                }
                showUnitsPref.setEntries(R.array.henshin_net_traffic_show_units_entries_auto)
                showUnitsPref.setEntryValues(R.array.henshin_net_traffic_show_units_values_auto)
            }
            else -> {
                if (showUnits == SHOW_UNITS_COMPACT) {
                    showUnits = SHOW_UNITS_ON
                    LineageSettings.Secure.putInt(
                        resolver,
                        LineageSettings.Secure.NETWORK_TRAFFIC_SHOW_UNITS,
                        showUnits,
                    )
                }
                showUnitsPref.setEntries(R.array.henshin_net_traffic_show_units_entries_bits)
                showUnitsPref.setEntryValues(R.array.henshin_net_traffic_show_units_values_bits)
            }
        }
        showUnitsPref.value = showUnits.toString()
    }

    private fun updateEnabled(mode: Int) {
        val enabled = mode != 0
        positionPref.isEnabled = enabled
        autoHidePref.isEnabled = enabled
        hideArrowsPref.isEnabled = enabled
        unitsPref.isEnabled = enabled
        showUnitsPref.isEnabled = enabled
    }

    companion object {
        private const val POSITION_CENTER = 1
        private const val POSITION_END = 2
        private const val UNITS_KILOBYTES = 2
        private const val UNITS_MEGABYTES = 3
        private const val UNITS_AUTOBYTES = 4
        private const val SHOW_UNITS_OFF = 0
        private const val SHOW_UNITS_ON = 1
        private const val SHOW_UNITS_COMPACT = 2

        @JvmField
        val SEARCH_INDEX_DATA_PROVIDER: BaseSearchIndexProvider =
            object : BaseSearchIndexProvider(R.xml.henshin_network_traffic) {
                override fun isPageSearchEnabled(context: Context) = HenshinPages.isEnabled(context)
            }
    }
}
