/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.henshin

import android.app.AlertDialog
import android.app.settings.SettingsEnums
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import androidx.preference.ListPreference
import androidx.preference.TwoStatePreference
import com.android.settings.R
import com.android.settings.dashboard.DashboardFragment
import com.android.settings.henshin.compose.IconShapes
import com.android.settings.henshin.compose.LockscreenStrip
import com.android.settings.henshin.compose.SystemColors
import com.android.settings.henshin.compose.WallpaperPreviews
import com.android.settings.search.BaseSearchIndexProvider
import com.android.settings.spa.preference.ComposePreference
import com.android.settingslib.search.SearchIndexable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the page of the wallpaper and the style shows. */
class HenshinWallpaperState {
    var lockscreens by mutableStateOf(emptyList<HenshinLockscreen>())
    var homeWallpaper by mutableStateOf<Bitmap?>(null)
    var homeIcons by mutableStateOf<Bitmap?>(null)
    var shapes by mutableStateOf(emptyList<HenshinIconShape>())
    /** Null while the color comes from the wallpaper. */
    var color by mutableStateOf<Int?>(null)
}

/** Wallpapers, colors, the lock screens and the look of the home screen on one page. */
@SearchIndexable
class HenshinWallpaperFragment : DashboardFragment() {
    private val state = HenshinWallpaperState()
    private val lockscreens by lazy { HenshinLockscreens(requireContext().applicationContext) }
    private val home by lazy { HenshinHomeStyle(requireContext().applicationContext) }
    private val color by lazy { HenshinSystemColor(requireContext()) }
    private var loading: Job? = null
    private var question: AlertDialog? = null

    override fun getLogTag() = "HenshinWallpaper"

    override fun getMetricsCategory() = SettingsEnums.DISPLAY

