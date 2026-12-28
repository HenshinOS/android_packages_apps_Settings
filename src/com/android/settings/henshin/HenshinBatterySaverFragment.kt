/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.henshin

import android.app.settings.SettingsEnums
import android.content.Context
import android.database.ContentObserver
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.android.settings.R
import com.android.settings.core.InstrumentedFragment
import com.android.settingslib.Utils

/**
 * Native HenshinOS Battery Saver screen backed directly by real AOSP
 * [Settings.Global.BATTERY_SAVER_CONSTANTS] enforced by BatterySaverPolicy on all devices.
 */
class HenshinBatterySaverFragment : InstrumentedFragment() {

    private enum class Preset {
        DEFAULT,
        BALANCED,
        STRICT,
        CUSTOM,
    }

    private data class RuleSpec(
        val key: String,
        val titleRes: Int,
        val descRes: Int,
        val isDim: Boolean = false,
    )

    private lateinit var masterCard: LinearLayout
    private lateinit var scheduleCard: LinearLayout
    private lateinit var rulesCard: LinearLayout

    private lateinit var masterStatus: TextView
    private lateinit var masterSwitch: HenshinLiquidSwitch
    private lateinit var presetDefault: TextView
    private lateinit var presetBalanced: TextView
    private lateinit var presetStrict: TextView
    private lateinit var presetCustom: TextView
    private lateinit var presetDesc: TextView

    private lateinit var scheduleDesc: TextView
    private lateinit var trigOff: TextView
    private lateinit var trig15: TextView
    private lateinit var trig20: TextView
    private lateinit var trig25: TextView
    private lateinit var trig30: TextView
    private lateinit var stickyRow: View
    private lateinit var stickySwitch: HenshinLiquidSwitch

    private var powerManager: PowerManager? = null
    private var glassObserver: ContentObserver? = null
    private var updatingSwitch = false

    private val rules =
        listOf(
            RuleSpec(
                KEY_DIM,
                R.string.henshin_bs_rule_dim,
                R.string.henshin_bs_rule_dim_desc,
                isDim = true,
            ),
            RuleSpec(KEY_NIGHT, R.string.henshin_bs_rule_dark, R.string.henshin_bs_rule_dark_desc),
            RuleSpec(KEY_AOD, R.string.henshin_bs_rule_aod, R.string.henshin_bs_rule_aod_desc),
            RuleSpec(
                KEY_VIB,
                R.string.henshin_bs_rule_haptics,
                R.string.henshin_bs_rule_haptics_desc,
            ),
            RuleSpec(KEY_ANIM, R.string.henshin_bs_rule_anim, R.string.henshin_bs_rule_anim_desc),
            RuleSpec(
                KEY_BACKUP,
                R.string.henshin_bs_rule_backup,
                R.string.henshin_bs_rule_backup_desc,
            ),
            RuleSpec(
                KEY_STANDBY,
                R.string.henshin_bs_rule_standby,
                R.string.henshin_bs_rule_standby_desc,
            ),
            RuleSpec(
                KEY_BGCHECK,
                R.string.henshin_bs_rule_bgcheck,
                R.string.henshin_bs_rule_bgcheck_desc,
            ),
        )

