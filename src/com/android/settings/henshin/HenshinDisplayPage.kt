/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.henshin

import android.content.Context
import android.database.ContentObserver
import android.hardware.display.NightDisplayListener
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.os.UserManager
import android.provider.Settings
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.android.settings.R
import com.android.settings.core.SubSettingLauncher
import com.android.settings.core.TogglePreferenceController
import com.android.settings.dashboard.DashboardFragment
import com.android.settings.display.AmbientDisplayAlwaysOnPreferenceScreenController
import com.android.settings.display.AmbientPreferenceFragment
import com.android.settings.display.AutoBrightnessPreferenceController
import com.android.settings.display.BrightnessLevelPreference
import com.android.settings.display.ColorModePreferenceController
import com.android.settings.display.NightDisplayPreferenceController
import com.android.settings.display.NightDisplaySettings
import com.android.settings.henshin.compose.DisplayDashboard
import com.android.settings.spa.preference.ComposePreference
import com.android.settingslib.RestrictedLockUtils
import com.android.settingslib.RestrictedLockUtilsInternal
import com.android.settingslib.datastore.HandlerExecutor
import com.android.settingslib.datastore.KeyedObserver

/** A tile of the Display page. [checked] is null when it only opens a page. */
data class HenshinDisplayTile(
    @DrawableRes val icon: Int,
    @StringRes val title: Int,
    val checked: Boolean?,
    val status: String?,
    val onToggle: () -> Unit,
    val onOpen: (() -> Unit)?,
)

/** What the top of the Display page shows. */
class HenshinDisplayState {
    var brightness by mutableIntStateOf(0)
    var brightnessEnabled by mutableStateOf(true)
    var tiles by mutableStateOf(emptyList<HenshinDisplayTile>())
    /** Changes when the cards have to read their look again. */
    var look by mutableIntStateOf(0)
}

/**
 * The refresh rate, the brightness and the tiles at the top of the Display page. The switches go
 * through the controllers of the Android rows, so both pages keep the same rules.
 */
class HenshinDisplayPage(private val fragment: DashboardFragment) : DefaultLifecycleObserver {
    private val context: Context = fragment.requireContext()
    private val state = HenshinDisplayState()
    private val refresh = HenshinRefreshRateState(HenshinRefreshRates.of(context))

    private val adaptive = AutoBrightnessPreferenceController(context, "auto_brightness_entry")
    private val night = NightDisplayPreferenceController(context, "night_display")
    private val alwaysOn =
        AmbientDisplayAlwaysOnPreferenceScreenController(
            context,
            "ambient_display_always_on_screen",
        )
    private val colors = ColorModePreferenceController(context, "color_mode")

