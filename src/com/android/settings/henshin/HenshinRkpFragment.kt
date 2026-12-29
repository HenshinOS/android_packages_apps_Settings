/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.henshin

import android.app.Activity
import android.app.ActivityManager
import android.app.AlertDialog
import android.app.settings.SettingsEnums
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.database.ContentObserver
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemProperties
import android.provider.Settings
import android.security.trickystore.TrickyStoreService
import android.util.Base64
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.android.settings.R
import com.android.settings.core.InstrumentedFragment
import java.nio.charset.StandardCharsets
import java.text.DateFormat
import java.util.Date

/**
 * Native HenshinOS Remote Key Provisioning (Duck RKP) & Keystore2 fallback panel.
 */
class HenshinRkpFragment : InstrumentedFragment() {

    private lateinit var statusCard: LinearLayout
    private lateinit var statusPill: TextView
    private lateinit var statusSubtitle: TextView
    private lateinit var metaContainer: LinearLayout
    private lateinit var controlsCard: LinearLayout
    private lateinit var actionsCard: LinearLayout
    private lateinit var btnProvision: TextView
    private lateinit var btnImport: TextView
    private lateinit var btnTargets: TextView
    private lateinit var btnClear: TextView
    private lateinit var btnCopyDiag: TextView

    private val handler = Handler(Looper.getMainLooper())
    private var glassObserver: ContentObserver? = null
    private var settingsObserver: ContentObserver? = null
    private var lastDiagnostics: String = ""
    private var busyPolling = false

    private val pollRunnable =
        object : Runnable {
            override fun run() {
                if (!isAdded) return
                val busy = renderAll()
                if (busy) {
                    handler.postDelayed(this, 2000L)
                } else {
                    busyPolling = false
                }
            }
        }

