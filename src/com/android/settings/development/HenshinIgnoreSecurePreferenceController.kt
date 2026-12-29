/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.development

import android.content.Context
import android.provider.Settings
import androidx.preference.Preference
import androidx.preference.TwoStatePreference
import com.android.settings.core.PreferenceControllerMixin
import com.android.settingslib.development.DeveloperOptionsPreferenceController

/**
 * Developer options toggle for Settings.Secure.DISABLE_SECURE_WINDOWS.
 * Keeps the setting intact if Developer Options is disabled because the same
 * control is exposed in General > Buttons & Gestures.
 */
class HenshinIgnoreSecurePreferenceController(context: Context) :
    DeveloperOptionsPreferenceController(context),
    Preference.OnPreferenceChangeListener,
    PreferenceControllerMixin {

    override fun getPreferenceKey(): String = PREF_KEY

    override fun isAvailable(): Boolean = true

    override fun onPreferenceChange(preference: Preference, newValue: Any?): Boolean {
        val enabled = newValue as? Boolean ?: return false
        Settings.Secure.putInt(
            mContext.contentResolver,
            Settings.Secure.DISABLE_SECURE_WINDOWS,
            if (enabled) 1 else 0,
        )
        return true
    }

    override fun updateState(preference: Preference?) {
        val enabled =
            Settings.Secure.getInt(
                mContext.contentResolver,
                Settings.Secure.DISABLE_SECURE_WINDOWS,
                0,
            ) != 0
        (mPreference as? TwoStatePreference)?.isChecked = enabled
    }

    override fun onDeveloperOptionsSwitchDisabled() {
        // Intentionally preserve user preference controlled via Buttons & Gestures.
    }

    companion object {
        const val PREF_KEY = "henshin_ignore_secure_flags"
    }
}
