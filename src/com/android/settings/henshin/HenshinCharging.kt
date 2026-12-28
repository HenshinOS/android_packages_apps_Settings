/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.henshin

import android.app.settings.SettingsEnums
import android.content.Context
import android.util.AttributeSet
import android.widget.Toast
import androidx.preference.Preference
import androidx.preference.PreferenceScreen
import androidx.preference.PreferenceViewHolder
import com.android.settings.R
import com.android.settings.core.BasePreferenceController
import com.android.settings.dashboard.DashboardFragment
import com.android.settings.deviceinfo.batteryinfo.BatteryHealthPreferenceController
import com.android.settingslib.Utils
import com.google.android.material.slider.Slider
import lineageos.health.HealthInterface

/** The charge limit of LineageOS charging control, as one value from 80 to 100 percent. */
class HenshinChargeLimit(context: Context) {

    private val health: HealthInterface? =
        if (HealthInterface.isChargingControlSupported(context)) HealthInterface.getInstance(context)
        else null

    /** Only devices with fine grained control can stop at a level instead of a time. */
    val isSupported: Boolean
        get() = health?.allowFineGrainedSettings() == true

    /** The level at which charging stops, or [NO_LIMIT]. */
    fun read(): Int {
        val health = health ?: return NO_LIMIT
        return if (health.enabled && health.mode == HealthInterface.MODE_LIMIT) health.limit
        else NO_LIMIT
    }

    /** Applies [limit] and returns whether the system took it over. */
    fun write(limit: Int): Boolean {
        val health = health ?: return false
        if (limit >= NO_LIMIT) {
            // A schedule chosen in the full charging control settings is not a limit; keep it.
            if (health.enabled && health.mode == HealthInterface.MODE_LIMIT) {
                health.setEnabled(false)
            }
        } else {
            health.setLimit(limit)
            health.setMode(HealthInterface.MODE_LIMIT)
            health.setEnabled(true)
        }
        return read() == limit
    }

    companion object {
        const val MIN = 80
        const val NO_LIMIT = 100
        const val STEP = 5
    }
}

/** Charging page: the charge limit, the schedule of charging control and the charging speed. */
class HenshinChargingFragment : DashboardFragment() {
    override fun getLogTag() = "HenshinCharging"

    override fun getMetricsCategory() = SettingsEnums.FUELGAUGE_POWER_USAGE_SUMMARY_V2

    override fun getPreferenceScreenResId() = R.xml.henshin_charging
}

/** Row on the Battery page; its value is the charge limit. */
class HenshinChargingEntryController(context: Context, key: String) :
    BasePreferenceController(context, key) {

    private val limit = HenshinChargeLimit(mContext)

    override fun getAvailabilityStatus(): Int =
        if (HealthInterface.isChargingControlSupported(mContext)) AVAILABLE
        else UNSUPPORTED_ON_DEVICE

    override fun getSummary(): CharSequence? =
        if (limit.isSupported) Utils.formatPercentage(limit.read()) else null
}

/** Row on the Battery page for the battery information; its value is the reported health. */
class HenshinBatteryHealthController(context: Context, key: String) :
    BasePreferenceController(context, key) {

    private val health = BatteryHealthPreferenceController(mContext, key)

    override fun getAvailabilityStatus() =
        if (com.android.settings.Utils.isBatteryPresent(mContext)) AVAILABLE
        else UNSUPPORTED_ON_DEVICE

    override fun updateState(preference: Preference) {
        val intent = com.android.settingslib.fuelgauge.BatteryUtils.getBatteryIntent(mContext)
        val maxUah = intent?.getIntExtra(android.os.BatteryManager.EXTRA_MAXIMUM_CAPACITY, -1) ?: -1
        val designUah = intent?.getIntExtra(android.os.BatteryManager.EXTRA_DESIGN_CAPACITY, -1) ?: -1
        val rawHealth =
            intent?.getIntExtra(
                android.os.BatteryManager.EXTRA_HEALTH,
                android.os.BatteryManager.BATTERY_HEALTH_UNKNOWN,
            ) ?: android.os.BatteryManager.BATTERY_HEALTH_UNKNOWN
        val maxMah = if (maxUah > 0) maxUah / 1_000 else -1
        val designMah = if (designUah > 0) designUah / 1_000 else -1
        val pct =
            if (maxMah > 0 && designMah > 0) ((maxMah * 100) / designMah).coerceIn(0, 100)
            else null
        val condition = HenshinBatteryHealthFragment.deriveCondition(pct, rawHealth)
        val known = condition != HenshinBatteryHealthFragment.Condition.UNKNOWN
        preference.title =
            mContext.getString(if (known) R.string.henshin_battery_health else R.string.battery_info)
        val label =
            when (condition) {
                HenshinBatteryHealthFragment.Condition.OPTIMAL ->
                    mContext.getString(R.string.henshin_bh_status_optimal)
                HenshinBatteryHealthFragment.Condition.GOOD ->
                    mContext.getString(R.string.henshin_bh_status_good)
                HenshinBatteryHealthFragment.Condition.SERVICE ->
                    mContext.getString(R.string.henshin_bh_status_service)
                HenshinBatteryHealthFragment.Condition.UNKNOWN -> null
            }
        preference.summary =
            when {
                pct != null && label != null ->
                    mContext.getString(
                        R.string.henshin_bh_entry_summary,
                        Utils.formatPercentage(pct),
                        label,
                    )
                label != null -> label
                else -> null
            }
    }
}

