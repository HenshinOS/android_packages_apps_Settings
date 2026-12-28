/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.henshin

import android.app.Activity
import android.app.settings.SettingsEnums
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.format.DateFormat
import android.text.format.Formatter
import android.text.style.BulletSpan
import android.util.AttributeSet
import android.view.View
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.preference.Preference
import androidx.preference.PreferenceViewHolder
import com.android.settings.R
import com.android.settings.dashboard.DashboardFragment
import com.android.settings.search.BaseSearchIndexProvider
import com.android.settingslib.DeviceInfoUtils
import com.android.settingslib.search.SearchIndexable
import com.android.settingslib.widget.GroupSectionDividerMixin
import com.android.settingslib.widget.NormalPaddingMixin
import java.text.NumberFormat
import java.util.Date

/** Software Update of HenshinOS. */
@SearchIndexable
class HenshinUpdateFragment : DashboardFragment() {
    private val pickLocalUpdate =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                result.data?.data?.let(::launchUpdaterWithUri)
            }
        }

    override fun getLogTag() = "HenshinUpdate"

    override fun getMetricsCategory() = SettingsEnums.SETTINGS_SYSTEM_CATEGORY

    override fun getPreferenceScreenResId() = R.xml.henshin_update

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        super.onCreatePreferences(savedInstanceState, rootKey)
        val context = requireContext()
        findPreference<Preference>("henshin_update_news")?.apply {
            title = getString(R.string.henshin_update_news_title, HenshinVersion.name)
            summary = bullets(getString(R.string.henshin_update_news))
        }
        fun value(key: String, text: CharSequence?) {
            findPreference<Preference>(key)?.summary = text
        }
        value("henshin_update_android", Build.VERSION.RELEASE_OR_CODENAME)
        value("henshin_update_patch", DeviceInfoUtils.getSecurityPatch())
        value("henshin_update_base", "LineageOS")
        value("henshin_update_built", DateFormat.getMediumDateFormat(context).format(Date(Build.TIME)))
        // Open the system ZIP picker directly from Settings and pass the chosen URI
        // straight to Updater's background verifier and A/B installer.
        findPreference<Preference>("henshin_update_file")?.apply {
            val updaterIntent = Intent(Intent.ACTION_MAIN).setClassName(UPDATER, UPDATER_ACTIVITY)
            val found = context.packageManager.resolveActivity(updaterIntent, 0) != null
            isVisible = found
            findPreference<Preference>("henshin_update_file_note")?.isVisible = found
            if (found) {
                setOnPreferenceClickListener {
                    openLocalUpdatePicker()
                    true
                }
            }
        }
    }

    private fun openLocalUpdatePicker() {
        val ctx = requireContext()
        val directIntent = Intent(ACTION_LOCAL_UPDATE).setClassName(UPDATER, UPDATER_ACTIVITY)
        if (ctx.packageManager.resolveActivity(directIntent, 0) == null) {
            startActivity(Intent(Intent.ACTION_MAIN).setClassName(UPDATER, UPDATER_ACTIVITY))
            return
        }
        val pickerIntent =
            Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType(MIME_ZIP)
        pickLocalUpdate.launch(pickerIntent)
    }

    private fun launchUpdaterWithUri(uri: Uri) {
        val installIntent =
            Intent(ACTION_LOCAL_UPDATE)
                .setClassName(UPDATER, UPDATER_ACTIVITY)
                .setData(uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                .apply { clipData = ClipData.newRawUri("", uri) }
        startActivity(installIntent)
    }

    /** Each line of [text] as an item whose further lines are indented as well. */
    private fun bullets(text: String): CharSequence {
        val density = resources.displayMetrics.density
        val gap = (8 * density).toInt()
        val radius = (2 * density).toInt()
        val color = requireContext().getColor(R.color.henshin_detail)
        return SpannableStringBuilder().apply {
            text.lines().forEachIndexed { index, line ->
                if (index > 0) append('\n')
                append(line, BulletSpan(gap, color, radius), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        findPreference<HenshinUpdateHeroPreference>("henshin_update_hero")?.state = HenshinUpdateService.state()
    }

    companion object {
        private const val UPDATER = "org.lineageos.updater"
        private const val UPDATER_ACTIVITY = "$UPDATER.UpdatesActivity"
        private const val ACTION_LOCAL_UPDATE = "$UPDATER.ACTION_LOCAL_UPDATE"
        private const val MIME_ZIP = "application/zip"

        @JvmField val SEARCH_INDEX_DATA_PROVIDER = BaseSearchIndexProvider(R.xml.henshin_update)
    }
}

/**
 * The stage of the update page. The ring around the mark is also the progress: the light circles
 * while a check runs, and the ring fills up during a download.
 */
class HenshinUpdateHeroPreference(context: Context, attrs: AttributeSet? = null) :
    Preference(context, attrs), GroupSectionDividerMixin, NormalPaddingMixin {
    private var root: View? = null

    var state: HenshinUpdateState = HenshinUpdateState.Unavailable
        set(value) {
            field = value
            root?.let(::show)
        }

    init {
        layoutResource = R.layout.henshin_update_hero
        isSelectable = false
    }

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        val card = holder.itemView.requireViewById<View>(R.id.henshin_update_card)
        if (card.background == null) {
            card.background = HenshinSky(context.resources.displayMetrics.density, SKY_REACH)
        }
        root = holder.itemView
        show(holder.itemView)
    }

    private fun show(root: View) {
        val state = state
        val preview = HenshinUpdateService.isPreview()
        root.requireViewById<HenshinMark>(R.id.henshin_mark).apply {
            progress = (state as? HenshinUpdateState.Downloading)?.progress
            circling = state == HenshinUpdateState.Checking
        }
        root.requireViewById<TextView>(R.id.henshin_update_version).text =
            context.getString(R.string.henshin_update_version, versionOf(state))
        root.requireViewById<TextView>(R.id.henshin_update_status).text = statusOf(state)
        root.requireViewById<View>(R.id.henshin_update_preview).visibility =
            if (preview) View.VISIBLE else View.GONE
        root.requireViewById<TextView>(R.id.henshin_update_action).apply {
            setText(actionOf(state))
            isEnabled = preview && state != HenshinUpdateState.Checking
            setOnClickListener {
                this@HenshinUpdateHeroPreference.state = HenshinUpdateService.previewNext(state)
            }
        }
    }

    private fun versionOf(state: HenshinUpdateState): String =
        when (state) {
            is HenshinUpdateState.Available -> state.version
            is HenshinUpdateState.Downloading -> state.version
            is HenshinUpdateState.Ready -> state.version
            else -> HenshinVersion.name
        }

    private fun statusOf(state: HenshinUpdateState): String =
        when (state) {
            HenshinUpdateState.Unavailable -> context.getString(R.string.henshin_update_unavailable)
            HenshinUpdateState.Checking -> context.getString(R.string.henshin_update_checking)
            HenshinUpdateState.Latest -> context.getString(R.string.henshin_update_latest)
            HenshinUpdateState.Failed -> context.getString(R.string.henshin_update_failed)
            is HenshinUpdateState.Available ->
                context.getString(
                    R.string.henshin_update_available,
                    Formatter.formatShortFileSize(context, state.bytes),
                )
            is HenshinUpdateState.Downloading ->
                context.getString(
                    R.string.henshin_update_downloading,
                    NumberFormat.getPercentInstance().format(state.progress),
                )
            is HenshinUpdateState.Ready -> context.getString(R.string.henshin_update_ready)
        }

    private fun actionOf(state: HenshinUpdateState): Int =
        when (state) {
            is HenshinUpdateState.Available -> R.string.henshin_update_action_download
            is HenshinUpdateState.Downloading -> R.string.henshin_update_action_cancel
            is HenshinUpdateState.Ready -> R.string.henshin_update_action_restart
            HenshinUpdateState.Failed -> R.string.henshin_update_action_retry
            else -> R.string.henshin_update_action_check
        }

    private companion object {
        const val SKY_REACH = .86f
    }
}
