/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.henshin

import android.app.settings.SettingsEnums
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
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.android.settings.R
import com.android.settings.core.InstrumentedFragment
import lineageos.providers.LineageSettings

/**
 * Native HenshinOS Buttons & Gestures screen replacing LineageParts ButtonSettings.
 *
 * Includes multi-device 3-finger swipe screenshot and Hide IME Space controls backed directly by
 * frameworks/base services, plus power torch and volume key actions via LineageSettings.
 */
class HenshinButtonsFragment : InstrumentedFragment() {

    private lateinit var gesturesCard: LinearLayout
    private lateinit var sidebarCard: LinearLayout
    private lateinit var powerCard: LinearLayout
    private lateinit var powerTorchSlot: LinearLayout
    private lateinit var volumeCard: LinearLayout
    private lateinit var timeoutLabel: View
    private lateinit var timeoutRow: View
    private lateinit var to0: TextView
    private lateinit var to60: TextView
    private lateinit var to120: TextView
    private lateinit var to300: TextView

    private var glassObserver: ContentObserver? = null
    private var secureObserver: ContentObserver? = null
    private var ignoreSecureSwitch: HenshinLiquidSwitch? = null

    override fun getMetricsCategory(): Int = SettingsEnums.SETTINGS_SYSTEM_CATEGORY

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View = inflater.inflate(R.layout.henshin_buttons, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        activity?.title = getString(R.string.henshin_buttons_title)

        gesturesCard = view.findViewById(R.id.btn_gestures_card)
        sidebarCard = view.findViewById(R.id.btn_sidebar_card)
        powerCard = view.findViewById(R.id.btn_power_card)
        powerTorchSlot = view.findViewById(R.id.btn_power_torch_slot)
        volumeCard = view.findViewById(R.id.btn_volume_card)
        timeoutLabel = view.findViewById(R.id.btn_torch_timeout_label)
        timeoutRow = view.findViewById(R.id.btn_torch_timeout_row)
        to0 = view.findViewById(R.id.btn_to_0)
        to60 = view.findViewById(R.id.btn_to_60)
        to120 = view.findViewById(R.id.btn_to_120)
        to300 = view.findViewById(R.id.btn_to_300)

        applyLinkedGlassCards()
        glassObserver = HenshinCardMaterial.observe(requireContext(), Handler(Looper.getMainLooper())) {
            if (isAdded) applyLinkedGlassCards()
        }

        listOf(to0 to 0, to60 to 60, to120 to 120, to300 to 300).forEach { (chip, sec) ->
            chip.setOnClickListener {
                LineageSettings.System.putInt(
                    requireContext().contentResolver,
                    LineageSettings.System.TORCH_LONG_PRESS_POWER_TIMEOUT,
                    sec,
                )
                renderTimeoutChips()
            }
        }

        val handler = Handler(Looper.getMainLooper())
        secureObserver =
            object : ContentObserver(handler) {
                override fun onChange(selfChange: Boolean) {
                    val ctx = context ?: return
                    val enabled =
                        Settings.Secure.getInt(
                            ctx.contentResolver,
                            Settings.Secure.DISABLE_SECURE_WINDOWS,
                            0,
                        ) != 0
                    ignoreSecureSwitch?.let { sw ->
                        if (sw.isChecked != enabled) {
                            sw.isChecked = enabled
                        }
                    }
                }
            }
        requireContext().contentResolver.registerContentObserver(
            Settings.Secure.getUriFor(Settings.Secure.DISABLE_SECURE_WINDOWS),
            false,
            secureObserver!!,
        )

        renderAll()
    }

    override fun onDestroyView() {
        glassObserver?.let { context?.contentResolver?.unregisterContentObserver(it) }
        glassObserver = null
        secureObserver?.let { context?.contentResolver?.unregisterContentObserver(it) }
        secureObserver = null
        ignoreSecureSwitch = null
        super.onDestroyView()
    }

