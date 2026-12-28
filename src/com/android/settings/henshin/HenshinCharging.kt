/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.henshin

import android.app.TimePickerDialog
import android.app.settings.SettingsEnums
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.icu.text.MeasureFormat
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import android.net.Uri
import android.os.BatteryManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.format.DateFormat
import android.util.AttributeSet
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.preference.Preference
import androidx.preference.PreferenceScreen
import androidx.preference.PreferenceViewHolder
import com.android.settings.R
import com.android.settings.core.BasePreferenceController
import com.android.settings.core.InstrumentedFragment
import com.android.settingslib.Utils
import com.google.android.material.slider.Slider
import java.util.Locale
import kotlin.math.abs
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

/**
 * Unified native Charging screen backed directly by [HealthInterface] with zero LineageParts
 * duplication. Links cards live to [HenshinGlassFragment.readStyle] and shows real-time telemetry.
 */
class HenshinChargingFragment : InstrumentedFragment() {

    private lateinit var telemetryCard: LinearLayout
    private lateinit var controlCard: LinearLayout
    private lateinit var speedCard: LinearLayout

    private lateinit var levelView: TextView
    private lateinit var sourceView: TextView
    private lateinit var statusPill: TextView
    private lateinit var powerView: TextView
    private lateinit var currentView: TextView
    private lateinit var voltageView: TextView
    private lateinit var tempView: TextView

    private lateinit var modeOff: TextView
    private lateinit var modeLimit: TextView
    private lateinit var modeAuto: TextView
    private lateinit var modeSchedule: TextView
    private lateinit var modeDesc: TextView

    private lateinit var limitSection: View
    private lateinit var limitReadout: TextView
    private lateinit var limitSlider: Slider
    private lateinit var preset80: TextView
    private lateinit var preset85: TextView
    private lateinit var preset90: TextView
    private lateinit var preset95: TextView

    private lateinit var timeSection: View
    private lateinit var startTimeRow: View
    private lateinit var startTimeValue: TextView
    private lateinit var targetTimeRow: View
    private lateinit var targetTimeValue: TextView

    private lateinit var speedTrack: LinearLayout