    override fun getPreferenceScreenResId() = R.xml.henshin_wallpaper

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        super.onCreatePreferences(savedInstanceState, rootKey)
        card("henshin_wallpaper_previews") {
            WallpaperPreviews(
                state,
                onLock = { open(HenshinLockscreens.editor()) },
                onHome = { open(HenshinLockscreens.editor("home")) },
                onChange = ::askWhere,
            )
        }
        card("henshin_wallpaper_colors") {
            SystemColors(HenshinSystemColor.PRESETS, state.color, ::choose)
        }
        card("henshin_wallpaper_lockscreens") {
            LockscreenStrip(
                state.lockscreens,
                onUse = { lockscreen ->
                    if (lockscreen.isUsed) open(HenshinLockscreens.editor())
                    else change { lockscreens.use(lockscreen.id) }
                },
                onNew = { open(HenshinLockscreens.editor("new")) },
            )
        }
        card("henshin_wallpaper_shapes") {
            IconShapes(state.shapes) { shape ->
                state.shapes = state.shapes.map { it.copy(isChosen = it.key == shape.key) }
                change { home.setShape(shape.key) }
            }
        }
        switch(KEY_FROM_WALLPAPER).setOnPreferenceChangeListener { _, isOn ->
            choose(if (isOn as Boolean) null else HenshinSystemColor.PRESETS.first())
            true
        }
        switch(KEY_THEMED).setOnPreferenceChangeListener { _, isOn ->
            change { home.setOn(HenshinHomeStyle.THEMED_ICONS, isOn as Boolean) }
            true
        }
        switch(KEY_LABELS).setOnPreferenceChangeListener { _, isOn ->
            change { home.setOn(HenshinHomeStyle.LABELS_HIDDEN, !(isOn as Boolean)) }
            true
        }
        switch(KEY_DIM).setOnPreferenceChangeListener { _, isOn ->
            val value = if (isOn as Boolean) 1 else 0
            Settings.Secure.putInt(requireContext().contentResolver, KEY_DIM, value)
            true
        }
        grid.setOnPreferenceChangeListener { _, key ->
            change { home.setGrid(key as String) }
            true
        }
    }

    private fun card(key: String, content: @Composable () -> Unit) {
        requireNotNull(findPreference<ComposePreference>(key)).setContent(content)
    }

    private fun switch(key: String) = requireNotNull(findPreference<TwoStatePreference>(key))

    private val grid
        get() = requireNotNull(findPreference<ListPreference>("henshin_home_grid"))

    override fun onStart() {
        super.onStart()
        readColor()
        switch(KEY_DIM).isChecked =
            Settings.Secure.getInt(requireContext().contentResolver, KEY_DIM, 0) != 0
        change {}
    }

    override fun onStop() {
        question?.dismiss()
        question = null
        super.onStop()
    }

    /** Does something that takes a moment, and shows the result. */
    private fun change(what: () -> Unit) {
        val before = loading
        loading =
            lifecycleScope.launch {
                // One after the other, or an old picture could come after the new one.
                before?.join()
                withContext(Dispatchers.IO) { what() }
                load()
            }
    }

    private suspend fun load() {
        val metrics = resources.displayMetrics
        val width = metrics.widthPixels * 2 / 5
        withContext(Dispatchers.IO) {
            val shapes = home.shapes()
            val grids = home.grids()
            val isThemed = home.isOn(HenshinHomeStyle.THEMED_ICONS)
            val isHidden = home.isOn(HenshinHomeStyle.LABELS_HIDDEN)
            withContext(Dispatchers.Main) { showHome(shapes, grids, isThemed, isHidden) }
            state.lockscreens = lockscreens.all(width)
            state.homeWallpaper = lockscreens.home(width)
            state.homeIcons = home.picture(metrics.widthPixels, metrics.heightPixels)
        }
    }

    private fun showHome(
        shapes: List<HenshinIconShape>,
        grids: List<HenshinHomeGrid>,
        isThemed: Boolean?,
        isHidden: Boolean?,
    ) {
        if (context == null) return
        state.shapes = shapes
        requireNotNull(findPreference<ComposePreference>("henshin_wallpaper_shapes")).isVisible =
            shapes.isNotEmpty()
        switch(KEY_THEMED).apply {
            isVisible = isThemed != null
            isChecked = isThemed == true
        }
        switch(KEY_LABELS).apply {
            isVisible = isHidden != null
            isChecked = isHidden == false
        }
        grid.apply {
            isVisible = grids.isNotEmpty()
            entries =
                grids
                    .map { getString(R.string.henshin_home_grid_size, it.columns, it.rows) }
                    .toTypedArray()
            entryValues = grids.map { it.key }.toTypedArray()
            value = grids.firstOrNull { it.isChosen }?.key
        }
        requireNotNull(findPreference<androidx.preference.Preference>("henshin_home_category"))
            .isVisible = shapes.isNotEmpty() || grids.isNotEmpty()
    }

    private fun choose(preset: Int?) {
        color.chosen = preset
        readColor()
    }

    private fun readColor() {
        state.color = color.chosen
        switch(KEY_FROM_WALLPAPER).isChecked = state.color == null
    }

    private fun open(intent: Intent) = startActivity(intent)

    private fun askWhere() {
        val names =
            arrayOf(
                getString(R.string.henshin_wallpaper_lock),
                getString(R.string.henshin_wallpaper_home),
            )
        question =
            AlertDialog.Builder(requireContext())
                .setTitle(R.string.henshin_wallpaper_change)
                .setItems(names) { _, index ->
                    open(HenshinLockscreens.editor(if (index == 1) "home" else null))
                }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
    }

    companion object {
        private const val KEY_FROM_WALLPAPER = "henshin_wallpaper_color_source"
        private const val KEY_THEMED = "henshin_home_themed_icons"
        private const val KEY_LABELS = "henshin_home_labels"
        /** Also the name of the setting, which SystemUI follows. */
        private const val KEY_DIM = "henshin_wallpaper_dim"

        /** Whether this page is there instead of the wallpaper app of Android. */
        @JvmStatic
        fun isEnabled(context: Context): Boolean =
            HenshinPages.isEnabled(context) && HenshinLockscreens.isThere(context)

        @JvmField
        val SEARCH_INDEX_DATA_PROVIDER: BaseSearchIndexProvider =
            object : BaseSearchIndexProvider(R.xml.henshin_wallpaper) {
                override fun isPageSearchEnabled(context: Context) = isEnabled(context)
            }
    }
}
