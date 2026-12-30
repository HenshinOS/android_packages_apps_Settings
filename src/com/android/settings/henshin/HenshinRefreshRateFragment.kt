/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.henshin

import android.app.settings.SettingsEnums
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.android.settings.R
import com.android.settings.dashboard.DashboardFragment
import com.android.settings.henshin.compose.RefreshRateChoiceCard
import com.android.settings.henshin.compose.RefreshRateIndicatorCard
import com.android.settings.search.BaseSearchIndexProvider
import com.android.settings.spa.preference.ComposePreference
import com.android.settingslib.search.SearchIndexable

/** What the page of the refresh rate shows. */
class HenshinRefreshRateState(val rates: HenshinRefreshRates) {
    var choice by mutableIntStateOf(HenshinRefreshRates.AUTOMATIC)
    /** The rate of the screen at this moment. */
    var now by mutableIntStateOf(0)
        private set
    /** The last rates of the screen from the oldest to the newest. */
    var history by mutableStateOf(emptyList<Int>())
        private set
    var batterySaver by mutableStateOf(false)
    var indicator by mutableStateOf(false)
    var indicatorStyle by mutableIntStateOf(0)
    /** The pill of Live Notifications takes the place beside the clock. */
    var indicatorAtIcons by mutableStateOf(false)

    fun report(rate: Int) {
        if (rate == now) return
        now = rate
        history = (history + rate).takeLast(HISTORY)
    }

    private companion object {
        const val HISTORY = 8
    }
}

/** The refresh rate of the screen and its indicator in the status bar. */
@SearchIndexable
class HenshinRefreshRateFragment : DashboardFragment() {
    private val state by lazy {
        HenshinRefreshRateState(HenshinRefreshRates.of(requireContext()))
    }
    private val monitor by lazy { HenshinRefreshRateMonitor(this, state) }
    private val saverReceiver =
        object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = readSaver(context)
        }

    override fun getLogTag() = "HenshinRefreshRate"

    override fun getMetricsCategory() = SettingsEnums.DISPLAY

    override fun getPreferenceScreenResId() = R.xml.henshin_refresh_rate

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        super.onCreatePreferences(savedInstanceState, rootKey)
        val context = requireContext()
        requireNotNull(findPreference<ComposePreference>("henshin_refresh_rate_choice")).setContent {
            RefreshRateChoiceCard(state) { choice ->
                state.choice = choice
                HenshinRefreshRates.write(context, state.rates, choice)
            }
        }
        requireNotNull(findPreference<ComposePreference>(HenshinRefreshRates.KEY_INDICATOR))
            .setContent {
                RefreshRateIndicatorCard(
                    state,
                    onShow = {
                        state.indicator = it
                        put(HenshinRefreshRates.KEY_INDICATOR, if (it) 1 else 0)
                    },
                    onStyle = {
                        state.indicatorStyle = it
                        put(HenshinRefreshRates.KEY_INDICATOR_STYLE, it)
                    },
                )
            }
    }

    override fun onStart() {
        super.onStart()
        val context = requireContext()
        val resolver = context.contentResolver
        state.indicator = Settings.Secure.getInt(resolver, HenshinRefreshRates.KEY_INDICATOR, 0) != 0
        state.indicatorStyle =
            Settings.Secure.getInt(resolver, HenshinRefreshRates.KEY_INDICATOR_STYLE, 0)
        state.indicatorAtIcons =
            Settings.Secure.getInt(resolver, KEY_MAGIC_BAR_MODE, 0) == MAGIC_BAR_LIVE_NOTIFICATIONS &&
                Settings.Secure.getInt(resolver, KEY_PILL_IN_STATUS_BAR, 1) != 0
        readSaver(context)
        context.registerReceiver(
            saverReceiver,
            IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
            Context.RECEIVER_NOT_EXPORTED,
        )
        monitor.start()
    }

    override fun onStop() {
        monitor.stop()
        requireContext().unregisterReceiver(saverReceiver)
        super.onStop()
    }

    private fun readSaver(context: Context) {
        state.batterySaver =
            context.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true
    }

    private fun put(key: String, value: Int) {
        Settings.Secure.putInt(requireContext().contentResolver, key, value)
    }

    companion object {
        // The same as MagicBarSettings of SystemUI.
        private const val KEY_MAGIC_BAR_MODE = "henshin_magic_bar_mode"
        private const val KEY_PILL_IN_STATUS_BAR = "henshin_magic_bar_nb_statusbar"
        private const val MAGIC_BAR_LIVE_NOTIFICATIONS = 2

        @JvmField
        val SEARCH_INDEX_DATA_PROVIDER: BaseSearchIndexProvider =
            object : BaseSearchIndexProvider(R.xml.henshin_refresh_rate) {
                override fun isPageSearchEnabled(context: Context) =
                    HenshinPages.isEnabled(context) && HenshinRefreshRates.of(context).isAdjustable
            }
    }
}
