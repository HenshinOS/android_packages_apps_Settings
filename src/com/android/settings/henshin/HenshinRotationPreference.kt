/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.henshin

import android.app.settings.SettingsEnums
import android.content.Context
import android.provider.Settings
import android.util.AttributeSet
import android.view.View
import androidx.preference.Preference
import androidx.preference.PreferenceViewHolder
import com.android.internal.view.RotationPolicy
import com.android.settings.R
import com.android.settings.core.BasePreferenceController
import com.android.settings.display.DeviceStateAutoRotationHelper
import com.android.settings.henshin.compose.HenshinDropdown
import com.android.settings.henshin.compose.HenshinDropdownItem
import com.android.settings.overlay.FeatureFactory.Companion.featureFactory

/** Whether the screen turns with the phone, and how far, in one menu. */
class HenshinRotationPreference(context: Context, attrs: AttributeSet) :
    Preference(context, attrs), HenshinDropdownRow {
    private var row: View? = null
    // Quick Settings changes it as well.
    private val listener =
        object : RotationPolicy.RotationPolicyListener() {
            override fun onChange() = notifyChanged()
        }

    init {
        isPersistent = false
    }

    private val isLocked
        get() = RotationPolicy.isRotationLocked(context)

    /** The directions as [RotationPolicy] reads them. */
    private val directions: Int
        get() {
            val saved =
                Settings.System.getInt(
                    context.contentResolver,
                    Settings.System.ACCELEROMETER_ROTATION_ANGLES,
                    -1,
                )
            val allowsAll =
                context.resources.getBoolean(com.android.internal.R.bool.config_allowAllRotations)
            return if (saved >= 0) saved else if (allowsAll) ALL else NOT_UPSIDE_DOWN
        }

    override fun getSummary(): CharSequence =
        context.getString(
            when {
                isLocked -> R.string.henshin_rotation_off
                directions == NOT_UPSIDE_DOWN -> R.string.henshin_rotation_sides
                directions == ALL -> R.string.henshin_rotation_all
                else -> R.string.henshin_rotation_custom
            }
        )

    override fun onAttached() {
        super.onAttached()
        RotationPolicy.registerRotationPolicyListener(context, listener)
    }

    override fun onDetached() {
        RotationPolicy.unregisterRotationPolicyListener(context, listener)
        row = null
        super.onDetached()
    }

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        row = holder.itemView
    }

    override fun onClick() {
        val anchor = row?.takeIf { it.isAttachedToWindow } ?: return
        fun item(label: Int, isSelected: Boolean, onPick: () -> Unit) =
            HenshinDropdownItem(context.getString(label), isSelected, onPick = onPick)
        HenshinDropdown.show(
            anchor,
            listOf(
                item(R.string.henshin_rotation_off, isLocked) { lock(true) },
                item(R.string.henshin_rotation_sides, !isLocked && directions == NOT_UPSIDE_DOWN) {
                    turn(NOT_UPSIDE_DOWN)
                },
                item(R.string.henshin_rotation_all, !isLocked && directions == ALL) { turn(ALL) },
            ),
        )
    }

    private fun turn(directions: Int) {
        Settings.System.putInt(
            context.contentResolver,
            Settings.System.ACCELEROMETER_ROTATION_ANGLES,
            directions,
        )
        lock(false)
        notifyChanged()
    }

    private fun lock(isLocked: Boolean) {
        if (isLocked == this.isLocked) return
        featureFactory.metricsFeatureProvider.action(
            context,
            SettingsEnums.ACTION_ROTATION_LOCK,
            isLocked,
        )
        RotationPolicy.setRotationLock(context, isLocked, /* caller= */ "HenshinRotationPreference")
    }

    private companion object {
        // One bit for each of 0, 90, 180 and 270 degrees.
        const val NOT_UPSIDE_DOWN = 1 or 2 or 8
        const val ALL = 1 or 2 or 4 or 8
    }
}

/** Foldables have a page of their own for this. */
class HenshinRotationController(context: Context, key: String) :
    BasePreferenceController(context, key) {
    override fun getAvailabilityStatus() =
        if (
            RotationPolicy.isRotationSupported(mContext) &&
                !DeviceStateAutoRotationHelper.isDeviceStateRotationEnabled(mContext)
        ) {
            AVAILABLE
        } else {
            UNSUPPORTED_ON_DEVICE
        }
}
