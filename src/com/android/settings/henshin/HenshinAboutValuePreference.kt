/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.henshin

import android.content.Context
import android.os.Build
import android.util.AttributeSet
import android.widget.TextView
import androidx.preference.Preference
import androidx.preference.PreferenceViewHolder
import com.android.settings.R

/** Keep the value column visible even when a device identifier is unavailable. */
class HenshinAboutValuePreference(context: Context, attrs: AttributeSet) : Preference(context, attrs) {
    init {
        layoutResource = R.layout.henshin_about_value
        isSingleLineTitle = false
    }

    override fun getSummary(): CharSequence =
        super.getSummary()?.takeUnless { it.isBlank() || it == Build.UNKNOWN }
            ?: context.getString(R.string.henshin_empty_value)

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        // AndroidX greys the title of a row that only shows a value, as if it were disabled.
        if (isEnabled) {
            (holder.findViewById(android.R.id.title) as? TextView)?.setTextColor(
                context.getColor(R.color.henshin_label)
            )
        }
    }
}
