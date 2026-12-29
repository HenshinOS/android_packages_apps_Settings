/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.henshin

import android.app.settings.SettingsEnums
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Bundle
import android.os.SystemProperties
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.preference.Preference
import androidx.preference.SwitchPreferenceCompat
import com.android.settings.R
import com.android.settings.dashboard.DashboardFragment
import com.android.settings.henshin.compose.GlassChoiceRow
import com.android.settings.search.BaseSearchIndexProvider
import com.android.settings.spa.preference.ComposePreference
import com.android.settingslib.search.SearchIndexable
import java.io.File
import java.util.Locale

/**
 * Clean, wrapped Performance & FAS control panel for HenshinOS.
 *
 * Writes only high-level policy keys to [Settings.Global]; a privileged vendor
 * service / init trigger applies kernel, PowerHAL, and FAS behavior safely.
 */
@SearchIndexable
class HenshinPerformanceFragment : DashboardFragment() {
    private var perfMode by mutableIntStateOf(MODE_BALANCED)
    private var fasEnabled by mutableStateOf(false)
    private var batteryTempC by mutableStateOf("-")
    private var fasTier by mutableStateOf("")

    private lateinit var fasSwitch: SwitchPreferenceCompat
    private lateinit var fasAppsPref: Preference
    private lateinit var memoryGuardSwitch: SwitchPreferenceCompat
    private lateinit var idleZramSwitch: SwitchPreferenceCompat
    private lateinit var liquidGlassPref: Preference

    override fun getLogTag() = "HenshinPerformance"

    override fun getMetricsCategory() = SettingsEnums.FUELGAUGE_BATTERY_SAVER

    override fun getPreferenceScreenResId() = R.xml.henshin_performance

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        super.onCreatePreferences(savedInstanceState, rootKey)
        val resolver = requireContext().contentResolver

        fasSwitch = findPreference("henshin_perf_fas_enabled")!!
        fasAppsPref = findPreference("henshin_perf_fas_apps")!!
        memoryGuardSwitch = findPreference("henshin_perf_memory_guard")!!
        idleZramSwitch = findPreference("henshin_perf_idle_zram_polish")!!
        liquidGlassPref = findPreference("henshin_perf_liquid_glass")!!

        findPreference<ComposePreference>("henshin_perf_mode")?.setContent {
            val choices =
                listOf(
                    stringResource(R.string.henshin_perf_mode_saver),
                    stringResource(R.string.henshin_perf_mode_balanced),
                    stringResource(R.string.henshin_perf_mode_boost),
                )
            GlassChoiceRow(
                title = stringResource(R.string.henshin_perf_mode_label),
                choices = choices,
                selected = perfMode.coerceIn(MODE_SAVER, MODE_BOOST),
                onSelect = { index ->
                    perfMode = index
                    Settings.Global.putInt(resolver, KEY_PERF_MODE, index)
                    setVendorProp(PROP_PERF_MODE, index.toString())
                },
            )
        }

        findPreference<ComposePreference>("henshin_perf_status")?.setContent {
            val profileLabel =
                when (perfMode) {
                    MODE_SAVER -> stringResource(R.string.henshin_perf_mode_saver)
                    MODE_BOOST -> stringResource(R.string.henshin_perf_mode_boost)
                    else -> stringResource(R.string.henshin_perf_mode_balanced)
                }
            val fasLabel =
                if (fasEnabled) {
                    if (fasTier.isNotEmpty()) "${stringResource(R.string.henshin_perf_fas_state_standby)} · $fasTier"
                    else stringResource(R.string.henshin_perf_fas_state_standby)
                } else {
                    stringResource(R.string.henshin_perf_fas_state_off)
                }
            PerformanceStatusCard(profile = profileLabel, temp = batteryTempC, fas = fasLabel)
        }

        fasSwitch.setOnPreferenceChangeListener { _, newValue ->
            val enabled = newValue as Boolean
            val value = if (enabled) 1 else 0
            fasEnabled = enabled
            Settings.Global.putInt(resolver, KEY_FAS_ENABLED, value)
            setVendorProp(PROP_FAS_ENABLED, value.toString())
            fasAppsPref.isEnabled = enabled
            true
        }

        memoryGuardSwitch.setOnPreferenceChangeListener { _, newValue ->
            val value = if (newValue as Boolean) 1 else 0
            Settings.Global.putInt(resolver, KEY_MEMORY_GUARD, value)
            setVendorProp(PROP_MEMORY_GUARD, value.toString())
            true
        }

