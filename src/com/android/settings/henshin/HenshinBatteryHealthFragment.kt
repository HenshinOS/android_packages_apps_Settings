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
import android.database.ContentObserver
import android.graphics.Color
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
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.android.settings.R
import com.android.settings.core.InstrumentedFragment
import com.android.settings.fuelgauge.BatteryUtils
import com.android.settings.overlay.FeatureFactory
import java.text.NumberFormat
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Native HenshinOS Battery Health screen (Concept 3: Arc Meter & Cycle Longevity).
 *
 * Uses pure neutral HenshinOS surfaces and cards linked to [HenshinGlassFragment.readStyle],
 * with honest capacity-derived health status and multi-device graceful fallbacks.
 */
class HenshinBatteryHealthFragment : InstrumentedFragment() {

    enum class Condition {
        OPTIMAL,
        GOOD,
        SERVICE,
        UNKNOWN,
    }

    private lateinit var heroCard: LinearLayout
    private lateinit var cycleCard: LinearLayout
    private lateinit var metricsCard: LinearLayout
    private lateinit var extraCard: LinearLayout

    private lateinit var arcGauge: HenshinArcGaugeView
    private lateinit var statusPill: TextView
    private lateinit var unavailableHint: TextView
    private lateinit var capacityRow: View
    private lateinit var maxCapView: TextView
    private lateinit var designCapView: TextView

    private lateinit var cycleValueView: TextView
    private lateinit var cycleBar: HenshinCycleWearBarView
    private lateinit var cycleNoteView: TextView

    private lateinit var tempView: TextView
    private lateinit var voltageView: TextView
    private lateinit var techView: TextView

    private var glassObserver: ContentObserver? = null
    private var receiverRegistered = false