    private val brightness = BrightnessLevelPreference().storage(context)
    private val brightnessObserver = KeyedObserver<String> { _, _ -> readBrightness() }
    private val nightListener = NightDisplayListener(context)
    private val monitor = HenshinRefreshRateMonitor(fragment, refresh)
    private val observer =
        object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean, uri: Uri?) = readTiles()
        }

    init {
        fragment
            .findPreference<ComposePreference>(KEY_DASHBOARD)
            ?.setContent {
                DisplayDashboard(
                    state = state,
                    refresh = refresh,
                    onBrightness = {
                        state.brightness = it
                        brightness.setInt(BrightnessLevelPreference.KEY, it)
                    },
                    onBrightnessBlocked = { explain(UserManager.DISALLOW_CONFIG_BRIGHTNESS) },
                    onRefresh = {
                        open(HenshinRefreshRateFragment::class.java.name, R.string.henshin_refresh_rate)
                    },
                )
            }
        fragment.lifecycle.addObserver(this)
    }

    override fun onStart(owner: LifecycleOwner) {
        brightness.addObserver(
            BrightnessLevelPreference.KEY,
            brightnessObserver,
            HandlerExecutor.main,
        )
        nightListener.setCallback(
            object : NightDisplayListener.Callback {
                override fun onActivated(activated: Boolean) = readTiles()
            }
        )
        val resolver = context.contentResolver
        for (uri in
            listOf(
                Settings.System.getUriFor(Settings.System.SCREEN_BRIGHTNESS_MODE),
                Settings.System.getUriFor(Settings.System.DISPLAY_COLOR_MODE),
                Settings.Secure.getUriFor(Settings.Secure.DOZE_ALWAYS_ON),
            )) {
            resolver.registerContentObserver(uri, false, observer)
        }
        if (refresh.rates.isAdjustable) monitor.start()
    }

    override fun onResume(owner: LifecycleOwner) {
        state.look++
        readBrightness()
        readTiles()
    }

    override fun onStop(owner: LifecycleOwner) {
        monitor.stop()
        context.contentResolver.unregisterContentObserver(observer)
        nightListener.setCallback(null)
        brightness.removeObserver(BrightnessLevelPreference.KEY, brightnessObserver)
    }

    private fun readBrightness() {
        state.brightness = brightness.getInt(BrightnessLevelPreference.KEY) ?: 0
        state.brightnessEnabled = !isBlocked(UserManager.DISALLOW_CONFIG_BRIGHTNESS)
    }

    private fun readTiles() {
        state.tiles = buildList {
            if (adaptive.isAvailable) {
                add(
                    toggle(
                        R.drawable.henshin_glyph_display,
                        R.string.auto_brightness_title,
                        adaptive,
                        UserManager.DISALLOW_CONFIG_BRIGHTNESS,
                        page = null,
                    )
                )
            }
            if (night.isAvailable) {
                add(
                    toggle(
                        R.drawable.henshin_glyph_moon,
                        R.string.night_display_title,
                        night,
                        restriction = null,
                        page = NightDisplaySettings::class.java.name,
                    )
                )
            }
            if (colors.isAvailable || HenshinScreenColorFragment.canTune(context)) {
                val open = {
                    open(
                        HenshinScreenColorFragment::class.java.name,
                        R.string.henshin_display_colors,
                    )
                }
                add(
                    HenshinDisplayTile(
                        icon = R.drawable.henshin_glyph_droplet,
                        title = R.string.henshin_display_colors,
                        checked = null,
                        status = if (colors.isAvailable) colors.summary?.toString() else null,
                        onToggle = open,
                        onOpen = open,
                    )
                )
            }
            if (alwaysOn.isAvailable) {
                add(
                    toggle(
                        R.drawable.henshin_glyph_time,
                        R.string.doze_always_on_title2,
                        alwaysOn,
                        UserManager.DISALLOW_AMBIENT_DISPLAY,
                        page = AmbientPreferenceFragment::class.java.name,
                    )
                )
            }
        }
    }

    private fun toggle(
        @DrawableRes icon: Int,
        @StringRes title: Int,
        controller: TogglePreferenceController,
        restriction: String?,
        page: String?,
    ) =
        HenshinDisplayTile(
            icon = icon,
            title = title,
            checked = controller.isChecked,
            status = null,
            onToggle = {
                if (restriction != null && isBlocked(restriction)) {
                    explain(restriction)
                } else {
                    controller.setChecked(!controller.isChecked)
                    readTiles()
                }
            },
            onOpen = page?.let { { open(it, title) } },
        )

    private fun isBlocked(restriction: String): Boolean =
        UserManager.get(context).hasUserRestriction(restriction)

    /** Tells which admin does not allow the change. A restriction of the system has none. */
    private fun explain(restriction: String) {
        RestrictedLockUtilsInternal.checkIfRestrictionEnforced(
                context,
                restriction,
                UserHandle.myUserId(),
            )
            ?.let { RestrictedLockUtils.sendShowAdminSupportDetailsIntent(context, it) }
    }

    private fun open(destination: String, @StringRes title: Int) {
        SubSettingLauncher(context)
            .setDestination(destination)
            .setTitleRes(title)
            .setSourceMetricsCategory(fragment.metricsCategory)
            .launch()
    }

    private companion object {
        const val KEY_DASHBOARD = "henshin_display_dashboard"
    }
}
