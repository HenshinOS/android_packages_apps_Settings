/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.fuelgauge.batteryusage

import android.app.settings.SettingsEnums
import android.content.Context
import android.graphics.drawable.Drawable
import android.os.BatteryManager
import android.os.Bundle
import android.text.format.DateFormat
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.DrawableCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.android.internal.os.PowerProfile
import com.android.settings.R
import com.android.settings.Utils
import com.android.settings.core.InstrumentedFragment
import android.database.ContentObserver
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import com.android.settings.fuelgauge.AdvancedPowerUsageDetail
import com.android.settings.henshin.GlassStyle
import com.android.settings.henshin.HenshinGlassFragment
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Concept B (Aurora Glass) View All Battery Usage screen backed by real Android battery records.
 */
class HenshinAuroraBatteryFragment : InstrumentedFragment() {

    private enum class Filter {
        ALL,
        APPS,
        SYSTEM,
    }

    private data class ChargeWindow(val startMs: Long, val endMs: Long)

    private data class DayState(
        val date: LocalDate,
        val shortLabel: String,
        val fullDate: String,
        val usagePercent: Int?,
        val usageByNow: Int?,
        val startMs: Long?,
        val endMs: Long?,
        val hourlyLevels: List<Int?>,
        val hourlyCharging: List<Boolean>,
        val screenActiveMs: Long,
        val screenIdleMs: Long,
        val chargingMs: Long,
    )

    private data class AppItem(
        val entry: BatteryDiffEntry,
        val label: String,
        val icon: Drawable,
        val percentText: String,
        val percentValue: Int,
        val metaText: String,
        val isSystem: Boolean,
        val opensDetail: Boolean,
        val periodText: String,
    )

    private data class LoadedState(
        val days: List<DayState>,
        val averageCurve: List<Float?>,
        val averageByNow: Int?,
        val comparison: HenshinBatteryUsage.Comparison?,
        val apps: List<AppItem>,
        val nowMs: Long,
    )

    private lateinit var statusBadge: TextView
    private lateinit var insightView: TextView
    private lateinit var selectedPercentView: TextView
    private lateinit var selectedDateView: TextView
    private lateinit var dailyChart: HenshinAuroraDailyChartView
    private lateinit var hourlyValueView: TextView
    private lateinit var hourlyChart: HenshinAuroraHourlyChartView
    private lateinit var metricActiveView: TextView
    private lateinit var metricIdleView: TextView
    private lateinit var metricChargeView: TextView
    private lateinit var filterAll: TextView
    private lateinit var filterApps: TextView
    private lateinit var filterSystem: TextView
    private lateinit var heroCard: LinearLayout
    private lateinit var appsCard: LinearLayout
    private var glassObserver: ContentObserver? = null
    private lateinit var appsEmpty: TextView

    private var state: LoadedState? = null
    private var selectedDayIndex: Int = DAY_COUNT - 1
    private var activeFilter: Filter = Filter.ALL

