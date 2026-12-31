/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.henshin

import android.app.settings.SettingsEnums
import android.content.Context
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.android.settings.R
import com.android.settings.dashboard.DashboardFragment
import com.android.settings.henshin.compose.GlassLight
import com.android.settings.henshin.compose.GlassLook
import com.android.settings.henshin.compose.GlassPresets
import com.android.settings.henshin.compose.GlassSmallStage
import com.android.settings.henshin.compose.GlassStage
import com.android.settings.henshin.compose.GlassTints
import com.android.settings.henshin.compose.GlassTone
import com.android.settings.spa.preference.ComposePreference
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the preset is called. */
@get:StringRes
internal val GlassPreset.label: Int
    get() =
        when (this) {
            GlassPreset.Liquid -> R.string.henshin_glass_preset_liquid
            GlassPreset.Vibrant -> R.string.henshin_glass_preset_vibrant
            GlassPreset.Gaussian -> R.string.henshin_glass_preset_gaussian
            GlassPreset.Custom -> R.string.henshin_glass_preset_custom
        }

/** The glass on the wallpaper of the user, and the few things about it that most want to change. */
open class HenshinGlassFragment : DashboardFragment() {
    protected val editor by lazy {
        HenshinGlassEditor(requireContext().applicationContext, ::onChange)
    }
    private var saving: Job? = null
    private var hasReset = false

    override fun getLogTag() = "HenshinGlass"

    override fun getMetricsCategory() = SettingsEnums.DISPLAY

    override fun getPreferenceScreenResId() = R.xml.henshin_glass_settings

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        super.onCreatePreferences(savedInstanceState, rootKey)
        setHasOptionsMenu(true)
        card("henshin_glass_presets") { GlassPresets(editor) }
        card("henshin_glass_look") { GlassLook(editor) }
        card("henshin_glass_tints") { GlassTints(editor) }
    }

    protected fun card(key: String, content: @Composable () -> Unit) {
        findPreference<ComposePreference>(key)?.setContent(content)
    }

    @Composable protected open fun Preview() = GlassStage(editor)

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View =
        HenshinPinnedPreview.above(super.onCreateView(inflater, container, savedInstanceState)) {
            Preview()
        }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        HenshinPinnedPreview.clipList(view, listView)
    }

    override fun onStart() {
        super.onStart()
        // The other page may have changed it.
        editor.read()
        activity?.invalidateOptionsMenu()
        lifecycleScope.launch {
            val context = requireContext().applicationContext
            val size = (ICON * resources.displayMetrics.density).roundToInt()
            withContext(Dispatchers.IO) {
                if (editor.icons.isEmpty()) editor.icons = HenshinGlassWallpaper.icons(context, size)
                editor.picture = HenshinGlassWallpaper.of(context)
            }
        }
    }

    override fun onStop() {
        if (saving?.isActive == true) {
            saving?.cancel()
            editor.save()
        }
        super.onStop()
    }

    /** The whole system draws its glass again, which is too much for each step of a slider. */
    private fun onChange() {
        if (hasReset != editor.isChanged) activity?.invalidateOptionsMenu()
        if (saving?.isActive == true) return
        saving =
            lifecycleScope.launch {
                delay(SAVE_MILLIS)
                editor.save()
            }
    }

    override fun onCreateOptionsMenu(menu: Menu, inflater: MenuInflater) {
        super.onCreateOptionsMenu(menu, inflater)
        hasReset = editor.isChanged
        if (!hasReset) return
        val item = menu.add(R.string.henshin_glass_reset)
        // Android would write the title itself in capitals.
        item.setActionView(R.layout.henshin_toolbar_text)
        item.setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
        val button = item.actionView as TextView
        button.setText(R.string.henshin_glass_reset)
        button.setOnClickListener { editor.choose(editor.base ?: GlassPreset.Liquid) }
    }

    companion object {
        private const val SAVE_MILLIS = 250L
        private const val ICON = 46

        /** The saved style, or the old intensity as the blur until a style is saved once. */
        fun readStyle(context: Context): GlassStyle {
            val text = Settings.Secure.getString(context.contentResolver, GlassStyle.KEY)
            if (!text.isNullOrBlank()) return GlassStyle.parse(text)
            val intensity = HenshinGlassIntensity.read(context)
            return GlassStyle.ofBlur(
                HenshinGlassIntensity.frost(intensity),
                isUsual = intensity == HenshinGlassIntensity.DEFAULT,
            )
        }

        /** Writes the style and the blur as the old intensity, so older readers stay in step. */
        fun save(context: Context, style: GlassStyle) {
            Settings.Secure.putString(context.contentResolver, GlassStyle.KEY, style.toText())
            HenshinGlassIntensity.save(context, HenshinGlassIntensity.intensity(style.blur))
        }
    }
}

/** What only few want to change, on a page of its own. */
class HenshinGlassTuneFragment : HenshinGlassFragment() {
    override fun getPreferenceScreenResId() = R.xml.henshin_glass_tune

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        super.onCreatePreferences(savedInstanceState, rootKey)
        card("henshin_glass_tone") { GlassTone(editor) }
        card("henshin_glass_light") { GlassLight(editor) }
    }

    @Composable override fun Preview() = GlassSmallStage(editor)
}

/** What both pages edit, shared by every card and the preview. */
class HenshinGlassEditor(private val context: Context, private val onChange: () -> Unit) {
    var style by mutableStateOf(GlassStyle.Liquid)
        private set

    /** The preset from which the user started, or null if that is not known. */
    var base by mutableStateOf<GlassPreset?>(null)
        private set

    var picture by mutableStateOf<HenshinGlassWallpaper?>(null)
    var icons by mutableStateOf(emptyList<android.graphics.Bitmap>())

    init {
        read()
    }

    /** Whether there is anything to take back. */
    val isChanged: Boolean
        get() = style.preset != (base ?: GlassPreset.Liquid)

    fun read() {
        val saved = HenshinGlassFragment.readStyle(context)
        base =
            when (val preset = saved.preset) {
                GlassPreset.Custom ->
                    HenshinGlassIntensity.preferences(context).getString(BASE, null)?.let { key ->
                        GlassPreset.entries.firstOrNull { it.key == key }
                    }
                else -> preset
            }
        style = saved.asClear()
    }

    fun choose(preset: GlassPreset) {
        base = preset
        change(GlassStyle.preset(preset.key))
    }

    fun change(style: GlassStyle) {
        if (style == this.style) return
        this.style = style
        onChange()
    }

    fun save() {
        HenshinGlassIntensity.preferences(context).edit().putString(BASE, base?.key).apply()
        HenshinGlassFragment.save(context, style)
    }

    private companion object {
        const val BASE = "glass_base"
    }
}