    private fun renderAll() {
        val ctx = context ?: return
        val cr = ctx.contentResolver
        val inflater = LayoutInflater.from(ctx)

        // Gestures & Keyboard Card
        gesturesCard.removeAllViews()
        val threeFingerEnabled = Settings.System.getInt(cr, KEY_THREE_FINGER, 0) == 1
        addSwitchRow(
            inflater,
            gesturesCard,
            R.string.henshin_btn_three_finger,
            R.string.henshin_btn_three_finger_desc,
            threeFingerEnabled,
        ) { next ->
            Settings.System.putInt(cr, KEY_THREE_FINGER, if (next) 1 else 0)
            renderAll()
        }
        if (threeFingerEnabled) {
            addSwitchRow(
                inflater,
                gesturesCard,
                R.string.henshin_btn_three_finger_land,
                R.string.henshin_btn_three_finger_land_desc,
                Settings.System.getInt(cr, KEY_THREE_FINGER_LAND, 1) == 1,
            ) { next ->
                Settings.System.putInt(cr, KEY_THREE_FINGER_LAND, if (next) 1 else 0)
            }
        }
        addSwitchRow(
            inflater,
            gesturesCard,
            R.string.henshin_btn_hide_ime,
            R.string.henshin_btn_hide_ime_desc,
            Settings.Secure.getInt(cr, KEY_HIDE_IME_SPACE, 0) == 1,
        ) { next ->
            Settings.Secure.putInt(cr, KEY_HIDE_IME_SPACE, if (next) 1 else 0)
        }
        ignoreSecureSwitch =
            addSwitchRow(
                inflater,
                gesturesCard,
                R.string.henshin_ignore_secure_title,
                R.string.henshin_ignore_secure_desc,
                Settings.Secure.getInt(cr, Settings.Secure.DISABLE_SECURE_WINDOWS, 0) != 0,
            ) { next ->
                Settings.Secure.putInt(
                    cr,
                    Settings.Secure.DISABLE_SECURE_WINDOWS,
                    if (next) 1 else 0,
                )
            }

        // Sidebar Card
        sidebarCard.removeAllViews()
        val sidebarEnabled = Settings.Secure.getInt(cr, KEY_SIDEBAR, 1) == 1
        addSwitchRow(
            inflater,
            sidebarCard,
            R.string.henshin_btn_sidebar,
            R.string.henshin_btn_sidebar_desc,
            sidebarEnabled,
        ) { next ->
            Settings.Secure.putInt(cr, KEY_SIDEBAR, if (next) 1 else 0)
            renderAll()
        }
        if (sidebarEnabled) {
            addSwitchRow(
                inflater,
                sidebarCard,
                R.string.henshin_btn_sidebar_left,
                R.string.henshin_btn_sidebar_left_desc,
                Settings.Secure.getInt(cr, KEY_SIDEBAR_LEFT, 0) == 1,
            ) { next ->
                Settings.Secure.putInt(cr, KEY_SIDEBAR_LEFT, if (next) 1 else 0)
            }
        }

        // Power Button Card
        powerTorchSlot.removeAllViews()
        val torchEnabled =
            LineageSettings.System.getInt(
                cr,
                LineageSettings.System.TORCH_LONG_PRESS_POWER_GESTURE,
                0,
            ) == 1
        addSwitchRow(
            inflater,
            powerTorchSlot,
            R.string.henshin_btn_power_torch,
            R.string.henshin_btn_power_torch_desc,
            torchEnabled,
        ) { next ->
            LineageSettings.System.putInt(
                cr,
                LineageSettings.System.TORCH_LONG_PRESS_POWER_GESTURE,
                if (next) 1 else 0,
            )
            renderAll()
        }
        timeoutLabel.visibility = if (torchEnabled) View.VISIBLE else View.GONE
        timeoutRow.visibility = if (torchEnabled) View.VISIBLE else View.GONE
        if (torchEnabled) renderTimeoutChips()

        // Volume Keys Card
        volumeCard.removeAllViews()
        addSwitchRow(
            inflater,
            volumeCard,
            R.string.henshin_btn_vol_music,
            R.string.henshin_btn_vol_music_desc,
            LineageSettings.System.getInt(cr, LineageSettings.System.VOLBTN_MUSIC_CONTROLS, 0) == 1,
        ) { next ->
            LineageSettings.System.putInt(
                cr,
                LineageSettings.System.VOLBTN_MUSIC_CONTROLS,
                if (next) 1 else 0,
            )
        }
        addSwitchRow(
            inflater,
            volumeCard,
            R.string.henshin_btn_vol_wake,
            R.string.henshin_btn_vol_wake_desc,
            LineageSettings.System.getInt(cr, LineageSettings.System.VOLUME_WAKE_SCREEN, 0) == 1,
        ) { next ->
            LineageSettings.System.putInt(
                cr,
                LineageSettings.System.VOLUME_WAKE_SCREEN,
                if (next) 1 else 0,
            )
        }
        addSwitchRow(
            inflater,
            volumeCard,
            R.string.henshin_btn_vol_swap,
            R.string.henshin_btn_vol_swap_desc,
            LineageSettings.System.getInt(
                cr,
                LineageSettings.System.SWAP_VOLUME_KEYS_ON_ROTATION,
                0,
            ) == 1,
        ) { next ->
            LineageSettings.System.putInt(
                cr,
                LineageSettings.System.SWAP_VOLUME_KEYS_ON_ROTATION,
                if (next) 1 else 0,
            )
        }
    }