    override fun getMetricsCategory(): Int = SettingsEnums.FUELGAUGE_BATTERY_HISTORY_DETAIL

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View = inflater.inflate(R.layout.henshin_battery_usage_aurora, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        activity?.title = getString(R.string.henshin_aurora_title)

        statusBadge = view.findViewById(R.id.aurora_status_badge)
        insightView = view.findViewById(R.id.aurora_insight)
        selectedPercentView = view.findViewById(R.id.aurora_selected_percent)
        selectedDateView = view.findViewById(R.id.aurora_selected_date)
        dailyChart = view.findViewById(R.id.aurora_daily_chart)
        hourlyValueView = view.findViewById(R.id.aurora_hourly_value)
        hourlyChart = view.findViewById(R.id.aurora_hourly_chart)
        metricActiveView = view.findViewById(R.id.aurora_metric_active)
        metricIdleView = view.findViewById(R.id.aurora_metric_idle)
        metricChargeView = view.findViewById(R.id.aurora_metric_charge)
        filterAll = view.findViewById(R.id.aurora_filter_all)
        filterApps = view.findViewById(R.id.aurora_filter_apps)
        filterSystem = view.findViewById(R.id.aurora_filter_system)
        heroCard = view.findViewById(R.id.aurora_hero_card)
        appsCard = view.findViewById(R.id.aurora_apps_card)
        applyLinkedGlassCards()
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean, uri: Uri?) {
                if (isAdded) applyLinkedGlassCards()
            }
        }
        glassObserver = observer
        requireContext().contentResolver.registerContentObserver(
            Settings.Secure.getUriFor(GlassStyle.KEY), false, observer
        )
        appsEmpty = view.findViewById(R.id.aurora_apps_empty)

        dailyChart.onDaySelected = { idx ->
            selectedDayIndex = idx
            renderSelectedDay()
        }
        hourlyChart.onHourSelected = { hour, level, isCharging ->
            val ctx = context
            if (ctx != null) {
                val hourText = String.format(Locale.getDefault(), "%02d:00", hour)
            hourlyValueView.text =
                when {
                    level == null -> ctx.getString(R.string.henshin_aurora_hourly_no_data, hourText)
                    isCharging ->
                        ctx.getString(
                            R.string.henshin_aurora_hourly_charging,
                            hourText,
                            Utils.formatPercentage(level),
                        )
                    else ->
                        ctx.getString(
                            R.string.henshin_aurora_hourly_level,
                            hourText,
                            Utils.formatPercentage(level),
                        )
                }
            }
        }

        filterAll.setOnClickListener { setFilter(Filter.ALL) }
        filterApps.setOnClickListener { setFilter(Filter.APPS) }
        filterSystem.setOnClickListener { setFilter(Filter.SYSTEM) }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                val appContext = requireContext().applicationContext
                val loaded = withContext(Dispatchers.IO) { loadBatteryState(appContext) }
                if (!isAdded) return@repeatOnLifecycle
                state = loaded
                selectedDayIndex = loaded.days.lastIndex
                dailyChart.setData(
                    loaded.days.map { HenshinAuroraDailyChartView.BarItem(it.shortLabel, it.usagePercent) },
                    selectedDayIndex,
                )
                renderSelectedDay()
                renderApps()
            }
        }
    }

    override fun onDestroyView() {
        glassObserver?.let { context?.contentResolver?.unregisterContentObserver(it) }
        glassObserver = null
        super.onDestroyView()
    }

    private fun applyLinkedGlassCards() {
        val ctx = context ?: return
        val style = HenshinGlassFragment.readStyle(ctx)
        val density = ctx.resources.displayMetrics.density
        // Keep card corners aligned with Settings preference cards while respecting Liquid Glass knob.
        val cornerPx =
            if (style.corner == GlassStyle.DEFAULT_CORNER) {
                ctx.resources.getDimension(R.dimen.settingslib_preference_corner_radius)
            } else {
                (10f + (style.corner.coerceIn(0, 100) / 100f) * 22f) * density
            }
        val surfaceColor =
            style.surfaceColor ?: ContextCompat.getColor(ctx, R.color.henshin_card)
        val rimTopBase =
            style.highlightColor ?: ContextCompat.getColor(ctx, R.color.henshin_glass_rim_top)
        val rimBottomBase =
            style.borderColor ?: ContextCompat.getColor(ctx, R.color.henshin_glass_rim_bottom)
        val rimTop = scaleAlpha(rimTopBase, if (style.border) style.borderAlpha.coerceIn(0f, 1f) else 0f)
        val rimBottom = scaleAlpha(rimBottomBase, if (style.border) style.borderAlpha.coerceIn(0f, 1f) else 0f)
        val sheenTop = scaleAlpha(
            ContextCompat.getColor(ctx, R.color.henshin_glass_sheen),
            if (style.highlight) style.highlightAlpha.coerceIn(0f, 1f) else 0f,
        )
        val strokePx = if (style.border) (1f * density).toInt().coerceAtLeast(1) else 0

        listOf(heroCard, appsCard).forEach { card ->
            val rim = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(rimTop, rimBottom)).apply {
                cornerRadius = cornerPx
            }
            val fill = GradientDrawable().apply {
                setColor(surfaceColor)
                cornerRadius = (cornerPx - strokePx).coerceAtLeast(0f)
            }
            val sheen = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(sheenTop, android.graphics.Color.TRANSPARENT),
            ).apply {
                cornerRadius = (cornerPx - strokePx).coerceAtLeast(0f)
            }
            val layered = LayerDrawable(arrayOf(rim, fill, sheen)).apply {
                setLayerInset(1, strokePx, strokePx, strokePx, strokePx)
                setLayerInset(2, strokePx, strokePx, strokePx, strokePx)
            }
            card.background = layered
        }
    }

    private fun scaleAlpha(color: Int, factor: Float): Int {
        val alpha = (android.graphics.Color.alpha(color) * factor).toInt().coerceIn(0, 255)
        return android.graphics.Color.argb(
            alpha,
            android.graphics.Color.red(color),
            android.graphics.Color.green(color),
            android.graphics.Color.blue(color),
        )
    }

    private fun setFilter(filter: Filter) {
        if (activeFilter == filter) return
        activeFilter = filter
        updateFilterPills()
        renderApps()
    }

    private fun updateFilterPills() {
        val ctx = context ?: return
        val activeText = ContextCompat.getColor(ctx, R.color.henshin_aurora_pill_text_active)
        val inactiveText = ContextCompat.getColor(ctx, R.color.henshin_aurora_text_secondary)
        val map = listOf(filterAll to Filter.ALL, filterApps to Filter.APPS, filterSystem to Filter.SYSTEM)
        for ((view, f) in map) {
            if (f == activeFilter) {
                view.setBackgroundResource(R.drawable.henshin_aurora_pill_active)
                view.setTextColor(activeText)
            } else {
                view.background = null
                view.setTextColor(inactiveText)
            }
        }
    }

    private fun renderSelectedDay() {
        val current = state ?: return
        val ctx = context ?: return
        val day = current.days.getOrNull(selectedDayIndex) ?: return
        val isToday = selectedDayIndex == current.days.lastIndex

        selectedPercentView.text =
            day.usagePercent?.let { Utils.formatPercentage(it) } ?: "--"
        selectedDateView.text = day.fullDate
        hourlyValueView.text = ""

        if (isToday) {
            val nowText = DateFormat.getTimeFormat(ctx).format(Date(current.nowMs))
            when (current.comparison) {
                HenshinBatteryUsage.Comparison.HIGHER -> {
                    statusBadge.text = ctx.getString(R.string.henshin_aurora_status_above)
                    statusBadge.setTextColor(ContextCompat.getColor(ctx, R.color.henshin_aurora_amber))
                    insightView.text = ctx.getString(R.string.henshin_aurora_insight_higher, nowText)
                }
                HenshinBatteryUsage.Comparison.LOWER -> {
                    statusBadge.text = ctx.getString(R.string.henshin_aurora_status_lower)
                    statusBadge.setTextColor(ContextCompat.getColor(ctx, R.color.henshin_aurora_mint))
                    insightView.text = ctx.getString(R.string.henshin_aurora_insight_lower, nowText)
                }
                HenshinBatteryUsage.Comparison.SIMILAR -> {
                    statusBadge.text = ctx.getString(R.string.henshin_aurora_status_normal)
                    statusBadge.setTextColor(ContextCompat.getColor(ctx, R.color.henshin_aurora_cyan))
                    insightView.text = ctx.getString(R.string.henshin_aurora_insight_similar, nowText)
                }
                null -> {
                    statusBadge.text = ctx.getString(R.string.henshin_aurora_status_tracking)
                    statusBadge.setTextColor(ContextCompat.getColor(ctx, R.color.henshin_aurora_cyan))
                    insightView.text =
                        if (day.startMs != null && day.endMs != null && day.endMs > day.startMs) {
                            ctx.getString(
                                R.string.henshin_aurora_insight_today_range,
                                DateFormat.getTimeFormat(ctx).format(Date(day.startMs)),
                                DateFormat.getTimeFormat(ctx).format(Date(day.endMs)),
                            )
                        } else {
                            ctx.getString(R.string.henshin_aurora_insight_empty)
                        }
                }
            }
        } else {
            statusBadge.text = ctx.getString(R.string.henshin_aurora_status_tracking)
            statusBadge.setTextColor(ContextCompat.getColor(ctx, R.color.henshin_aurora_cyan))
            insightView.text =
                if (day.usagePercent != null) {
                    ctx.getString(R.string.henshin_aurora_insight_day, day.fullDate)
                } else {
                    ctx.getString(R.string.henshin_aurora_insight_day_empty, day.fullDate)
                }
        }

        hourlyChart.setData(day.hourlyLevels, day.hourlyCharging, current.averageCurve)

        metricActiveView.text = formatShortDuration(day.screenActiveMs, showZero = day.screenActiveMs > 0 || day.usagePercent != null)
        metricIdleView.text = formatShortDuration(day.screenIdleMs, showZero = day.screenIdleMs > 0 || day.usagePercent != null)
        metricChargeView.text = formatShortDuration(day.chargingMs, showZero = day.chargingMs > 0)
    }

    private fun renderApps() {
        val current = state ?: return
        val ctx = context ?: return
        val inflater = LayoutInflater.from(ctx)

        // Remove previous dynamically added rows, keeping aurora_apps_empty view at index 0.
        for (i in appsCard.childCount - 1 downTo 0) {
            val child = appsCard.getChildAt(i)
            if (child.id != R.id.aurora_apps_empty) appsCard.removeViewAt(i)
        }

        val filtered =
            when (activeFilter) {
                Filter.ALL -> current.apps
                Filter.APPS -> current.apps.filter { !it.isSystem }
                Filter.SYSTEM -> current.apps.filter { it.isSystem }
            }

        if (filtered.isEmpty()) {
            appsEmpty.visibility = View.VISIBLE
            appsEmpty.text = ctx.getString(R.string.henshin_aurora_no_apps)
            return
        }
        appsEmpty.visibility = View.GONE

        val cyan = ContextCompat.getColor(ctx, R.color.henshin_aurora_cyan)
        val blue = ContextCompat.getColor(ctx, R.color.henshin_aurora_blue)
        val mint = ContextCompat.getColor(ctx, R.color.henshin_aurora_mint)
        val maxPercent = filtered.maxOfOrNull { it.percentValue }?.coerceAtLeast(1) ?: 100

        filtered.forEachIndexed { index, item ->
            val row = inflater.inflate(R.layout.henshin_aurora_app_row, appsCard, false)
            val iconView = row.findViewById<ImageView>(R.id.aurora_app_icon)
            if (item.isSystem) {
                val pad = (8f * resources.displayMetrics.density).toInt()
                iconView.setPadding(pad, pad, pad, pad)
                iconView.setBackgroundResource(R.drawable.henshin_aurora_tile)
                val tinted = item.icon.constantState?.newDrawable()?.mutate() ?: item.icon.mutate()
                DrawableCompat.setTint(
                    tinted,
                    ContextCompat.getColor(ctx, R.color.henshin_aurora_text_primary),
                )
                iconView.setImageDrawable(tinted)
            } else {
                iconView.setPadding(0, 0, 0, 0)
                iconView.background = null
                iconView.setImageDrawable(item.icon)
            }
            row.findViewById<TextView>(R.id.aurora_app_name).text = item.label
            row.findViewById<TextView>(R.id.aurora_app_meta).text = item.metaText
            row.findViewById<TextView>(R.id.aurora_app_percent).text = item.percentText

            val bar = row.findViewById<ProgressBar>(R.id.aurora_app_bar)
            val barValue = ((item.percentValue.toFloat() / maxPercent.toFloat()) * 100f).roundToInt().coerceIn(4, 100)
            bar.progress = barValue
            val tintColor =
                when {
                    index == 0 && activeFilter != Filter.SYSTEM -> cyan
                    item.isSystem -> mint
                    else -> blue
                }
            val drawable = bar.progressDrawable?.mutate()
            if (drawable is LayerDrawable) {
                val progressLayer = drawable.findDrawableByLayerId(android.R.id.progress)
                if (progressLayer != null) {
                    DrawableCompat.setTint(progressLayer, tintColor)
                }
            }

            if (item.opensDetail) {
                row.isClickable = true
                row.isFocusable = true
                row.setOnClickListener {
                    AdvancedPowerUsageDetail.startBatteryDetailPage(
                        ctx,
                        SettingsEnums.FUELGAUGE_BATTERY_HISTORY_DETAIL,
                        item.entry,
                        item.percentText,
                        item.periodText,
                        /* showTimeInformation= */ true,
                        /* anomalyHintPrefKey= */ null,
                        /* anomalyHintText= */ null,
                    )
                }
            } else {
                row.isClickable = false
                row.isFocusable = false
            }
            appsCard.addView(row)
        }
    }

    private suspend fun loadBatteryState(context: Context): LoadedState {
        val now = Instant.now()
        val nowMs = now.toEpochMilli()
        val zone = ZoneId.systemDefault()
        val locale = Locale.getDefault()
        val today = now.atZone(zone).toLocalDate()
        val calendar = Calendar.getInstance()

        // 1. Real recorded battery level events.
        val recordedEvents =
            DatabaseUtils.getBatteryEvents(
                    context,
                    calendar,
                    /* rawStartTimestamp= */ 0L,
                    DatabaseUtils.BATTERY_LEVEL_RECORD_EVENTS,
                )
                .filter { it.timestamp in 1..nowMs }
                .sortedBy { it.timestamp }

        val batteryIntent = com.android.settingslib.fuelgauge.BatteryUtils.getBatteryIntent(context)
        val liveLevel = batteryIntent?.let { com.android.settingslib.Utils.getBatteryLevel(it) }
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val plugged = batteryIntent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val isCurrentlyCharging =
            status == BatteryManager.BATTERY_STATUS_CHARGING ||
                (status == BatteryManager.BATTERY_STATUS_FULL && plugged != 0)

        val levels = buildList {
            recordedEvents.forEach {
                add(HenshinBatteryUsage.Level(Instant.ofEpochMilli(it.timestamp), it.batteryLevel))
            }
            if (liveLevel != null && liveLevel in 0..100) {
                add(HenshinBatteryUsage.Level(now, liveLevel))
            }
        }

        // 2. Real usage slots (for consumption during charging and screen-on durations).
        val usageSlots = DatabaseUtils.getBatteryUsageSlots(context, calendar, 0L)
        val capacity = runCatching { PowerProfile(context).batteryCapacity }.getOrDefault(0.0)
        val consumptionSlots =
            if (recordedEvents.isEmpty()) emptyList()
            else
                HenshinBatteryUsage.toSlots(levels) { from, to ->
                    val slot =
                        usageSlots.find {
                            it.startTimestamp == from.toEpochMilli() &&
                                it.endTimestamp == to.toEpochMilli()
                        } ?: return@toSlots null
                    HenshinBatteryUsage.chargingUse(
                        capacity,
                        slot.systemUsageList.map {
                            if (it.hasConsumePower()) it.consumePower else null
                        },
                    )
                }

        // 3. Real charging intervals from POWER_CONNECTED / POWER_DISCONNECTED events.
        val chargeEvents =
            DatabaseUtils.getBatteryEvents(
                    context,
                    calendar,
                    /* rawStartTimestamp= */ 0L,
                    listOf(
                        BatteryEventType.POWER_CONNECTED,
                        BatteryEventType.POWER_DISCONNECTED,
                        BatteryEventType.FULL_CHARGED,
                    ),
                )
                .filter { it.timestamp in 1..nowMs }
                .sortedBy { it.timestamp }
        val chargeWindows = buildChargeWindows(chargeEvents, isCurrentlyCharging, nowMs)

        // 4. Load app/system breakdown and BatteryLevelData (for screen-on fallback).
        val (apps, batteryDiffScreenOnMs) = loadAppsAndScreenOn(context, nowMs)

        // 5. Build 8-day states ending today.
        val dateFmt = DateTimeFormatter.ofPattern("d MMM yyyy", locale)
        val timeOfDay = now.atZone(zone).toLocalTime()
        val measuredSlots =
            consumptionSlots
                .filter { it.drop != null && it.drop >= 0 && it.end > it.start && it.start < now }
                .sortedBy { it.start }

        val days = ArrayList<DayState>(DAY_COUNT)
        val completeByNow = mutableListOf<Int>()
        val hourSamples = Array(24) { mutableListOf<Int>() }

        for (ago in (DAY_COUNT - 1) downTo 0) {
            val date = today.minusDays(ago.toLong())
            val midnight = date.atStartOfDay(zone).toInstant()
            val endInstant = date.plusDays(1).atStartOfDay(zone).toInstant()
            val dayStartMs = midnight.toEpochMilli()
            val dayEndMs = minOf(endInstant.toEpochMilli(), nowMs)
            val cutoff = if (ago == 0) now else date.atTime(timeOfDay).atZone(zone).toInstant()

            val usageTotal = sumSlots(measuredSlots, midnight, minOf(endInstant, now))
            val byNow = sumSlots(measuredSlots, midnight, cutoff)
            if (ago > 0 && byNow != null && covers(measuredSlots, midnight, cutoff)) {
                completeByNow += byNow
            }

            val dayMeasured = measuredSlots.filter { it.end > midnight && it.start < minOf(endInstant, now) }
            val rangeStartMs = dayMeasured.firstOrNull()?.let { maxOf(it.start.toEpochMilli(), dayStartMs) }
            val rangeEndMs = dayMeasured.lastOrNull()?.let { minOf(it.end.toEpochMilli(), dayEndMs) }

            // Hourly level buckets for this calendar day.
            val hourlyLevels = MutableList<Int?>(24) { null }
            val hourlyBuckets = Array(24) { mutableListOf<Int>() }
            for (ev in recordedEvents) {
                val zdt = Instant.ofEpochMilli(ev.timestamp).atZone(zone)
                if (zdt.toLocalDate() == date && ev.batteryLevel in 0..100) {
                    hourlyBuckets[zdt.hour] += ev.batteryLevel
                }
            }
            if (ago == 0 && liveLevel != null && liveLevel in 0..100) {
                val curHour = now.atZone(zone).hour
                hourlyBuckets[curHour] += liveLevel
            }
            for (h in 0 until 24) {
                val bucket = hourlyBuckets[h]
                if (bucket.isNotEmpty()) {
                    val avg = bucket.average().roundToInt().coerceIn(0, 100)
                    hourlyLevels[h] = avg
                    hourSamples[h] += avg
                }
            }

            // Hourly charging window overlap flags.
            val hourlyCharging = MutableList(24) { false }
            for (h in 0 until 24) {
                val hStart = date.atTime(h, 0).atZone(zone).toInstant().toEpochMilli()
                val hEnd = hStart + HOUR_MS
                if (hStart > nowMs) continue
                hourlyCharging[h] = chargeWindows.any { it.endMs > hStart && it.startMs < hEnd }
            }
            if (ago == 0 && isCurrentlyCharging) {
                hourlyCharging[now.atZone(zone).hour] = true
            }

            // Sum real charging duration inside this day.
            val chargingMs =
                chargeWindows.sumOf { win ->
                    val s = maxOf(win.startMs, dayStartMs)
                    val e = minOf(win.endMs, dayEndMs)
                    if (e > s) e - s else 0L
                }

            // Sum real screen-on time from usage slots overlapping this day.
            var screenActiveMs =
                usageSlots.sumOf { slot ->
                    val s = maxOf(slot.startTimestamp, dayStartMs)
                    val e = minOf(slot.endTimestamp, dayEndMs)
                    val span = slot.endTimestamp - slot.startTimestamp
                    if (e > s && span > 0 && slot.screenOnTime > 0) {
                        (slot.screenOnTime.toDouble() * (e - s).toDouble() / span.toDouble()).toLong()
                    } else {
                        0L
                    }
                }
            if (ago == 0 && screenActiveMs == 0L && batteryDiffScreenOnMs > 0L) {
                screenActiveMs = batteryDiffScreenOnMs
            }

            // Elapsed monitored non-charging duration minus screen active = screen idle.
            val monitoredMs =
                if (rangeStartMs != null && rangeEndMs != null && rangeEndMs > rangeStartMs) {
                    rangeEndMs - rangeStartMs
                } else {
                    0L
                }
            val screenIdleMs = (monitoredMs - screenActiveMs - chargingMs).coerceAtLeast(0L)

            val shortDay =
                date.dayOfWeek
                    .getDisplayName(TextStyle.NARROW, locale)
                    .uppercase(locale) + " " + date.dayOfMonth

            days +=
                DayState(
                    date = date,
                    shortLabel = shortDay,
                    fullDate = date.format(dateFmt),
                    usagePercent = usageTotal,
                    usageByNow = byNow,
                    startMs = rangeStartMs,
                    endMs = rangeEndMs,
                    hourlyLevels = hourlyLevels,
                    hourlyCharging = hourlyCharging,
                    screenActiveMs = screenActiveMs,
                    screenIdleMs = screenIdleMs,
                    chargingMs = chargingMs,
                )
        }

        // Only draw dashed average curve when at least 2 real hourly points exist.
        val avgCurve = hourSamples.map { list -> if (list.isNotEmpty()) list.average().toFloat() else null }
        val todayState = days.last()
        val todayMidnight = today.atStartOfDay(zone).toInstant()
        val todaySlots = measuredSlots.filter { it.end > todayMidnight }
        val avgByNow =
            completeByNow
                .takeIf { it.size >= MIN_AVERAGE_DAYS && covers(todaySlots, todayMidnight, now) }
                ?.let { it.average().roundToInt() }

        return LoadedState(
            days = days,
            averageCurve = avgCurve,
            averageByNow = avgByNow,
            comparison = HenshinBatteryUsage.compare(todayState.usagePercent, avgByNow),
            apps = apps,
            nowMs = nowMs,
        )
    }

    private suspend fun loadAppsAndScreenOn(
        context: Context,
        nowMs: Long,
    ): Pair<List<AppItem>, Long> {
        val loaded = CompletableDeferred<Map<Long, BatteryDiffData>?>()
        val levels =
            DataProcessManager.getBatteryLevelData(
                context,
                /* lifecycle= */ null,
                UserIdsSeries(context, /* isNonUIRequest= */ false),
                /* isFromPeriodJob= */ false,
            ) {
                loaded.complete(it)
            }
        val perSlot = withTimeoutOrNull(LOAD_TIMEOUT_MS) { loaded.await() }
        if (perSlot.isNullOrEmpty()) return emptyList<AppItem>() to 0L
        val usageMap = DataProcessor.generateBatteryUsageMap(context, perSlot, levels)
            ?: return emptyList<AppItem>() to 0L
        val all = BatteryChartViewModel.SELECTED_INDEX_ALL
        val data = usageMap[all]?.get(all) ?: return emptyList<AppItem>() to 0L

        val range = levels?.dailyBatteryLevels?.timestamps
        val period =
            if (range != null && range.size >= 2 && range.first() > 0 && range.last() > range.first()) {
                val fmt = DateFormat.getTimeFormat(context)
                context.getString(
                    R.string.battery_usage_timestamps_hyphen,
                    fmt.format(Date(range.first())),
                    fmt.format(Date(range.last())),
                )
            } else {
                context.getString(R.string.battery_usage_since_last_full_charge)
            }

        val items =
            (data.appDiffEntryList + data.systemDiffEntryList)
                .asSequence()
                .filter {
                    it.key !in COMBINED_ENTRIES &&
                        it.percentage >= BatteryDiffData.SMALL_PERCENTAGE_THRESHOLD
                }
                .sortedByDescending { it.mConsumePower }
                .mapNotNull { entry ->
                    val icon = entry.appIcon ?: return@mapNotNull null
                    val label = entry.appLabel?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                    val pctDouble = (entry.percentage + entry.adjustPercentageOffset).coerceAtLeast(0.0)
                    val pctText = Utils.formatPercentage(pctDouble, /* round= */ true)
                    val meta = formatAppMeta(context, entry)
                    AppItem(
                        entry = entry,
                        label = label,
                        icon = icon,
                        percentText = pctText,
                        percentValue = pctDouble.roundToInt().coerceIn(0, 100),
                        metaText = meta,
                        isSystem = entry.isSystemEntry,
                        opensDetail = entry.validForRestriction(),
                        periodText = period,
                    )
                }
                .take(MAX_ITEMS)
                .toList()

        return items to data.screenOnTime.coerceAtLeast(0L)
    }

    private fun formatAppMeta(context: Context, entry: BatteryDiffEntry): String {
        val screenMs = maxOf(entry.mForegroundUsageTimeInMs, entry.mScreenOnTimeInMs)
        val bgMs = entry.mBackgroundUsageTimeInMs + entry.mForegroundServiceUsageTimeInMs
        val hasScreen = screenMs >= MINUTE_MS
        val hasBg = bgMs >= MINUTE_MS
        return when {
            hasScreen && hasBg ->
                context.getString(
                    R.string.henshin_aurora_app_meta_both,
                    formatShortDuration(screenMs, showZero = false),
                    formatShortDuration(bgMs, showZero = false),
                )
            hasScreen ->
                context.getString(
                    R.string.henshin_aurora_app_meta_screen,
                    formatShortDuration(screenMs, showZero = false),
                )
            hasBg ->
                context.getString(
                    R.string.henshin_aurora_app_meta_bg,
                    formatShortDuration(bgMs, showZero = false),
                )
            entry.isSystemEntry -> context.getString(R.string.henshin_aurora_bg_service)
            else -> context.getString(R.string.henshin_aurora_app_activity)
        }
    }

    private fun buildChargeWindows(
        events: List<BatteryEvent>,
        isCurrentlyCharging: Boolean,
        nowMs: Long,
    ): List<ChargeWindow> {
        val result = mutableListOf<ChargeWindow>()
        var openStart: Long? = null
        for (event in events) {
            when (event.type) {
                BatteryEventType.POWER_CONNECTED -> {
                    if (openStart == null) openStart = event.timestamp
                }
                BatteryEventType.POWER_DISCONNECTED,
                BatteryEventType.FULL_CHARGED -> {
                    val start = openStart
                    if (start != null && event.timestamp > start) {
                        result += ChargeWindow(start, event.timestamp)
                        openStart = null
                    }
                }
                else -> Unit
            }
        }
        val trailing = openStart
        if (trailing != null && nowMs > trailing) {
            result += ChargeWindow(trailing, nowMs)
        } else if (isCurrentlyCharging) {
            // If currently plugged in without a stored POWER_CONNECTED event yet, mark current slot.
            result += ChargeWindow((nowMs - 5 * MINUTE_MS).coerceAtLeast(0L), nowMs)
        }
        return result
    }

    private fun sumSlots(slots: List<HenshinBatteryUsage.UsageSlot>, from: Instant, to: Instant): Int? {
        var found = false
        var total = 0.0
        for (slot in slots) {
            val s = maxOf(slot.start, from)
            val e = minOf(slot.end, to)
            if (e <= s) continue
            found = true
            val share =
                Duration.between(s, e).toMillis().toDouble() /
                    Duration.between(slot.start, slot.end).toMillis()
            total += requireNotNull(slot.drop) * share
        }
        return if (found) total.roundToInt() else null
    }

    private fun covers(slots: List<HenshinBatteryUsage.UsageSlot>, from: Instant, to: Instant): Boolean {
        var reached = from
        for (slot in slots) {
            if (slot.end <= reached) continue
            if (slot.start > reached) return false
            reached = slot.end
            if (reached >= to) return true
        }
        return reached >= to
    }

    private fun formatShortDuration(ms: Long, showZero: Boolean): String {
        if (ms < MINUTE_MS) return if (showZero) "0m" else "--"
        val totalMinutes = ms / MINUTE_MS
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        return when {
            hours > 0 && minutes > 0 -> "${hours}h ${minutes}m"
            hours > 0 -> "${hours}h"
            else -> "${minutes}m"
        }
    }

    private companion object {
        const val DAY_COUNT = 8
        const val MIN_AVERAGE_DAYS = 2
        const val MAX_ITEMS = 16
        const val LOAD_TIMEOUT_MS = 15_000L
        const val MINUTE_MS = 60_000L
        const val HOUR_MS = 3_600_000L
        val COMBINED_ENTRIES =
            setOf(
                BatteryDiffEntry.SYSTEM_APPS_KEY,
                BatteryDiffEntry.UNINSTALLED_APPS_KEY,
                BatteryDiffEntry.OTHERS_KEY,
            )
    }
}