    private var health: HealthInterface? = null
    private var glassObserver: ContentObserver? = null
    private var receiverRegistered = false
    private var lastBatteryIntent: Intent? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    private val batteryReceiver =
        object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                lastBatteryIntent = intent
                if (isAdded) renderTelemetry(intent)
            }
        }

    private val telemetryTicker =
        object : Runnable {
            override fun run() {
                if (isAdded) {
                    lastBatteryIntent?.let { renderTelemetry(it) }
                    mainHandler.postDelayed(this, TELEMETRY_INTERVAL_MS)
                }
            }
        }

    override fun getMetricsCategory(): Int = SettingsEnums.FUELGAUGE_POWER_USAGE_SUMMARY_V2

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View = inflater.inflate(R.layout.henshin_charging_unified, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        activity?.title = getString(R.string.henshin_charging_title)

        telemetryCard = view.findViewById(R.id.chg_telemetry_card)
        controlCard = view.findViewById(R.id.chg_control_card)
        speedCard = view.findViewById(R.id.chg_speed_card)

        levelView = view.findViewById(R.id.chg_level_value)
        sourceView = view.findViewById(R.id.chg_source_label)
        statusPill = view.findViewById(R.id.chg_status_pill)
        powerView = view.findViewById(R.id.chg_power_value)
        currentView = view.findViewById(R.id.chg_current_value)
        voltageView = view.findViewById(R.id.chg_voltage_value)
        tempView = view.findViewById(R.id.chg_temp_value)

        modeOff = view.findViewById(R.id.chg_mode_off)
        modeLimit = view.findViewById(R.id.chg_mode_limit)
        modeAuto = view.findViewById(R.id.chg_mode_auto)
        modeSchedule = view.findViewById(R.id.chg_mode_schedule)
        modeDesc = view.findViewById(R.id.chg_mode_desc)

        limitSection = view.findViewById(R.id.chg_limit_section)
        limitReadout = view.findViewById(R.id.chg_limit_readout)
        limitSlider = view.findViewById(R.id.chg_limit_slider)
        preset80 = view.findViewById(R.id.chg_preset_80)
        preset85 = view.findViewById(R.id.chg_preset_85)
        preset90 = view.findViewById(R.id.chg_preset_90)
        preset95 = view.findViewById(R.id.chg_preset_95)

        timeSection = view.findViewById(R.id.chg_time_section)
        startTimeRow = view.findViewById(R.id.chg_start_time_row)
        startTimeValue = view.findViewById(R.id.chg_start_time_value)
        targetTimeRow = view.findViewById(R.id.chg_target_time_row)
        targetTimeValue = view.findViewById(R.id.chg_target_time_value)

        speedTrack = view.findViewById(R.id.chg_speed_track)

        val ctx = requireContext()
        health = runCatching { HealthInterface.getInstance(ctx) }.getOrNull()

        applyLinkedGlassCards()
        val observer =
            object : ContentObserver(mainHandler) {
                override fun onChange(selfChange: Boolean, uri: Uri?) {
                    if (isAdded) applyLinkedGlassCards()
                }
            }
        glassObserver = observer
        ctx.contentResolver.registerContentObserver(
            Settings.Secure.getUriFor(GlassStyle.KEY),
            false,
            observer,
        )

        setupControlListeners()
        renderControlState()
        renderSpeedCard()

        com.android.settingslib.fuelgauge.BatteryUtils.getBatteryIntent(ctx)?.let {
            lastBatteryIntent = it
            renderTelemetry(it)
        }
    }

    override fun onStart() {
        super.onStart()
        if (!receiverRegistered) {
            requireContext()
                .registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            receiverRegistered = true
        }
        mainHandler.removeCallbacks(telemetryTicker)
        mainHandler.postDelayed(telemetryTicker, TELEMETRY_INTERVAL_MS)
    }

    override fun onStop() {
        mainHandler.removeCallbacks(telemetryTicker)
        if (receiverRegistered) {
            requireContext().unregisterReceiver(batteryReceiver)
            receiverRegistered = false
        }
        super.onStop()
    }

    override fun onDestroyView() {
        glassObserver?.let { context?.contentResolver?.unregisterContentObserver(it) }
        glassObserver = null
        super.onDestroyView()
    }

    private fun setupControlListeners() {
        modeOff.setOnClickListener { applyMode(HealthInterface.MODE_NONE) }
        modeLimit.setOnClickListener { applyMode(HealthInterface.MODE_LIMIT) }
        modeAuto.setOnClickListener { applyMode(HealthInterface.MODE_AUTO) }
        modeSchedule.setOnClickListener { applyMode(HealthInterface.MODE_MANUAL) }

        limitSlider.valueFrom = HenshinChargeLimit.MIN.toFloat()
        limitSlider.valueTo = HenshinChargeLimit.NO_LIMIT.toFloat()
        limitSlider.stepSize = HenshinChargeLimit.STEP.toFloat()
        limitSlider.setLabelFormatter { Utils.formatPercentage(it.toInt()) }
        limitSlider.addOnChangeListener { _, value, fromUser ->
            if (fromUser) {
                limitReadout.text = Utils.formatPercentage(value.toInt())
                updatePresetChips(value.toInt())
            }
        }
        limitSlider.addOnSliderTouchListener(
            object : Slider.OnSliderTouchListener {
                override fun onStartTrackingTouch(slider: Slider) = Unit

                override fun onStopTrackingTouch(slider: Slider) {
                    applyLimit(slider.value.toInt())
                }
            }
        )

        listOf(preset80 to 80, preset85 to 85, preset90 to 90, preset95 to 95).forEach { (view, pct) ->
            view.setOnClickListener { applyLimit(pct) }
        }

        startTimeRow.setOnClickListener { openTimePicker(isStart = true) }
        targetTimeRow.setOnClickListener { openTimePicker(isStart = false) }
    }

    private fun applyMode(mode: Int) {
        val h = health ?: return
        val ok =
            if (mode == HealthInterface.MODE_NONE) {
                h.setEnabled(false)
            } else {
                if (mode == HealthInterface.MODE_LIMIT && h.limit >= HenshinChargeLimit.NO_LIMIT) {
                    h.setLimit(80)
                }
                h.setMode(mode) && h.setEnabled(true)
            }
        if (!ok) {
            Toast.makeText(requireContext(), R.string.henshin_chg_mode_failed, Toast.LENGTH_SHORT).show()
        }
        renderControlState()
    }

    private fun applyLimit(value: Int) {
        val h = health ?: return
        val ok =
            if (value >= HenshinChargeLimit.NO_LIMIT) {
                h.setEnabled(false)
            } else {
                h.setLimit(value) && h.setMode(HealthInterface.MODE_LIMIT) && h.setEnabled(true)
            }
        if (!ok) {
            Toast.makeText(requireContext(), R.string.henshin_charge_limit_failed, Toast.LENGTH_SHORT)
                .show()
        }
        renderControlState()
    }

    private fun openTimePicker(isStart: Boolean) {
        val ctx = context ?: return
        val h = health ?: return
        val currentSec = (if (isStart) h.startTime else h.targetTime).coerceIn(0, 86_399)
        val curHour = currentSec / 3600
        val curMin = (currentSec % 3600) / 60
        val is24h = DateFormat.is24HourFormat(ctx)
        TimePickerDialog(
                ctx,
                { _, hour, minute ->
                    val sec = hour * 3600 + minute * 60
                    val ok = if (isStart) h.setStartTime(sec) else h.setTargetTime(sec)
                    if (!ok) {
                        Toast.makeText(ctx, R.string.henshin_chg_mode_failed, Toast.LENGTH_SHORT)
                            .show()
                    }
                    renderControlState()
                },
                curHour,
                curMin,
                is24h,
            )
            .show()
    }

    private fun renderControlState() {
        val ctx = context ?: return
        val h = health
        if (h == null || !h.isChargingControlSupported) {
            controlCard.visibility = View.GONE
            return
        }
        controlCard.visibility = View.VISIBLE

        val fineGrained = h.allowFineGrainedSettings()
        modeLimit.visibility = if (fineGrained) View.VISIBLE else View.GONE

        val activeMode = if (!h.enabled) HealthInterface.MODE_NONE else h.mode
        val activeText = ContextCompat.getColor(ctx, R.color.henshin_aurora_pill_text_active)
        val inactiveText = ContextCompat.getColor(ctx, R.color.henshin_detail)

        val tabs =
            listOf(
                modeOff to HealthInterface.MODE_NONE,
                modeLimit to HealthInterface.MODE_LIMIT,
                modeAuto to HealthInterface.MODE_AUTO,
                modeSchedule to HealthInterface.MODE_MANUAL,
            )
        for ((tab, mode) in tabs) {
            if (mode == activeMode) {
                tab.setBackgroundResource(R.drawable.henshin_aurora_pill_active)
                tab.setTextColor(activeText)
            } else {
                tab.background = null
                tab.setTextColor(inactiveText)
            }
        }

        when (activeMode) {
            HealthInterface.MODE_LIMIT -> {
                modeDesc.text = getString(R.string.henshin_chg_desc_limit)
                limitSection.visibility = View.VISIBLE
                timeSection.visibility = View.GONE
                val currentLimit = h.limit.coerceIn(HenshinChargeLimit.MIN, HenshinChargeLimit.NO_LIMIT)
                val snapped = nearestStep(currentLimit)
                limitSlider.value = snapped.toFloat()
                limitReadout.text = Utils.formatPercentage(snapped)
                updatePresetChips(snapped)
            }
            HealthInterface.MODE_AUTO -> {
                modeDesc.text = getString(R.string.henshin_chg_desc_auto)
                limitSection.visibility = View.GONE
                timeSection.visibility = View.VISIBLE
                startTimeRow.visibility = View.GONE
                targetTimeRow.visibility = View.VISIBLE
                targetTimeValue.text = formatSecondOfDay(ctx, h.targetTime)
            }
            HealthInterface.MODE_MANUAL -> {
                modeDesc.text = getString(R.string.henshin_chg_desc_schedule)
                limitSection.visibility = View.GONE
                timeSection.visibility = View.VISIBLE
                startTimeRow.visibility = View.VISIBLE
                targetTimeRow.visibility = View.VISIBLE
                startTimeValue.text = formatSecondOfDay(ctx, h.startTime)
                targetTimeValue.text = formatSecondOfDay(ctx, h.targetTime)
            }
            else -> {
                modeDesc.text = getString(R.string.henshin_chg_desc_off)
                limitSection.visibility = View.GONE
                timeSection.visibility = View.GONE
            }
        }
    }

    private fun updatePresetChips(selected: Int) {
        val ctx = context ?: return
        val activeColor = ContextCompat.getColor(ctx, R.color.henshin_aurora_mint)
        val activeText =
            if (ColorUtils.calculateLuminance(activeColor) > 0.45) Color.BLACK else Color.WHITE
        val defaultText = ContextCompat.getColor(ctx, R.color.henshin_label)
        val density = ctx.resources.displayMetrics.density
        listOf(preset80 to 80, preset85 to 85, preset90 to 90, preset95 to 95).forEach { (view, pct) ->
            if (pct == selected) {
                view.setTextColor(activeText)
                view.background =
                    GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = 14f * density
                        setColor(activeColor)
                    }
            } else {
                view.setTextColor(defaultText)
                view.setBackgroundResource(R.drawable.henshin_aurora_tile)
            }
        }
    }

    private fun renderSpeedCard() {
        val ctx = context ?: return
        val h = health
        if (h == null || !h.isFastChargeSupported) {
            speedCard.visibility = View.GONE
            return
        }
        val supported = h.supportedFastChargeModes
        if (supported.isEmpty()) {
            speedCard.visibility = View.GONE
            return
        }
        speedCard.visibility = View.VISIBLE
        speedTrack.removeAllViews()

        val activeSpeed = h.fastChargeMode
        val activeText = ContextCompat.getColor(ctx, R.color.henshin_aurora_pill_text_active)
        val inactiveText = ContextCompat.getColor(ctx, R.color.henshin_detail)
        val padV = (9f * ctx.resources.displayMetrics.density).toInt()

        for (mode in supported) {
            val label =
                when (mode) {
                    1 -> getString(R.string.henshin_chg_speed_slow)
                    2 -> getString(R.string.henshin_chg_speed_fast)
                    4 -> getString(R.string.henshin_chg_speed_super)
                    else -> mode.toString()
                }
            val chip =
                TextView(ctx).apply {
                    text = label
                    gravity = Gravity.CENTER
                    textSize = 13f
                    setPadding(0, padV, 0, padV)
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    if (mode == activeSpeed) {
                        setBackgroundResource(R.drawable.henshin_aurora_pill_active)
                        setTextColor(activeText)
                    } else {
                        background = null
                        setTextColor(inactiveText)
                    }
                    setOnClickListener {
                        if (h.setFastChargeMode(mode)) {
                            renderSpeedCard()
                        } else {
                            Toast.makeText(ctx, R.string.henshin_chg_speed_failed, Toast.LENGTH_SHORT)
                                .show()
                        }
                    }
                }
            speedTrack.addView(chip)
        }
    }

    private fun renderTelemetry(intent: Intent) {
        val ctx = context ?: return
        val locale = Locale.getDefault()
        val level = Utils.getBatteryLevel(intent)
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        val voltageMv = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1)
        val tempTenths = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1)

        val bm = ctx.getSystemService(BatteryManager::class.java)
        val rawCurrent = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) ?: 0
        val currentMa =
            when {
                rawCurrent == 0 || rawCurrent == Int.MIN_VALUE -> 0.0
                abs(rawCurrent) > 12_000 -> rawCurrent / 1000.0
                else -> rawCurrent.toDouble()
            }

        levelView.text = Utils.formatPercentage(level)
        sourceView.text =
            when {
                plugged and BatteryManager.BATTERY_PLUGGED_AC != 0 ->
                    getString(R.string.henshin_chg_source_ac)
                plugged and BatteryManager.BATTERY_PLUGGED_USB != 0 ->
                    getString(R.string.henshin_chg_source_usb)
                plugged and BatteryManager.BATTERY_PLUGGED_WIRELESS != 0 ->
                    getString(R.string.henshin_chg_source_wireless)
                else -> getString(R.string.henshin_chg_source_battery)
            }

        val (pillLabel, pillColor) =
            when (status) {
                BatteryManager.BATTERY_STATUS_CHARGING ->
                    getString(R.string.henshin_chg_status_charging) to
                        ContextCompat.getColor(ctx, R.color.henshin_aurora_mint)
                BatteryManager.BATTERY_STATUS_FULL ->
                    getString(R.string.henshin_chg_status_full) to
                        ContextCompat.getColor(ctx, R.color.henshin_aurora_cyan)
                BatteryManager.BATTERY_STATUS_NOT_CHARGING ->
                    getString(R.string.henshin_chg_status_not_charging) to
                        ContextCompat.getColor(ctx, R.color.henshin_aurora_amber)
                else ->
                    getString(R.string.henshin_chg_status_discharging) to
                        ContextCompat.getColor(ctx, R.color.henshin_tile)
            }

        val pillText =
            if (ColorUtils.calculateLuminance(pillColor) > 0.45) Color.BLACK else Color.WHITE
        statusPill.text = pillLabel
        statusPill.setTextColor(pillText)
        statusPill.background =
            GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 999f * ctx.resources.displayMetrics.density
                setColor(pillColor)
            }

        val voltageV = if (voltageMv > 0) voltageMv / 1000.0 else 0.0
        val absMa = abs(currentMa)
        val validCurrent = rawCurrent != 0 && rawCurrent != Int.MIN_VALUE && absMa <= 12_000.0
        powerView.text =
            if (voltageV > 0 && validCurrent && absMa >= 1.0 && plugged != 0) {
                String.format(locale, "%.1f W", (absMa * voltageV) / 1000.0)
            } else {
                "--"
            }
        currentView.text =
            if (validCurrent) {
                String.format(locale, "%.0f mA", absMa)
            } else {
                "--"
            }
        voltageView.text =
            if (voltageMv > 0) {
                String.format(locale, "%.2f V", voltageV)
            } else {
                "--"
            }
        tempView.text =
            if (tempTenths >= 0) {
                MeasureFormat.getInstance(locale, MeasureFormat.FormatWidth.SHORT)
                    .format(Measure(tempTenths / 10, MeasureUnit.CELSIUS))
            } else {
                "--"
            }
    }

    private fun applyLinkedGlassCards() {
        val ctx = context ?: return
        val style = HenshinGlassFragment.readStyle(ctx)
        val density = ctx.resources.displayMetrics.density
        val cornerPx =
            if (style.corner == GlassStyle.DEFAULT_CORNER) {
                ctx.resources.getDimension(R.dimen.settingslib_preference_corner_radius)
            } else {
                (10f + (style.corner.coerceIn(0, 100) / 100f) * 22f) * density
            }
        val surfaceColor = style.surfaceColor ?: ContextCompat.getColor(ctx, R.color.henshin_card)
        val rimTop =
            withAlpha(
                style.highlightColor ?: ContextCompat.getColor(ctx, R.color.henshin_glass_rim_top),
                if (style.border) style.borderAlpha.coerceIn(0f, 1f) else 0f,
            )
        val rimBottom =
            withAlpha(
                style.borderColor ?: ContextCompat.getColor(ctx, R.color.henshin_glass_rim_bottom),
                if (style.border) style.borderAlpha.coerceIn(0f, 1f) else 0f,
            )
        val sheenTop =
            withAlpha(
                ContextCompat.getColor(ctx, R.color.henshin_glass_sheen),
                if (style.highlight) style.highlightAlpha.coerceIn(0f, 1f) else 0f,
            )
        val strokePx = if (style.border) (1f * density).toInt().coerceAtLeast(1) else 0

        listOf(telemetryCard, controlCard, speedCard).forEach { card ->
            val rim =
                GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(rimTop, rimBottom))
                    .apply { cornerRadius = cornerPx }
            val fill =
                GradientDrawable().apply {
                    setColor(surfaceColor)
                    cornerRadius = (cornerPx - strokePx).coerceAtLeast(0f)
                }
            val sheen =
                GradientDrawable(
                        GradientDrawable.Orientation.TOP_BOTTOM,
                        intArrayOf(sheenTop, Color.TRANSPARENT),
                    )
                    .apply { cornerRadius = (cornerPx - strokePx).coerceAtLeast(0f) }
            card.background =
                LayerDrawable(arrayOf(rim, fill, sheen)).apply {
                    setLayerInset(1, strokePx, strokePx, strokePx, strokePx)
                    setLayerInset(2, strokePx, strokePx, strokePx, strokePx)
                }
        }
    }

    private fun formatSecondOfDay(context: Context, sec: Int): String {
        val clamped = sec.coerceIn(0, 86_399)
        val h = clamped / 3600
        val m = (clamped % 3600) / 60
        return if (DateFormat.is24HourFormat(context)) {
            String.format(Locale.getDefault(), "%02d:%02d", h, m)
        } else {
            val cal = java.util.Calendar.getInstance().apply {
                set(java.util.Calendar.HOUR_OF_DAY, h)
                set(java.util.Calendar.MINUTE, m)
            }
            DateFormat.getTimeFormat(context).format(cal.time)
        }
    }

    private fun nearestStep(value: Int): Int =
        (HenshinChargeLimit.MIN..HenshinChargeLimit.NO_LIMIT)
            .step(HenshinChargeLimit.STEP)
            .minBy { abs(it - value) }

    private fun withAlpha(color: Int, factor: Float): Int {
        val alpha = (Color.alpha(color) * factor).toInt().coerceIn(0, 255)
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))
    }

    private companion object {
        const val TELEMETRY_INTERVAL_MS = 2_000L
    }
}