    private val importKeyboxLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode != Activity.RESULT_OK) return@registerForActivityResult
            val uri = result.data?.data ?: return@registerForActivityResult
            try {
                val bytes =
                    requireContext().contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: throw IllegalStateException("Cannot read selected file")
                val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
                ActivityManager.getService().setDuckRkpImportedKeybox(encoded)
                toast(getString(R.string.henshin_rkp_import_ok))
            } catch (e: Exception) {
                toast(e.message ?: getString(R.string.henshin_rkp_import_fail))
            }
            renderAll()
        }

    override fun getMetricsCategory(): Int = SettingsEnums.SECURITY

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View = inflater.inflate(R.layout.henshin_rkp, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        activity?.title = getString(R.string.henshin_rkp_title)

        statusCard = view.findViewById(R.id.rkp_status_card)
        statusPill = view.findViewById(R.id.rkp_status_pill)
        statusSubtitle = view.findViewById(R.id.rkp_status_subtitle)
        metaContainer = view.findViewById(R.id.rkp_meta_container)
        controlsCard = view.findViewById(R.id.rkp_controls_card)
        actionsCard = view.findViewById(R.id.rkp_actions_card)
        btnProvision = view.findViewById(R.id.rkp_btn_provision)
        btnImport = view.findViewById(R.id.rkp_btn_import)
        btnTargets = view.findViewById(R.id.rkp_btn_targets)
        btnClear = view.findViewById(R.id.rkp_btn_clear)
        btnCopyDiag = view.findViewById(R.id.rkp_btn_copy_diag)

        applyLinkedGlassCards()
        glassObserver =
            HenshinCardMaterial.observe(requireContext(), handler) {
                if (isAdded) applyLinkedGlassCards()
            }

        val cr = requireContext().contentResolver
        settingsObserver =
            object : ContentObserver(handler) {
                override fun onChange(selfChange: Boolean) {
                    if (isAdded) renderAll()
                }
            }
        listOf(
                Settings.System.getUriFor(MASTER_KEY),
                Settings.Secure.getUriFor(Settings.Secure.SPOOF_DUCK_RKP_ENABLED),
                Settings.Secure.getUriFor(Settings.Secure.SPOOF_TRICKYSTORE_KEYBOX),
                Settings.Secure.getUriFor(Settings.Secure.SPOOF_TRICKYSTORE_TARGET),
            )
            .forEach { uri -> cr.registerContentObserver(uri, false, settingsObserver!!) }

        btnProvision.setOnClickListener {
            try {
                ActivityManager.getService().provisionDuckRkp()
                toast(getString(R.string.henshin_rkp_provisioning_started))
            } catch (e: Exception) {
                toast(e.message ?: getString(R.string.henshin_rkp_error_generic))
            }
            renderAll()
        }

        btnImport.setOnClickListener {
            val intent =
                Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                    putExtra(
                        Intent.EXTRA_MIME_TYPES,
                        arrayOf("text/xml", "application/xml", "application/octet-stream"),
                    )
                }
            importKeyboxLauncher.launch(intent)
        }

        btnTargets.setOnClickListener { showTargetsDialog() }

        btnClear.setOnClickListener {
            AlertDialog.Builder(requireContext())
                .setTitle(R.string.henshin_rkp_clear_title)
                .setMessage(R.string.henshin_rkp_clear_desc)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.henshin_rkp_action_clear) { _, _ ->
                    try {
                        ActivityManager.getService().setDuckRkpImportedKeybox("")
                        toast(getString(R.string.henshin_rkp_cleared))
                    } catch (e: Exception) {
                        toast(e.message ?: getString(R.string.henshin_rkp_error_generic))
                    }
                    renderAll()
                }
                .show()
        }

        btnCopyDiag.setOnClickListener {
            val cm = requireContext().getSystemService(ClipboardManager::class.java)
            cm?.setPrimaryClip(ClipData.newPlainText("Henshin RKP Diagnostics", lastDiagnostics))
            toast(getString(R.string.henshin_rkp_diag_copied))
        }

        renderAll()
    }

    override fun onResume() {
        super.onResume()
        renderAll()
    }

    override fun onDestroyView() {
        handler.removeCallbacks(pollRunnable)
        busyPolling = false
        glassObserver?.let { context?.contentResolver?.unregisterContentObserver(it) }
        glassObserver = null
        settingsObserver?.let { context?.contentResolver?.unregisterContentObserver(it) }
        settingsObserver = null
        super.onDestroyView()
    }

    private fun renderAll(): Boolean {
        val ctx = context ?: return false
        val cr = ctx.contentResolver
        val inflater = LayoutInflater.from(ctx)

        val state =
            try {
                ActivityManager.getService().duckRkpState ?: Bundle()
            } catch (e: Exception) {
                Bundle()
            }

        val available = state.getBoolean("available", false)
        val duckEnabled = state.getBoolean("enabled", false)
        val busy = state.getBoolean("busy", false)
        val imported = state.getBoolean("imported", false)
        val active = state.getBoolean("active", false)
        val keySource = state.getString("key_source") ?: "none"
        val certState = state.getString("certificate_state") ?: "no_key"
        val certCount = state.getInt("certificate_count", 0)
        val revStatus = state.getString("revocation_status") ?: "unknown"
        val expiresAt = state.getLong("expires_at", 0L)
        val stage = state.getString("stage") ?: "idle"
        val error = state.getString("error") ?: ""
        val httpStatus = state.getInt("last_http_status", 0)
        val backend = state.getString("backend") ?: ""
        lastDiagnostics = state.getString("diagnostics") ?: ""

        val masterDefault = if (SystemProperties.getBoolean(DEFAULT_PROP, true)) 1 else 0
        val masterEnabled = Settings.System.getInt(cr, MASTER_KEY, masterDefault) != 0

        val (pillText, pillColorRes, subtitleText) =
            when {
                busy -> Triple(
                    getString(R.string.henshin_rkp_state_busy),
                    R.color.henshin_icon_blue,
                    getString(R.string.henshin_rkp_sub_busy, stage),
                )
                imported && masterEnabled -> Triple(
                    getString(R.string.henshin_rkp_state_imported),
                    R.color.henshin_icon_indigo,
                    getString(R.string.henshin_rkp_sub_imported),
                )
                active -> Triple(
                    getString(R.string.henshin_rkp_state_active),
                    R.color.henshin_aurora_mint,
                    getString(R.string.henshin_rkp_sub_active),
                )
                !available -> Triple(
                    getString(R.string.henshin_rkp_state_unavailable),
                    R.color.henshin_icon_orange,
                    getString(R.string.henshin_rkp_sub_unavailable),
                )
                duckEnabled && error.isNotEmpty() -> Triple(
                    getString(R.string.henshin_rkp_state_error),
                    R.color.henshin_icon_red,
                    error,
                )
                else -> Triple(
                    getString(R.string.henshin_rkp_state_standby),
                    R.color.henshin_icon_gray,
                    getString(R.string.henshin_rkp_sub_standby),
                )
            }

        val pillColor = ContextCompat.getColor(ctx, pillColorRes)
        statusPill.text = pillText
        statusPill.setTextColor(
            if (ColorUtils.calculateLuminance(pillColor) > 0.48) Color.BLACK else Color.WHITE
        )
        statusPill.background =
            GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 999f
                setColor(pillColor)
            }
        statusSubtitle.text = subtitleText

        // Metadata rows
        metaContainer.removeAllViews()
        addMetaRow(
            getString(R.string.henshin_rkp_meta_hal),
            getString(
                if (available) R.string.henshin_rkp_hal_ready else R.string.henshin_rkp_hal_missing
            ),
        )
        addMetaRow(getString(R.string.henshin_rkp_meta_source), keySource)
        addMetaRow(
            getString(R.string.henshin_rkp_meta_certs),
            if (certCount > 0) "$certState ($certCount)" else certState,
        )
        addMetaRow(getString(R.string.henshin_rkp_meta_revocation), revStatus)
        if (expiresAt > 0L) {
            val formatted = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                .format(Date(expiresAt))
            addMetaRow(getString(R.string.henshin_rkp_meta_expiry), formatted)
        }
        if (backend.isNotEmpty()) {
            addMetaRow(getString(R.string.henshin_rkp_meta_backend), backend)
        }
        if (httpStatus > 0) {
            addMetaRow("HTTP", httpStatus.toString())
        }
        if (error.isNotEmpty()) {
            addMetaRow(getString(R.string.henshin_rkp_meta_error), error)
        }

        val rawTargets =
            Settings.Secure.getString(cr, Settings.Secure.SPOOF_TRICKYSTORE_TARGET)
                ?: TrickyStoreService.DEFAULT_TARGET_LIST
        val targetCount = rawTargets.lineSequence().map { it.trim() }.count { it.isNotEmpty() && !it.startsWith("#") }
        addMetaRow(getString(R.string.henshin_rkp_meta_targets), targetCount.toString())

        // Controls card
        controlsCard.removeAllViews()
        addSwitchRow(
            inflater,
            controlsCard,
            R.string.henshin_rkp_toggle_duck,
            R.string.henshin_rkp_toggle_duck_desc,
            duckEnabled,
            enabled = available && !imported,
        ) { next ->
            try {
                ActivityManager.getService().setDuckRkpEnabled(next)
            } catch (e: Exception) {
                toast(e.message ?: getString(R.string.henshin_rkp_error_generic))
            }
            renderAll()
        }
        addSwitchRow(
            inflater,
            controlsCard,
            R.string.henshin_rkp_toggle_fallback,
            R.string.henshin_rkp_toggle_fallback_desc,
            masterEnabled,
            enabled = true,
        ) { next ->
            Settings.System.putInt(cr, MASTER_KEY, if (next) 1 else 0)
            renderAll()
        }

        val canProvision = available && duckEnabled && masterEnabled && !imported && !busy
        btnProvision.isEnabled = canProvision
        btnProvision.alpha = if (canProvision) 1f else 0.45f
        val hasKey = imported || state.getBoolean("has_keybox", false)
        btnClear.isEnabled = hasKey
        btnClear.alpha = if (hasKey) 1f else 0.45f

        if (busy && !busyPolling) {
            busyPolling = true
            handler.postDelayed(pollRunnable, 2000L)
        }
        return busy
    }

    private fun addMetaRow(label: String, value: String) {
        val ctx = context ?: return
        val density = ctx.resources.displayMetrics.density
        val row =
            LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, (4 * density).toInt(), 0, (4 * density).toInt())
                gravity = Gravity.CENTER_VERTICAL
            }
        val tvLabel =
            TextView(ctx).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                text = label
                setTextColor(ContextCompat.getColor(ctx, R.color.henshin_detail))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            }
        val tvValue =
            TextView(ctx).apply {
                text = value
                setTextColor(ContextCompat.getColor(ctx, R.color.henshin_label))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            }
        row.addView(tvLabel)
        row.addView(tvValue)
        metaContainer.addView(row)
    }

    private fun addSwitchRow(
        inflater: LayoutInflater,
        container: LinearLayout,
        titleRes: Int,
        descRes: Int,
        checked: Boolean,
        enabled: Boolean,
        onToggle: (Boolean) -> Unit,
    ) {
        val row = inflater.inflate(R.layout.henshin_battery_saver_rule_row, container, false)
        row.findViewById<TextView>(R.id.bs_rule_title).setText(titleRes)
        row.findViewById<TextView>(R.id.bs_rule_desc).setText(descRes)
        val sw = row.findViewById<HenshinLiquidSwitch>(R.id.bs_rule_switch)
        sw.isChecked = checked
        sw.isEnabled = enabled
        sw.jumpDrawablesToCurrentState()
        row.isEnabled = enabled
        row.alpha = if (enabled) 1f else 0.5f
        if (enabled) {
            row.setOnClickListener {
                val next = !sw.isChecked
                sw.isChecked = next
                onToggle(next)
            }
        }
        container.addView(row)
    }

    private fun showTargetsDialog() {
        val ctx = context ?: return
        val cr = ctx.contentResolver
        val current =
            Settings.Secure.getString(cr, Settings.Secure.SPOOF_TRICKYSTORE_TARGET)
                ?: TrickyStoreService.DEFAULT_TARGET_LIST
        val input =
            EditText(ctx).apply {
                setText(current)
                minLines = 8
                maxLines = 14
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            }
        AlertDialog.Builder(ctx)
            .setTitle(R.string.henshin_rkp_action_targets)
            .setView(input)
            .setNeutralButton(R.string.henshin_rkp_targets_reset) { _, _ ->
                Settings.Secure.putString(
                    cr,
                    Settings.Secure.SPOOF_TRICKYSTORE_TARGET,
                    TrickyStoreService.DEFAULT_TARGET_LIST,
                )
                renderAll()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                Settings.Secure.putString(
                    cr,
                    Settings.Secure.SPOOF_TRICKYSTORE_TARGET,
                    input.text.toString(),
                )
                renderAll()
            }
            .show()
    }

    private fun applyLinkedGlassCards() {
        val ctx = context ?: return
        HenshinCardMaterial.applyCards(ctx, statusCard, controlsCard, actionsCard)
        HenshinCardMaterial.applyTiles(
            ctx,
            btnProvision,
            btnImport,
            btnTargets,
            btnClear,
            btnCopyDiag,
        )
    }

    private fun toast(msg: String) {
        context?.let { Toast.makeText(it, msg, Toast.LENGTH_SHORT).show() }
    }

    companion object {
        private const val MASTER_KEY = "spoof_trickystore_enabled"
        private const val DEFAULT_PROP = "ro.custom.spoof.trickystore"
    }
}