    override fun getMetricsCategory(): Int = SettingsEnums.OPEN_BATTERY_SAVER

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View = inflater.inflate(R.layout.henshin_battery_saver, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        activity?.title = getString(R.string.henshin_bs_title)

        powerManager = requireContext().getSystemService(PowerManager::class.java)

        masterCard = view.findViewById(R.id.bs_master_card)
        scheduleCard = view.findViewById(R.id.bs_schedule_card)
        rulesCard = view.findViewById(R.id.bs_rules_card)

        masterStatus = view.findViewById(R.id.bs_master_status)
        masterSwitch = view.findViewById(R.id.bs_master_switch)
        presetDefault = view.findViewById(R.id.bs_preset_default)
        presetBalanced = view.findViewById(R.id.bs_preset_balanced)
        presetStrict = view.findViewById(R.id.bs_preset_strict)
        presetCustom = view.findViewById(R.id.bs_preset_custom)
        presetDesc = view.findViewById(R.id.bs_preset_desc)

        scheduleDesc = view.findViewById(R.id.bs_schedule_desc)
        trigOff = view.findViewById(R.id.bs_trig_off)
        trig15 = view.findViewById(R.id.bs_trig_15)
        trig20 = view.findViewById(R.id.bs_trig_20)
        trig25 = view.findViewById(R.id.bs_trig_25)
        trig30 = view.findViewById(R.id.bs_trig_30)
        stickyRow = view.findViewById(R.id.bs_sticky_row)
        stickySwitch = view.findViewById(R.id.bs_sticky_switch)

        applyLinkedGlassCards()
        val observer =
            object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean, uri: Uri?) {
                    if (isAdded) applyLinkedGlassCards()
                }
            }
        glassObserver = observer
        requireContext().contentResolver.registerContentObserver(
            Settings.Secure.getUriFor(GlassStyle.KEY),
            false,
            observer,
        )

        setupListeners()
        renderAll()
    }

    override fun onDestroyView() {
        glassObserver?.let { context?.contentResolver?.unregisterContentObserver(it) }
        glassObserver = null
        super.onDestroyView()
    }

    private fun setupListeners() {
        masterSwitch.setOnCheckedChangeListener { _, isChecked ->
            if (updatingSwitch) return@setOnCheckedChangeListener
            powerManager?.setPowerSaveModeEnabled(isChecked)
            renderMaster()
        }

        presetDefault.setOnClickListener { applyPreset(Preset.DEFAULT) }
        presetBalanced.setOnClickListener { applyPreset(Preset.BALANCED) }
        presetStrict.setOnClickListener { applyPreset(Preset.STRICT) }
        presetCustom.setOnClickListener {
            // Keep existing custom map if present, otherwise seed from Balanced.
            if (readPolicyMap().isEmpty()) {
                writePolicyMap(BALANCED_MAP)
            }
            renderPolicies()
        }

        listOf(trigOff to 0, trig15 to 15, trig20 to 20, trig25 to 25, trig30 to 30).forEach {
            (chip, level) ->
            chip.setOnClickListener {
                Settings.Global.putInt(
                    requireContext().contentResolver,
                    Settings.Global.LOW_POWER_MODE_TRIGGER_LEVEL,
                    level,
                )
                if (level > 0) {
                    Settings.Global.putInt(
                        requireContext().contentResolver,
                        Settings.Global.AUTOMATIC_POWER_SAVE_MODE,
                        0, // Percentage mode
                    )
                }
                renderSchedule()
            }
        }

        stickyRow.setOnClickListener {
            val cr = requireContext().contentResolver
            val cur = Settings.Global.getInt(cr, Settings.Global.LOW_POWER_MODE_STICKY_AUTO_DISABLE_ENABLED, 1)
            val next = if (cur == 1) 0 else 1
            Settings.Global.putInt(cr, Settings.Global.LOW_POWER_MODE_STICKY_AUTO_DISABLE_ENABLED, next)
            renderSchedule()
        }
    }

    private fun applyPreset(preset: Preset) {
        when (preset) {
            Preset.DEFAULT -> writePolicyMap(emptyMap())
            Preset.BALANCED -> writePolicyMap(BALANCED_MAP)
            Preset.STRICT -> writePolicyMap(STRICT_MAP)
            Preset.CUSTOM -> Unit
        }
        renderPolicies()
    }

    private fun renderAll() {
        renderMaster()
        renderSchedule()
        renderPolicies()
    }

    private fun renderMaster() {
        val active = powerManager?.isPowerSaveMode == true
        updatingSwitch = true
        masterSwitch.isChecked = active
        updatingSwitch = false
        masterStatus.text =
            getString(
                if (active) R.string.henshin_bs_master_on else R.string.henshin_bs_master_off
            )
    }

    private fun renderSchedule() {
        val ctx = context ?: return
        val cr = ctx.contentResolver
        val level = Settings.Global.getInt(cr, Settings.Global.LOW_POWER_MODE_TRIGGER_LEVEL, 0)
        scheduleDesc.text =
            if (level <= 0) getString(R.string.henshin_bs_schedule_off)
            else getString(R.string.henshin_bs_schedule_on, Utils.formatPercentage(level))

        val activeColor = ContextCompat.getColor(ctx, R.color.henshin_aurora_mint)
        val activeText =
            if (ColorUtils.calculateLuminance(activeColor) > 0.45) Color.BLACK else Color.WHITE
        val defaultText = ContextCompat.getColor(ctx, R.color.henshin_label)
        val density = ctx.resources.displayMetrics.density

        listOf(trigOff to 0, trig15 to 15, trig20 to 20, trig25 to 25, trig30 to 30).forEach {
            (chip, target) ->
            if (target == level) {
                chip.setTextColor(activeText)
                chip.background =
                    GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = 12f * density
                        setColor(activeColor)
                    }
            } else {
                chip.setTextColor(defaultText)
                chip.setBackgroundResource(R.drawable.henshin_aurora_tile)
            }
        }

        val stickyOffAt90 =
            Settings.Global.getInt(cr, Settings.Global.LOW_POWER_MODE_STICKY_AUTO_DISABLE_ENABLED, 1) == 1
        stickySwitch.isChecked = stickyOffAt90
        stickySwitch.jumpDrawablesToCurrentState()
    }

    private fun renderPolicies() {
        val ctx = context ?: return
        val map = readPolicyMap()
        val preset =
            when {
                map.isEmpty() -> Preset.DEFAULT
                map == BALANCED_MAP -> Preset.BALANCED
                map == STRICT_MAP -> Preset.STRICT
                else -> Preset.CUSTOM
            }

        val activeText = ContextCompat.getColor(ctx, R.color.henshin_aurora_pill_text_active)
        val inactiveText = ContextCompat.getColor(ctx, R.color.henshin_detail)
        val tabs =
            listOf(
                presetDefault to Preset.DEFAULT,
                presetBalanced to Preset.BALANCED,
                presetStrict to Preset.STRICT,
                presetCustom to Preset.CUSTOM,
            )
        for ((tab, p) in tabs) {
            if (p == preset) {
                tab.setBackgroundResource(R.drawable.henshin_aurora_pill_active)
                tab.setTextColor(activeText)
            } else {
                tab.background = null
                tab.setTextColor(inactiveText)
            }
        }

        presetDesc.text =
            getString(
                when (preset) {
                    Preset.DEFAULT -> R.string.henshin_bs_preset_desc_default
                    Preset.BALANCED -> R.string.henshin_bs_preset_desc_balanced
                    Preset.STRICT -> R.string.henshin_bs_preset_desc_strict
                    Preset.CUSTOM -> R.string.henshin_bs_preset_desc_custom
                }
            )

        rulesCard.removeAllViews()
        val inflater = LayoutInflater.from(ctx)
        rules.forEach { spec ->
            val row = inflater.inflate(R.layout.henshin_battery_saver_rule_row, rulesCard, false)
            row.findViewById<TextView>(R.id.bs_rule_title).setText(spec.titleRes)
            row.findViewById<TextView>(R.id.bs_rule_desc).setText(spec.descRes)
            val sw = row.findViewById<HenshinLiquidSwitch>(R.id.bs_rule_switch)
            val enabled =
                if (spec.isDim) {
                    val f = map[spec.key]?.toFloatOrNull() ?: 1.0f
                    f < 0.99f
                } else {
                    map[spec.key] == "true"
                }
            sw.isChecked = enabled
            sw.jumpDrawablesToCurrentState()
            row.setOnClickListener {
                val nextMap = readPolicyMap().toMutableMap()
                if (spec.isDim) {
                    if (enabled) nextMap[spec.key] = "1.0" else nextMap[spec.key] = "0.65"
                } else {
                    nextMap[spec.key] = (!enabled).toString()
                }
                writePolicyMap(nextMap)
                renderPolicies()
            }
            rulesCard.addView(row)
        }
    }

    private fun readPolicyMap(): Map<String, String> {
        val raw =
            Settings.Global.getString(
                requireContext().contentResolver,
                Settings.Global.BATTERY_SAVER_CONSTANTS,
            )
        if (raw.isNullOrBlank()) return emptyMap()
        val result = linkedMapOf<String, String>()
        raw.split(",").forEach { pair ->
            val idx = pair.indexOf('=')
            if (idx > 0) {
                result[pair.substring(0, idx).trim()] = pair.substring(idx + 1).trim()
            }
        }
        return result
    }

    private fun writePolicyMap(map: Map<String, String>) {
        val cr = requireContext().contentResolver
        if (map.isEmpty()) {
            Settings.Global.putString(cr, Settings.Global.BATTERY_SAVER_CONSTANTS, null)
        } else {
            val serialized = map.entries.joinToString(",") { "${it.key}=${it.value}" }
            Settings.Global.putString(cr, Settings.Global.BATTERY_SAVER_CONSTANTS, serialized)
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

        listOf(masterCard, scheduleCard, rulesCard).forEach { card ->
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

    private fun withAlpha(color: Int, factor: Float): Int {
        val alpha = (Color.alpha(color) * factor).toInt().coerceIn(0, 255)
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))
    }

    private companion object {
        const val KEY_DIM = "adjust_brightness_factor"
        const val KEY_NIGHT = "enable_night_mode"
        const val KEY_AOD = "disable_aod"
        const val KEY_VIB = "disable_vibration"
        const val KEY_ANIM = "disable_animation"
        const val KEY_BACKUP = "defer_full_backup"
        const val KEY_STANDBY = "force_all_apps_standby"
        const val KEY_BGCHECK = "force_background_check"

        val BALANCED_MAP =
            linkedMapOf(
                KEY_DIM to "0.8",
                KEY_NIGHT to "true",
                KEY_AOD to "true",
                KEY_VIB to "true",
                KEY_ANIM to "false",
                KEY_BACKUP to "true",
                KEY_STANDBY to "false",
                KEY_BGCHECK to "false",
            )

        val STRICT_MAP =
            linkedMapOf(
                KEY_DIM to "0.5",
                KEY_NIGHT to "true",
                KEY_AOD to "true",
                KEY_VIB to "true",
                KEY_ANIM to "true",
                KEY_BACKUP to "true",
                KEY_STANDBY to "true",
                KEY_BGCHECK to "true",
            )
    }
}
