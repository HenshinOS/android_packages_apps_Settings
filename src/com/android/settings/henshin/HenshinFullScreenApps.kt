/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.henshin

import android.app.settings.SettingsEnums
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceScreen
import androidx.preference.SwitchPreferenceCompat
import com.android.settings.R
import com.android.settings.Utils
import com.android.settings.core.BasePreferenceController
import com.android.settings.dashboard.DashboardFragment
import com.android.settings.henshin.compose.FullScreenAppsArt
import com.android.settings.search.BaseSearchIndexProvider
import com.android.settings.spa.preference.ComposePreference
import com.android.settingslib.search.SearchIndexable
import com.android.settingslib.utils.ThreadUtils
import lineageos.providers.LineageSettings

/** The apps that have to fill the screen although they do not know screens this long. */
object HenshinFullScreenApps {
    /** @param canFill false when black bars are left without help */
    class App(val name: String, val label: String, val icon: Drawable?, val canFill: Boolean)

    fun isSupported(context: Context) =
        HenshinPages.isEnabled(context) &&
            context.resources.getBoolean(
                org.lineageos.platform.internal.R.bool.config_haveHigherAspectRatioScreen
            )

    fun forced(context: Context): Set<String> =
        LineageSettings.System.getString(context.contentResolver, KEY)
            .orEmpty()
            .split(SEPARATOR)
            .filter { it.isNotEmpty() }
            .toSet()

    fun force(context: Context, name: String, isForced: Boolean) {
        val apps = if (isForced) forced(context) + name else forced(context) - name
        LineageSettings.System.putString(
            context.contentResolver,
            KEY,
            apps.joinToString(SEPARATOR),
        )
    }

    /** The apps of the launcher. It takes a while, so not on the main thread. */
    fun load(context: Context): List<App> {
        val packages = context.packageManager
        val bounds =
            requireNotNull(context.getSystemService(WindowManager::class.java))
                .maximumWindowMetrics
                .bounds
        val screen =
            maxOf(bounds.width(), bounds.height()).toFloat() / minOf(bounds.width(), bounds.height())
        return packages
            .queryIntentActivities(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),
                PackageManager.ResolveInfoFlags.of(0),
            )
            .map { it.activityInfo }
            .groupBy { it.packageName }
            .map { (name, activities) ->
                val app = activities.first().applicationInfo
                App(
                    name,
                    app.loadLabel(packages).toString(),
                    Utils.getBadgedIcon(context, app),
                    activities.none { it.leavesBars(screen) },
                )
            }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
    }

    /** Apps for Android 7 and older stop at a ratio of their time. Newer ones may name a limit. */
    private fun ActivityInfo.leavesBars(screen: Float): Boolean =
        if (applicationInfo.targetSdkVersion < Build.VERSION_CODES.O) {
            true
        } else {
            maxAspectRatio > 1f && maxAspectRatio < screen && !ActivityInfo.isResizeableMode(resizeMode)
        }

    private const val KEY = LineageSettings.System.LONG_SCREEN_APPS
    private const val SEPARATOR = ","
}

@SearchIndexable
class HenshinFullScreenAppsFragment : DashboardFragment() {
    override fun getLogTag() = "HenshinFullScreenApps"

    override fun getMetricsCategory() = SettingsEnums.MANAGE_APPLICATIONS

    override fun getPreferenceScreenResId() = R.xml.henshin_full_screen_apps

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        super.onCreatePreferences(savedInstanceState, rootKey)
        requireNotNull(findPreference<ComposePreference>("henshin_full_screen_art")).setContent {
            FullScreenAppsArt()
        }
    }

    override fun onResume() {
        super.onResume()
        val context = requireContext()
        ThreadUtils.postOnBackgroundThread {
            val apps = HenshinFullScreenApps.load(context)
            ThreadUtils.postOnMainThread { if (isAdded) show(apps) }
        }
    }

    private fun show(apps: List<HenshinFullScreenApps.App>) {
        val forced = HenshinFullScreenApps.forced(requireContext())
        // An app stays in the list as long as its switch is on.
        val (old, full) = apps.partition { !it.canFill || it.name in forced }
        requireNotNull(findPreference<PreferenceCategory>("henshin_full_screen_old")).apply {
            removeAll()
            isVisible = old.isNotEmpty()
            old.forEachIndexed { index, app -> addPreference(row(app, app.name in forced, index)) }
        }
        requireNotNull(findPreference<Preference>("henshin_full_screen_note"))
            .setTitle(
                if (old.isEmpty()) R.string.henshin_full_screen_none
                else R.string.henshin_full_screen_note
            )
        requireNotNull(findPreference<HenshinValuePreference>("henshin_full_screen_count")).value =
            resources.getQuantityString(R.plurals.henshin_full_screen_count, full.size, full.size)
        requireNotNull(findPreference<Preference>("henshin_full_screen_other")).isVisible = true
    }

    private fun row(app: HenshinFullScreenApps.App, isForced: Boolean, index: Int) =
        SwitchPreferenceCompat(requireContext()).apply {
            key = "henshin_full_screen_${app.name}"
            isPersistent = false
            order = index
            title = app.label
            icon = app.icon
            isChecked = isForced
            setSummaryOn(R.string.henshin_full_screen_forced)
            setSummaryOff(R.string.henshin_full_screen_bars)
            setOnPreferenceChangeListener { _, value ->
                HenshinFullScreenApps.force(context, app.name, value as Boolean)
                true
            }
        }

    companion object {
        @JvmField
        val SEARCH_INDEX_DATA_PROVIDER: BaseSearchIndexProvider =
            object : BaseSearchIndexProvider(R.xml.henshin_full_screen_apps) {
                override fun isPageSearchEnabled(context: Context) =
                    HenshinFullScreenApps.isSupported(context)
            }
    }
}

/** The row in Apps, which tells how many apps are forced. */
class HenshinFullScreenAppsController(context: Context, key: String) :
    BasePreferenceController(context, key) {
    override fun getAvailabilityStatus() =
        if (HenshinFullScreenApps.isSupported(mContext)) AVAILABLE else UNSUPPORTED_ON_DEVICE

    override fun displayPreference(screen: PreferenceScreen) {
        super.displayPreference(screen)
        // The group has no other row.
        screen.findPreference<Preference>(preferenceKey)?.parent?.isVisible = isAvailable
    }

    override fun getSummary(): CharSequence {
        val count = HenshinFullScreenApps.forced(mContext).size
        return if (count == 0) mContext.getString(R.string.henshin_full_screen_no_forced)
        else mContext.getString(R.string.henshin_full_screen_forced_count, count)
    }
}