        idleZramSwitch.setOnPreferenceChangeListener { _, newValue ->
            val value = if (newValue as Boolean) 1 else 0
            Settings.Global.putInt(resolver, KEY_IDLE_ZRAM_POLISH, value)
            setVendorProp(PROP_IDLE_ZRAM_POLISH, value.toString())
            true
        }
    }

    override fun onResume() {
        super.onResume()
        refreshState()
    }

    private fun refreshState() {
        val ctx = requireContext()
        val resolver = ctx.contentResolver

        perfMode =
            Settings.Global.getInt(resolver, KEY_PERF_MODE, MODE_BALANCED)
                .coerceIn(MODE_SAVER, MODE_BOOST)
        fasEnabled = Settings.Global.getInt(resolver, KEY_FAS_ENABLED, 0) == 1
        fasSwitch.isChecked = fasEnabled
        fasAppsPref.isEnabled = fasEnabled

        val rawGames = Settings.Global.getString(resolver, KEY_FAS_GAMES).orEmpty()
        val gameCount = rawGames.split(',').count { it.isNotBlank() }
        fasAppsPref.summary =
            if (gameCount == 0) getString(R.string.henshin_perf_fas_apps_empty)
            else resources.getQuantityString(R.plurals.henshin_perf_fas_apps_count, gameCount, gameCount)

        memoryGuardSwitch.isChecked = Settings.Global.getInt(resolver, KEY_MEMORY_GUARD, 1) == 1
        idleZramSwitch.isChecked = Settings.Global.getInt(resolver, KEY_IDLE_ZRAM_POLISH, 1) == 1

        val glassPreset = HenshinGlassFragment.readStyle(ctx).preset
        liquidGlassPref.summary =
            getString(
                when (glassPreset) {
                    GlassPreset.Liquid -> R.string.henshin_glass_preset_liquid
                    GlassPreset.Vibrant -> R.string.henshin_glass_preset_vibrant
                    GlassPreset.Gaussian -> R.string.henshin_glass_preset_gaussian
                    GlassPreset.Custom -> R.string.henshin_glass_preset_custom
                }
            )

        batteryTempC = readBatteryTemp()
        fasTier = detectFasTier()
    }


    /** Honest multi-device detection of the strongest supported FAS tier on this kernel. */
    private fun detectFasTier(): String {
        val vendorMode = SystemProperties.get("ro.vendor.henshin.fas.mode", "").trim()
        if (vendorMode.equals("kernel", ignoreCase = true) ||
            File("/sys/module/fas").exists() ||
            File("/sys/kernel/fas").exists() ||
            File("/sys/module/mtk_fpsgo").exists() ||
            File("/dev/fas").exists()
        ) {
            return getString(R.string.henshin_perf_fas_tier_kernel)
        }
        if (File("/proc/sys/kernel/sched_util_clamp_min").exists() ||
            File("/dev/cpuctl/top-app/cpu.uclamp.min").exists()
        ) {
            return getString(R.string.henshin_perf_fas_tier_uclamp)
        }
        if (File("/sys/devices/system/cpu/cpu0/cpufreq").exists()) {
            return getString(R.string.henshin_perf_fas_tier_powerhal)
        }
        return getString(R.string.henshin_perf_fas_tier_basic)
    }

    private fun readBatteryTemp(): String {
        val intent =
            requireContext().registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                ?: return "-"
        val tenths = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1)
        if (tenths <= 0) return "-"
        return String.format(Locale.US, "%.1f°C", tenths / 10f)
    }

    private fun setVendorProp(key: String, value: String) {
        try {
            SystemProperties.set(key, value)
        } catch (_: RuntimeException) {
            // Device tree has not wired the vendor performance handler yet.
        }
    }

    companion object {
        const val KEY_PERF_MODE = "henshin_perf_mode"
        const val KEY_FAS_ENABLED = "henshin_fas_enabled"
        const val KEY_FAS_GAMES = "henshin_fas_games"
        const val KEY_MEMORY_GUARD = "henshin_memory_guard"
        const val KEY_IDLE_ZRAM_POLISH = "henshin_idle_zram_polish"

        const val PROP_PERF_MODE = "persist.sys.henshin.perf.mode"
        const val PROP_FAS_ENABLED = "persist.sys.henshin.fas.enabled"
        const val PROP_MEMORY_GUARD = "persist.sys.henshin.perf.memory_guard"
        const val PROP_IDLE_ZRAM_POLISH = "persist.sys.henshin.perf.idle_zram"

        const val MODE_SAVER = 0
        const val MODE_BALANCED = 1
        const val MODE_BOOST = 2

        @JvmField val SEARCH_INDEX_DATA_PROVIDER = BaseSearchIndexProvider(R.xml.henshin_performance)
    }
}

@Composable
private fun PerformanceStatusCard(profile: String, temp: String, fas: String) {
    Column(Modifier.fillMaxWidth()) {
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 16.dp),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp, horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            StatusMetric(
                label = stringResource(R.string.henshin_perf_status_profile),
                value = profile,
                modifier = Modifier.weight(1f),
            )
            VerticalDivider(
                modifier = Modifier.height(34.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
            )
            StatusMetric(
                label = stringResource(R.string.henshin_perf_status_temp),
                value = temp,
                modifier = Modifier.weight(1f),
            )
            VerticalDivider(
                modifier = Modifier.height(34.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
            )
            StatusMetric(
                label = stringResource(R.string.henshin_perf_status_fas),
                value = fas,
                accent = true,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun StatusMetric(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    accent: Boolean = false,
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            color =
                if (accent) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}
