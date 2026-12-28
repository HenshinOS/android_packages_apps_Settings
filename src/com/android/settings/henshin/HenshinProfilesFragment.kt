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
        glassObserver = HenshinCardMaterial.observe(requireContext(), Handler(Looper.getMainLooper())) {
            if (isAdded) applyLinkedGlassCards()
        }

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
        HenshinCardMaterial.applyCards(ctx, masterCard, listCard, actionsCard)
    }

    private fun withAlpha(color: Int, factor: Float): Int {
        val alpha = (Color.alpha(color) * factor).toInt().coerceIn(0, 255)
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))
    }
}