/** Row on the Battery page; its summary reflects the active Charging Control state. */
class HenshinChargingEntryController(context: Context, key: String) :
    BasePreferenceController(context, key) {

    private val health: HealthInterface? =
        if (HealthInterface.isChargingControlSupported(mContext)) HealthInterface.getInstance(mContext)
        else null

    override fun getAvailabilityStatus(): Int =
        if (com.android.settings.Utils.isBatteryPresent(mContext)) AVAILABLE
        else UNSUPPORTED_ON_DEVICE

    override fun getSummary(): CharSequence? {
        val h = health ?: return null
        if (!h.isChargingControlSupported) return null
        if (!h.enabled) return mContext.getString(R.string.henshin_chg_summary_off)
        return when (h.mode) {
            HealthInterface.MODE_LIMIT -> Utils.formatPercentage(h.limit)
            HealthInterface.MODE_AUTO -> mContext.getString(R.string.henshin_chg_summary_auto)
            HealthInterface.MODE_MANUAL -> mContext.getString(R.string.henshin_chg_summary_schedule)
            else -> mContext.getString(R.string.henshin_chg_summary_off)
        }
    }
}

/** Row on the Battery page for battery health; synced with [HenshinBatteryHealthFragment]. */
class HenshinBatteryHealthController(context: Context, key: String) :
    BasePreferenceController(context, key) {

    override fun getAvailabilityStatus() =
        if (com.android.settings.Utils.isBatteryPresent(mContext)) AVAILABLE
        else UNSUPPORTED_ON_DEVICE

    override fun updateState(preference: Preference) {
        val intent = com.android.settingslib.fuelgauge.BatteryUtils.getBatteryIntent(mContext)
        val maxUah = intent?.getIntExtra(BatteryManager.EXTRA_MAXIMUM_CAPACITY, -1) ?: -1
        val designUah = intent?.getIntExtra(BatteryManager.EXTRA_DESIGN_CAPACITY, -1) ?: -1
        val rawHealth =
            intent?.getIntExtra(
                BatteryManager.EXTRA_HEALTH,
                BatteryManager.BATTERY_HEALTH_UNKNOWN,
            ) ?: BatteryManager.BATTERY_HEALTH_UNKNOWN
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
        slider.addOnChangeListener { view, value, fromUser ->
            if (fromUser && !view.isPressed) choose(value.toInt())
        }
    }

    private fun choose(value: Int) {
        if (value == limit) return
        onLimitChosen?.invoke(value)
    }

    private fun nearestStep(value: Int): Float {
        val range = HenshinChargeLimit.MIN..HenshinChargeLimit.NO_LIMIT
        return range
            .step(HenshinChargeLimit.STEP)
            .minBy { abs(it - value) }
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
