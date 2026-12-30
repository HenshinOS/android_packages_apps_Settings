/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.henshin

import android.content.Context
import android.text.Spanned
import android.text.method.PasswordTransformationMethod
import android.text.style.ClickableSpan
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.preference.DialogPreference
import androidx.preference.Preference
import androidx.preference.PreferenceViewHolder
import com.android.settings.R
import com.android.settingslib.widget.TopIntroPreference

/** Marks rows that open details through onClick or a preference controller. */
interface HenshinDetailRow

/** A row that opens a menu of choices beside it instead of a page. */
interface HenshinDropdownRow : HenshinDetailRow

/** A row with a [value] of its own at the end, next to an optional summary below the title. */
open class HenshinValuePreference
@JvmOverloads
constructor(context: Context, attrs: AttributeSet? = null) : Preference(context, attrs) {

    var value: CharSequence? = null
        set(newValue) {
            if (field?.toString() == newValue?.toString()) return
            field = newValue
            notifyChanged()
        }
}

/**
 * Completes the expressive rows of SettingsLib after they are bound: a chevron on rows that open
 * something, and a short summary as the value at the end of the row.
 *
 * Everything is set on every bind because RecyclerView reuses the views.
 */
object HenshinRowBinder {

    // Card margin and card padding on both sides.
    private const val HORIZONTAL_INSET_DP = 64
    private const val ICON_SPACE_DP = 56
    private const val CHEVRON_SPACE_DP = 20
    private const val TEXT_GAP_DP = 12
    private const val INTRO_TEXT_SP = 15f
    private const val ROW_HEIGHT = "henshin_row_height"
    private const val TALL_ROW_PADDING_DP = 8

    @JvmStatic
    fun bind(holder: PreferenceViewHolder, preference: Preference) {
        val summary = holder.findViewById(android.R.id.summary) as? TextView
        val title = holder.findViewById(android.R.id.title) as? TextView
        if (preference is TopIntroPreference) {
            title?.setTextColor(title.context.getColor(R.color.henshin_detail))
            title?.textSize = INTRO_TEXT_SP
            return
        }
        (holder.findViewById(android.R.id.icon) as? ImageView)?.let {
            HenshinIcon.bindRow(it, preference)
        }
        val valueView = holder.findViewById(R.id.henshin_row_value) as? TextView ?: return
        val chevron = holder.findViewById(R.id.henshin_row_chevron) ?: return

        val hasControl = hasControl(holder)
        val showChevron = !hasControl && opensSomething(preference)
        chevron.isVisible = showChevron
        (chevron as? ImageView)?.setImageResource(
            if (preference is HenshinDropdownRow) R.drawable.henshin_up_down
            else R.drawable.henshin_chevron
        )
        // A page may ask for taller rows with an extra in dp.
        preference.peekExtras()?.getInt(ROW_HEIGHT, 0)?.takeIf { it > 0 }?.let {
            val density = holder.itemView.resources.displayMetrics.density
            holder.itemView.minimumHeight = (it * density).toInt()
            val padding = (TALL_ROW_PADDING_DP * density).toInt()
            (title?.parent as? View)?.updatePadding(top = padding, bottom = padding)
        }

        val ownValue = (preference as? HenshinValuePreference)?.value
        val text = summary?.text
        val moveSummary =
            ownValue == null &&
                !hasControl &&
                title != null &&
                summary != null &&
                summary.isVisible &&
                // Only the original summary view applies the password transformation.
                summary.transformationMethod !is PasswordTransformationMethod &&
                !hasLinks(text) &&
                HenshinRowValue.fitsAtEnd(
                    text,
                    title.paint.measureText(title.text.toString()),
                    valueView.paint.measureText(text.toString()),
                    availableWidth(holder, showChevron),
                    if (preference is HenshinDropdownRow) HenshinRowValue.MAX_CHOICE_FRACTION
                    else HenshinRowValue.MAX_FRACTION,
                )
        if (moveSummary) summary?.visibility = View.GONE
        valueView.text = ownValue ?: if (moveSummary) text else null
        valueView.isVisible = !valueView.text.isNullOrEmpty()
        valueView.alpha = title?.alpha ?: 1f
    }

    /** A switch, a button or a second target already occupies the end of the row. */
    private fun hasControl(holder: PreferenceViewHolder): Boolean {
        val divider =
            holder.findViewById(
                com.android.settingslib.widget.preference.twotarget.R.id.two_target_divider
            )
        if (divider?.isVisible == true) return true
        val widget = holder.findViewById(android.R.id.widget_frame) as? ViewGroup ?: return false
        return widget.isVisible && widget.childCount > 0
    }

    /**
     * Rows handled by a controller in `handlePreferenceTreeClick` cannot be told apart from plain
     * values, so they keep the look without a chevron rather than promise a page.
     */
    private fun opensSomething(preference: Preference): Boolean =
        preference.isSelectable &&
            (preference.fragment != null ||
                preference.intent != null ||
                preference is HenshinDetailRow ||
                preference is DialogPreference ||
                preference.onPreferenceClickListener != null)

    private fun hasLinks(text: CharSequence?): Boolean =
        text is Spanned && text.getSpans(0, text.length, ClickableSpan::class.java).isNotEmpty()

    private fun availableWidth(holder: PreferenceViewHolder, chevron: Boolean): Float {
        val metrics = holder.itemView.resources.displayMetrics
        val iconFrame =
            holder.findViewById(androidx.preference.R.id.icon_frame)
                ?: holder.findViewById(android.R.id.icon_frame)
        var used = HORIZONTAL_INSET_DP + TEXT_GAP_DP
        if (iconFrame?.isVisible == true) used += ICON_SPACE_DP
        if (chevron) used += CHEVRON_SPACE_DP
        val width = holder.itemView.width.takeIf { it > 0 } ?: metrics.widthPixels
        return width - used * metrics.density
    }
}
