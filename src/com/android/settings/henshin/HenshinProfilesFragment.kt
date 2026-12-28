/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.henshin

import android.app.AlertDialog
import android.app.settings.SettingsEnums
import android.content.Intent
import android.database.ContentObserver
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.android.settings.R
import com.android.settings.core.InstrumentedFragment
import lineageos.app.Profile
import lineageos.app.ProfileManager
import lineageos.providers.LineageSettings

/**
 * Native HenshinOS System Profiles screen replacing LineageParts ProfilesSettings list.
 *
 * Uses [ProfileManager] directly for live activation and status while linking trigger/rule editing
 * when needed.
 */
class HenshinProfilesFragment : InstrumentedFragment() {

    private lateinit var masterCard: LinearLayout
    private lateinit var listCard: LinearLayout
    private lateinit var actionsCard: LinearLayout
    private lateinit var masterStatus: TextView
    private lateinit var masterSwitch: HenshinLiquidSwitch
    private lateinit var editAction: View
    private lateinit var resetAction: View

    private var profileManager: ProfileManager? = null
    private var glassObserver: ContentObserver? = null
    private var updatingSwitch = false

    override fun getMetricsCategory(): Int = SettingsEnums.SETTINGS_SYSTEM_CATEGORY

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View = inflater.inflate(R.layout.henshin_profiles, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        activity?.title = getString(R.string.henshin_profiles_title)

        val ctx = requireContext()
        profileManager = runCatching { ProfileManager.getInstance(ctx) }.getOrNull()

        masterCard = view.findViewById(R.id.prof_master_card)
        listCard = view.findViewById(R.id.prof_list_card)
        actionsCard = view.findViewById(R.id.prof_actions_card)
        masterStatus = view.findViewById(R.id.prof_master_status)
        masterSwitch = view.findViewById(R.id.prof_master_switch)
        editAction = view.findViewById(R.id.prof_action_edit)
        resetAction = view.findViewById(R.id.prof_action_reset)

        applyLinkedGlassCards()
        val observer =
            object : ContentObserver(Handler(Looper.getMainLooper())) {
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

        masterSwitch.setOnCheckedChangeListener { _, isChecked ->
            if (updatingSwitch) return@setOnCheckedChangeListener
            LineageSettings.System.putInt(
                ctx.contentResolver,
                LineageSettings.System.SYSTEM_PROFILES_ENABLED,
                if (isChecked) 1 else 0,
            )
            renderAll()
        }

        editAction.setOnClickListener {
            val intent = Intent("org.lineageos.lineageparts.PROFILES_SETTINGS")
            runCatching { startActivity(intent) }
        }

        resetAction.setOnClickListener {
            AlertDialog.Builder(ctx)
                .setTitle(R.string.henshin_prof_reset)
                .setMessage(R.string.henshin_prof_reset_confirm)
                .setPositiveButton(android.R.string.ok) { _, _ ->
                    profileManager?.resetAll()
                    Toast.makeText(ctx, R.string.henshin_prof_reset_done, Toast.LENGTH_SHORT).show()
                    renderAll()
                }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
        }

        renderAll()
    }

    override fun onResume() {
        super.onResume()
        renderAll()
    }

    override fun onDestroyView() {
        glassObserver?.let { context?.contentResolver?.unregisterContentObserver(it) }
        glassObserver = null
        super.onDestroyView()
    }

    private fun renderAll() {
        val ctx = context ?: return
        val enabled =
            LineageSettings.System.getInt(
                ctx.contentResolver,
                LineageSettings.System.SYSTEM_PROFILES_ENABLED,
                1,
            ) == 1

        updatingSwitch = true
        masterSwitch.isChecked = enabled
        masterSwitch.jumpDrawablesToCurrentState()
        updatingSwitch = false

        masterStatus.text =
            getString(
                if (enabled) R.string.henshin_prof_master_on else R.string.henshin_prof_master_off
            )

        listCard.removeAllViews()
        val pm = profileManager ?: return
        val profiles = pm.profiles ?: emptyArray()
        val activeUuid = pm.activeProfile?.uuid
        val inflater = LayoutInflater.from(ctx)
        val badgeColor = ContextCompat.getColor(ctx, R.color.henshin_aurora_mint)
        val badgeText =
            if (ColorUtils.calculateLuminance(badgeColor) > 0.45) Color.BLACK else Color.WHITE
        val density = ctx.resources.displayMetrics.density

        listCard.alpha = if (enabled) 1f else 0.5f

        for (profile in profiles) {
            val row = inflater.inflate(R.layout.henshin_profile_row, listCard, false)
            row.findViewById<TextView>(R.id.prof_row_name).text = profile.name
            val triggers =
                profile.getTriggersFromType(Profile.TriggerType.WIFI).size +
                    profile.getTriggersFromType(Profile.TriggerType.BLUETOOTH).size
            row.findViewById<TextView>(R.id.prof_row_meta).text =
                if (triggers > 0) getString(R.string.henshin_prof_triggers, triggers)
                else getString(R.string.henshin_prof_no_triggers)

            val badge = row.findViewById<TextView>(R.id.prof_row_badge)
            if (enabled && profile.uuid == activeUuid) {
                badge.visibility = View.VISIBLE
                badge.setTextColor(badgeText)
                badge.background =
                    GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = 999f * density
                        setColor(badgeColor)
                    }
            } else {
                badge.visibility = View.GONE
            }

            row.isEnabled = enabled
            row.setOnClickListener {
                if (!enabled) return@setOnClickListener
                pm.setActiveProfile(profile.uuid)
                renderAll()
            }
            listCard.addView(row)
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

        listOf(masterCard, listCard, actionsCard).forEach { card ->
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
}