    private val batteryReceiver =
        object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (isAdded) render(intent)
            }
        }

    override fun getMetricsCategory(): Int = SettingsEnums.SETTINGS_BATTERY_INFORMATION

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View = inflater.inflate(R.layout.henshin_battery_health, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        activity?.title = getString(R.string.henshin_bh_title)

        heroCard = view.findViewById(R.id.bh_hero_card)
        cycleCard = view.findViewById(R.id.bh_cycle_card)
        metricsCard = view.findViewById(R.id.bh_metrics_card)
        extraCard = view.findViewById(R.id.bh_extra_card)

        arcGauge = view.findViewById(R.id.bh_arc_gauge)
        statusPill = view.findViewById(R.id.bh_status_pill)
        unavailableHint = view.findViewById(R.id.bh_unavailable_hint)
        capacityRow = view.findViewById(R.id.bh_capacity_row)
        maxCapView = view.findViewById(R.id.bh_max_capacity_value)
        designCapView = view.findViewById(R.id.bh_design_capacity_value)

        cycleValueView = view.findViewById(R.id.bh_cycle_value)
        cycleBar = view.findViewById(R.id.bh_cycle_bar)
        cycleNoteView = view.findViewById(R.id.bh_cycle_note)

        tempView = view.findViewById(R.id.bh_temp_value)
        voltageView = view.findViewById(R.id.bh_voltage_value)
        techView = view.findViewById(R.id.bh_tech_value)

        applyLinkedGlassCards()
        glassObserver = HenshinCardMaterial.observe(requireContext(), Handler(Looper.getMainLooper())) {
            if (isAdded) applyLinkedGlassCards()
        }

        com.android.settingslib.fuelgauge.BatteryUtils.getBatteryIntent(requireContext())?.let {
            render(it)
        }
    }

    override fun onStart() {
        super.onStart()
        if (!receiverRegistered) {
            requireContext()
                .registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            receiverRegistered = true
        }
    }

    override fun onStop() {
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

    private fun render(intent: Intent) {
        val ctx = context ?: return
        val locale = Locale.getDefault()
        val numFmt = NumberFormat.getIntegerInstance(locale)

        val maxUah = intent.getIntExtra(BatteryManager.EXTRA_MAXIMUM_CAPACITY, -1)
        val designUah = intent.getIntExtra(BatteryManager.EXTRA_DESIGN_CAPACITY, -1)
        val rawHealth =
            intent.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN)
        val cycleCount = intent.getIntExtra(BatteryManager.EXTRA_CYCLE_COUNT, -1)
        val tempTenths = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1)
        val voltageMv = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1)
        val technology = intent.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY)

        val maxMah = if (maxUah > 0) maxUah / 1_000 else -1
        val designMah = if (designUah > 0) designUah / 1_000 else -1
        val capacityPct =
            if (maxMah > 0 && designMah > 0) ((maxMah * 100) / designMah).coerceIn(0, 100)
            else null

        val condition = deriveCondition(capacityPct, rawHealth)
        val (accentColor, endColor, pillLabel) =
            when (condition) {
                Condition.OPTIMAL ->
                    Triple(
                        ContextCompat.getColor(ctx, R.color.henshin_aurora_mint),
                        ContextCompat.getColor(ctx, R.color.henshin_aurora_cyan),
                        getString(R.string.henshin_bh_status_optimal),
                    )
                Condition.GOOD ->
                    Triple(
                        ContextCompat.getColor(ctx, R.color.henshin_aurora_cyan),
                        ContextCompat.getColor(ctx, R.color.henshin_aurora_blue),
                        getString(R.string.henshin_bh_status_good),
                    )
                Condition.SERVICE ->
                    Triple(
                        Color.parseColor("#FFF59E0B"),
                        Color.parseColor("#FFF97316"),
                        getString(R.string.henshin_bh_status_service),
                    )
                Condition.UNKNOWN ->
                    Triple(
                        ContextCompat.getColor(ctx, R.color.henshin_label_secondary),
                        ContextCompat.getColor(ctx, R.color.henshin_label_secondary),
                        getString(R.string.henshin_bh_status_unknown),
                    )
            }

        arcGauge.setState(capacityPct, accentColor, endColor)

        val pillTextColor =
            if (androidx.core.graphics.ColorUtils.calculateLuminance(accentColor) > 0.45) {
                Color.BLACK
            } else {
                Color.WHITE
            }
        statusPill.text = pillLabel
        statusPill.setTextColor(pillTextColor)
        statusPill.background =
            GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 999f * resources.displayMetrics.density
                setColor(accentColor)
            }

        if (maxMah > 0 && designMah > 0) {
            capacityRow.visibility = View.VISIBLE
            unavailableHint.visibility = View.GONE
            maxCapView.text = "${numFmt.format(maxMah)} mAh"
            designCapView.text = "${numFmt.format(designMah)} mAh"
        } else if (designMah > 0) {
            capacityRow.visibility = View.VISIBLE
            unavailableHint.visibility = View.VISIBLE
            maxCapView.text = "--"
            designCapView.text = "${numFmt.format(designMah)} mAh"
        } else {
            capacityRow.visibility = View.GONE
            unavailableHint.visibility = View.VISIBLE
        }

        // Cycle Longevity Card (hidden cleanly on kernels without cycle count)
        if (cycleCount >= 0) {
            cycleCard.visibility = View.VISIBLE
            cycleValueView.text = numFmt.format(cycleCount)
            cycleBar.setCycleCount(cycleCount)
            cycleNoteView.text =
                when {
                    cycleCount < 500 -> getString(R.string.henshin_bh_cycle_low)
                    cycleCount < 800 -> getString(R.string.henshin_bh_cycle_mid)
                    else -> getString(R.string.henshin_bh_cycle_high)
                }
        } else {
            cycleCard.visibility = View.GONE
        }

        // 3-Column Sensor Strip
        tempView.text =
            if (tempTenths >= 0) {
                MeasureFormat.getInstance(locale, MeasureFormat.FormatWidth.SHORT)
                    .format(Measure(tempTenths / 10, MeasureUnit.CELSIUS))
            } else {
                "--"
            }

        voltageView.text =
            if (voltageMv > 0) {
                MeasureFormat.getInstance(locale, MeasureFormat.FormatWidth.SHORT)
                    .format(Measure(voltageMv / 1000.0, MeasureUnit.VOLT))
            } else {
                "--"
            }

        techView.text = if (!technology.isNullOrBlank()) technology else "--"

        // Adaptive Extra Technical Details Card
        extraCard.removeAllViews()
        val inflater = LayoutInflater.from(ctx)
        val rows = mutableListOf<Pair<String, String>>()

        if (maxMah > 0 && designMah > maxMah) {
            val loss = designMah - maxMah
            rows += getString(R.string.henshin_bh_capacity_loss) to "-${numFmt.format(loss)} mAh"
        }

        rows +=
            getString(R.string.henshin_bh_raw_status) to
                getString(R.string.henshin_bh_raw_status_value, rawHealthLabel(ctx, rawHealth))

        val bm = ctx.getSystemService(BatteryManager::class.java)
        val featureProvider = FeatureFactory.featureFactory.batterySettingsFeatureProvider
        if (bm != null) {
            val mfgSec = bm.getLongProperty(BatteryManager.BATTERY_PROPERTY_MANUFACTURING_DATE)
            val mfgMs = TimeUnit.SECONDS.toMillis(mfgSec)
            if (mfgSec > 0 && featureProvider.isManufactureDateAvailable(ctx, mfgMs)) {
                rows +=
                    getString(R.string.henshin_bh_manufacture_date) to
                        BatteryUtils.getBatteryInfoFormattedDate(mfgMs).toString()
            }
            val firstSec = bm.getLongProperty(BatteryManager.BATTERY_PROPERTY_FIRST_USAGE_DATE)
            val firstMs = TimeUnit.SECONDS.toMillis(firstSec)
            if (firstSec > 0 && featureProvider.isFirstUseDateAvailable(ctx, firstMs)) {
                rows +=
                    getString(R.string.henshin_bh_first_use_date) to
                        BatteryUtils.getBatteryInfoFormattedDate(firstMs).toString()
            }
        }

        if (rows.isEmpty()) {
            extraCard.visibility = View.GONE
        } else {
            extraCard.visibility = View.VISIBLE
            rows.forEach { (label, value) ->
                val row = inflater.inflate(R.layout.henshin_battery_health_row, extraCard, false)
                row.findViewById<TextView>(R.id.bh_row_label).text = label
                row.findViewById<TextView>(R.id.bh_row_value).text = value
                extraCard.addView(row)
            }
        }
    }

    private fun applyLinkedGlassCards() {
        val ctx = context ?: return
        HenshinCardMaterial.applyCards(ctx, heroCard, cycleCard, metricsCard, extraCard)
    }

    private fun withAlpha(color: Int, factor: Float): Int {
        val alpha = (Color.alpha(color) * factor).toInt().coerceIn(0, 255)
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))
    }

    companion object {
        fun deriveCondition(capacityPct: Int?, rawHealth: Int): Condition =
            when {
                rawHealth == BatteryManager.BATTERY_HEALTH_DEAD ||
                    rawHealth == BatteryManager.BATTERY_HEALTH_OVERHEAT ||
                    rawHealth == BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE ||
                    rawHealth == BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE -> Condition.SERVICE
                capacityPct != null ->
                    when {
                        capacityPct >= 85 -> Condition.OPTIMAL
                        capacityPct >= 80 -> Condition.GOOD
                        else -> Condition.SERVICE
                    }
                rawHealth == BatteryManager.BATTERY_HEALTH_GOOD -> Condition.GOOD
                rawHealth == BatteryManager.BATTERY_HEALTH_COLD -> Condition.GOOD
                else -> Condition.UNKNOWN
            }

        fun rawHealthLabel(context: Context, rawHealth: Int): String =
            when (rawHealth) {
                BatteryManager.BATTERY_HEALTH_GOOD -> context.getString(R.string.battery_health_good)
                BatteryManager.BATTERY_HEALTH_OVERHEAT ->
                    context.getString(R.string.battery_health_overheat)
                BatteryManager.BATTERY_HEALTH_DEAD -> context.getString(R.string.battery_health_dead)
                BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE ->
                    context.getString(R.string.battery_health_over_voltage)
                BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE ->
                    context.getString(R.string.battery_health_unspecified_failure)
                BatteryManager.BATTERY_HEALTH_COLD -> context.getString(R.string.battery_health_cold)
                else -> context.getString(R.string.battery_health_unknown)
            }
    }
}
