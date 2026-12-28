/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.henshin

import android.content.Context
import android.util.AttributeSet
import android.widget.ImageView
import android.widget.TextView
import androidx.preference.Preference
import androidx.preference.PreferenceViewHolder
import com.android.settings.R

/** A non-clickable iOS-style page header with a tile icon, title, and description. */
open class HenshinPageHeaderPreference
@JvmOverloads
constructor(context: Context, attrs: AttributeSet? = null) : Preference(context, attrs) {

    protected open val tintedTile = true

    init {
        layoutResource = R.layout.henshin_page_header_preference
        setViewId(R.id.henshin_page_header)
        isSelectable = false
        isIconSpaceReserved = true
    }

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        // AndroidX greys the title of a preference that is not selectable. A page header is
        // the page's name, as on iOS, not a row that cannot be tapped.
        (holder.findViewById(android.R.id.title) as? TextView)?.setTextColor(
            context.getColorStateList(R.color.henshin_label)
        )
        if (tintedTile) {
            (holder.findViewById(android.R.id.icon) as? ImageView)?.let { HenshinIcon.bind(it, this) }
        }
    }
}

/**
 * A start-aligned header at the top of a card, followed by the rows it describes (for example the
 * Wi-Fi switch). The group adapter gives it the top of the card background.
 */
class HenshinCardHeaderPreference
@JvmOverloads
constructor(context: Context, attrs: AttributeSet? = null) :
    HenshinPageHeaderPreference(context, attrs) {

    init {
        layoutResource = R.layout.henshin_page_header_start
    }
}

/** A page header that keeps the colors of its brand mark. */
class HenshinLogoHeaderPreference
@JvmOverloads
constructor(context: Context, attrs: AttributeSet? = null) :
    HenshinPageHeaderPreference(context, attrs) {

    override val tintedTile = false

    init {
        layoutResource = R.layout.henshin_page_header_logo
    }
}