/** Slider with the five charge limits, labeled like a ruler. */
class HenshinChargeLimitPreference(context: Context, attrs: AttributeSet) : Preference(context, attrs) {

    var limit: Int = HenshinChargeLimit.NO_LIMIT
        set(value) {
            if (field == value) return
            field = value
            notifyChanged()
        }

    var onLimitChosen: ((Int) -> Unit)? = null

    private val touchListener =
        object : Slider.OnSliderTouchListener {
            override fun onStartTrackingTouch(slider: Slider) = Unit

            override fun onStopTrackingTouch(slider: Slider) = choose(slider.value.toInt())
        }

    init {
        layoutResource = R.layout.henshin_charge_limit
        isSelectable = false
    }

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        val slider = holder.findViewById(R.id.henshin_charge_limit_slider) as Slider
        slider.clearOnChangeListeners()
        slider.clearOnSliderTouchListeners()
        slider.valueFrom = HenshinChargeLimit.MIN.toFloat()
        slider.valueTo = HenshinChargeLimit.NO_LIMIT.toFloat()
        slider.stepSize = HenshinChargeLimit.STEP.toFloat()
        slider.value = nearestStep(limit)
        slider.setLabelFormatter { Utils.formatPercentage(it.toInt()) }
        slider.isEnabled = isEnabled
        slider.addOnSliderTouchListener(touchListener)
        // Key and accessibility actions change the value without a touch.
        slider.addOnChangeListener { view, value, fromUser ->
            if (fromUser && !view.isPressed) choose(value.toInt())
        }
    }

    private fun choose(value: Int) {
        if (value == limit) return
        onLimitChosen?.invoke(value)
    }

    /** Charging control also accepts limits between the steps, or below them. */
    private fun nearestStep(value: Int): Float {
        val range = HenshinChargeLimit.MIN..HenshinChargeLimit.NO_LIMIT
        return range
            .step(HenshinChargeLimit.STEP)
            .minBy { kotlin.math.abs(it - value) }
            .toFloat()
    }
}

/** Keeps the slider and the note below it on what charging control reports. */
class HenshinChargeLimitController(context: Context, key: String) :
    BasePreferenceController(context, key) {

    private val limit = HenshinChargeLimit(mContext)
    private var preference: HenshinChargeLimitPreference? = null
    private var note: Preference? = null

    override fun getAvailabilityStatus() =
        if (limit.isSupported) AVAILABLE else UNSUPPORTED_ON_DEVICE

    override fun displayPreference(screen: PreferenceScreen) {
        super.displayPreference(screen)
        preference =
            screen.findPreference<HenshinChargeLimitPreference>(preferenceKey)?.apply {
                onLimitChosen = ::apply
            }
        note = screen.findPreference("henshin_charge_limit_note")
        note?.isVisible = limit.isSupported
    }

    override fun updateState(preference: Preference) {
        super.updateState(preference)
        show()
    }

    private fun apply(value: Int) {
        if (!limit.write(value)) {
            Toast.makeText(mContext, R.string.henshin_charge_limit_failed, Toast.LENGTH_SHORT).show()
        }
        show()
    }

    private fun show() {
        val current = limit.read()
        preference?.limit = current
        note?.title =
            if (current == HenshinChargeLimit.NO_LIMIT) mContext.getString(R.string.henshin_charge_limit_off)
            else
                mContext.getString(
                    R.string.henshin_charge_limit_on,
                    Utils.formatPercentage(current),
                )
    }
}
