/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.henshin

import android.app.admin.DevicePolicyManager
import android.app.settings.SettingsEnums
import android.content.Context
import android.content.res.Resources
import android.os.UserHandle
import android.provider.Settings
import android.util.AttributeSet
import android.view.View
import androidx.preference.PreferenceViewHolder
import com.android.settings.R
import com.android.settings.core.SubSettingLauncher
import com.android.settings.display.ScreenTimeoutSettings
import com.android.settings.display.isAdaptiveSleepSupported
import com.android.settings.henshin.compose.HenshinDropdown
import com.android.settings.henshin.compose.HenshinDropdownItem
import com.android.settings.overlay.FeatureFactory.Companion.featureFactory
import com.android.settings.wifi.dpp.WifiDppUtils
import com.android.settingslib.RestrictedLockUtilsInternal
import com.android.settingslib.RestrictedPreference

/**
 * The screen timeout with its choices in a menu. It has the rules of [ScreenTimeoutSettings]: an
 * admin or the device may limit the time, and a longer time needs the screen lock.
 */
class HenshinTimeoutPreference(context: Context, attrs: AttributeSet) :
    RestrictedPreference(context, attrs), HenshinDropdownRow {
    private val entries = context.resources.getTextArray(R.array.screen_timeout_entries)
    private val values =
        context.resources.getStringArray(R.array.screen_timeout_values).map { it.toLong() }
    private var row: View? = null
    private var isConfirmed = false

    private val current: Long
        get() =
            Settings.System.getLong(
                context.contentResolver,
                Settings.System.SCREEN_OFF_TIMEOUT,
                ScreenTimeoutSettings.FALLBACK_SCREEN_TIMEOUT_VALUE.toLong(),
            )

    override fun getSummary(): CharSequence? {
        val time = if (isDisabledByAdmin) null else entries.getOrNull(values.indexOf(current))
        return time ?: super.getSummary()
    }

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        row = holder.itemView
    }

    override fun onClick() {
        val anchor = row?.takeIf { it.isAttachedToWindow } ?: return
        val longest = longestAllowed()
        val selected = current
        val choices =
            values.zip(entries).filter { (value, _) -> value <= longest }.map { (value, label) ->
                HenshinDropdownItem(label.toString(), isSelected = value == selected) {
                    pick(value)
                }
            }
        // The page keeps what a menu has no room for.
        val more =
            if (context.isAdaptiveSleepSupported()) {
                listOf(
                    HenshinDropdownItem(
                        context.getString(R.string.adaptive_sleep_title),
                        opensPage = true,
                        onPick = ::openPage,
                    )
                )
            } else {
                emptyList()
            }
        HenshinDropdown.show(anchor, choices + more)
    }

    private fun pick(value: Long) {
        if (value == current) return
        if (value > current && !isConfirmed) {
            WifiDppUtils.showLockScreen(context) {
                isConfirmed = true
                save(value)
            }
        } else {
            save(value)
        }
    }

    private fun save(value: Long) {
        featureFactory.metricsFeatureProvider.action(
            context,
            SettingsEnums.ACTION_SCREEN_TIMEOUT_CHANGED,
            value.toInt(),
        )
        Settings.System.putLong(
            context.contentResolver,
            Settings.System.SCREEN_OFF_TIMEOUT,
            value,
        )
        notifyChanged()
    }

    override fun onDetached() {
        super.onDetached()
        row = null
        isConfirmed = false
    }

    private fun longestAllowed(): Long {
        // The value is empty on a device without a limit.
        val device =
            try {
                context.resources.getInteger(R.integer.config_max_screen_timeout).toLong()
            } catch (_: Resources.NotFoundException) {
                Long.MAX_VALUE
            }
        if (RestrictedLockUtilsInternal.checkIfMaximumTimeToLockIsSet(context) == null) return device
        val admin =
            context
                .getSystemService(DevicePolicyManager::class.java)
                ?.getMaximumTimeToLock(null, UserHandle.myUserId()) ?: Long.MAX_VALUE
        return minOf(device, admin)
    }

    private fun openPage() {
        SubSettingLauncher(context)
            .setDestination(ScreenTimeoutSettings::class.java.name)
            .setTitleRes(R.string.screen_timeout)
            .setSourceMetricsCategory(SettingsEnums.DISPLAY)
            .launch()
    }
}