    private fun addSwitchRow(
        inflater: LayoutInflater,
        container: LinearLayout,
        titleRes: Int,
        descRes: Int,
        checked: Boolean,
        onToggle: (Boolean) -> Unit,
    ): HenshinLiquidSwitch {
        val row = inflater.inflate(R.layout.henshin_battery_saver_rule_row, container, false)
        row.findViewById<TextView>(R.id.bs_rule_title).setText(titleRes)
        row.findViewById<TextView>(R.id.bs_rule_desc).setText(descRes)
        val sw = row.findViewById<HenshinLiquidSwitch>(R.id.bs_rule_switch)
        sw.isChecked = checked
        sw.jumpDrawablesToCurrentState()
        row.setOnClickListener {
            val next = !sw.isChecked
            sw.isChecked = next
            onToggle(next)
        }
        container.addView(row)
        return sw
    }

    private fun renderTimeoutChips() {
        val ctx = context ?: return
        val current =
            LineageSettings.System.getInt(
                ctx.contentResolver,
                LineageSettings.System.TORCH_LONG_PRESS_POWER_TIMEOUT,
                0,
            )
        val activeColor = ContextCompat.getColor(ctx, R.color.henshin_aurora_mint)
        val activeText =
            if (ColorUtils.calculateLuminance(activeColor) > 0.45) Color.BLACK else Color.WHITE
        val defaultText = ContextCompat.getColor(ctx, R.color.henshin_label)
        val density = ctx.resources.displayMetrics.density

        listOf(to0 to 0, to60 to 60, to120 to 120, to300 to 300).forEach { (chip, sec) ->
            if (sec == current) {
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
    }

    private fun applyLinkedGlassCards() {
        val ctx = context ?: return
        HenshinCardMaterial.applyCards(ctx, gesturesCard, sidebarCard, powerCard, volumeCard)
    }

    private fun withAlpha(color: Int, factor: Float): Int {
        val alpha = (Color.alpha(color) * factor).toInt().coerceIn(0, 255)
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))
    }

    companion object {
        const val KEY_THREE_FINGER = "henshin_three_finger_screenshot"
        const val KEY_THREE_FINGER_LAND = "henshin_three_finger_screenshot_landscape"
        const val KEY_SIDEBAR = "henshin_sidebar"
        const val KEY_SIDEBAR_LEFT = "henshin_sidebar_left"
        const val KEY_HIDE_IME_SPACE = "henshin_hide_ime_space"
    }
}
