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
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.LinearLayout
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.preference.Preference
import com.android.settings.R
import com.android.settings.dashboard.DashboardFragment
import com.android.settings.henshin.compose.GlassColorsCard
import com.android.settings.henshin.compose.GlassInteractionCard
import com.android.settings.henshin.compose.GlassLightCard
import com.android.settings.henshin.compose.GlassPreviewCard
import com.android.settings.henshin.compose.GlassRefractionCard
import com.android.settings.henshin.compose.GlassShapeCard
import com.android.settings.henshin.compose.GlassShadowCard
import com.android.settings.spa.preference.ComposePreference
import com.android.settings.henshin.compose.HenshinSettingsTheme

class HenshinGlassFragment : DashboardFragment() {
    override fun getLogTag() = "HenshinGlass"

    override fun getMetricsCategory() = SettingsEnums.DISPLAY

    override fun getPreferenceScreenResId() = R.xml.henshin_glass_settings

    private lateinit var editor: HenshinGlassEditor

    private fun ensureEditor(savedInstanceState: Bundle?) {
        if (!::editor.isInitialized) {
            editor =
                HenshinGlassEditor(
                    savedInstanceState?.getString(STYLE_STATE)?.let { GlassStyle.parse(it) }
                        ?: readStyle(requireContext())
                )
        }
    }

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        super.onCreatePreferences(savedInstanceState, rootKey)
        ensureEditor(savedInstanceState)
        card("henshin_glass_shape") { GlassShapeCard(it) }
        card("henshin_glass_refraction") { GlassRefractionCard(it) }
        card("henshin_glass_colors") { GlassColorsCard(it) }
        card("henshin_glass_light") { GlassLightCard(it) }
        card("henshin_glass_shadow") { GlassShadowCard(it) }
        card("henshin_glass_interaction") { GlassInteractionCard(it) }
        findPreference<Preference>("henshin_default")?.setOnPreferenceClickListener {
            editor.style = GlassStyle.Liquid
            true
        }
        findPreference<Preference>("henshin_apply")?.setOnPreferenceClickListener {
            save(requireContext(), editor.style)
            finish()
            true
        }
        findPreference<Preference>("henshin_cancel")?.setOnPreferenceClickListener {
            finish()
            true
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        ensureEditor(savedInstanceState)
        val ctx = requireContext()
        val pageBg = ctx.getColor(R.color.henshin_bg)
        val density = resources.displayMetrics.density
        val listRoot = super.onCreateView(inflater, container, savedInstanceState)
        val wrapper =
            LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                clipChildren = true
                clipToPadding = true
                setBackgroundColor(pageBg)
                layoutParams =
                    ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
            }
        val preview =
            ComposeView(ctx).apply {
                setBackgroundColor(pageBg)
                elevation = 8f * density
                translationZ = 8f * density
                clipToOutline = true
                outlineProvider = ViewOutlineProvider.BOUNDS
                setViewCompositionStrategy(
                    ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed
                )
                setContent { HenshinSettingsTheme { GlassPreviewCard(editor) } }
            }
        clipScrollHierarchy(listRoot)
        wrapper.addView(
            preview,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ),
        )
        wrapper.addView(
            listRoot,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f,
            ),
        )
        return wrapper
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        // Re-apply strict bounds clipping after SettingsPreferenceFragment configures RecyclerView.
        listView?.let { clipBoundsStrictly(it) }
        view.findViewById<ViewGroup>(android.R.id.list_container)?.let {
            clipBoundsStrictly(it)
        }
        view.findViewById<ViewGroup>(R.id.container_material)?.let { clipBoundsStrictly(it) }
    }

    private fun clipScrollHierarchy(root: View) {
        if (root is ViewGroup) clipBoundsStrictly(root)
        root.findViewById<ViewGroup>(android.R.id.list_container)?.let {
            clipBoundsStrictly(it)
        }
    }

    private fun clipBoundsStrictly(group: ViewGroup) {
        group.clipChildren = true
        group.clipToPadding = true
        group.clipToOutline = true
        group.outlineProvider = ViewOutlineProvider.BOUNDS
    }

    private fun card(key: String, content: @Composable (HenshinGlassEditor) -> Unit) {
        findPreference<ComposePreference>(key)?.setContent { content(editor) }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        if (::editor.isInitialized) {
            outState.putString(STYLE_STATE, editor.style.toText())
        }
        super.onSaveInstanceState(outState)
    }

    companion object {
        private const val STYLE_STATE = "glass_style"

        /** The saved style, or the old intensity as the blur until a style is saved once. */
        fun readStyle(context: Context): GlassStyle {
            val text = Settings.Secure.getString(context.contentResolver, GlassStyle.KEY)
            if (!text.isNullOrBlank()) return GlassStyle.parse(text)
            return GlassStyle.Liquid.copy(
                blur = HenshinGlassIntensity.frost(HenshinGlassIntensity.read(context))
            )
        }

        /** Writes the style and the blur as the old intensity, so older readers stay in step. */
        fun save(context: Context, style: GlassStyle) {
            Settings.Secure.putString(context.contentResolver, GlassStyle.KEY, style.toText())
            HenshinGlassIntensity.save(context, HenshinGlassIntensity.intensity(style.blur))
        }
    }
}

/** What the page edits, shared by every card and the preview. */
class HenshinGlassEditor(initial: GlassStyle) {
    var style by mutableStateOf(initial)
    var picking by mutableStateOf<GlassColorField?>(null)
}

enum class GlassColorField {
    TINT,
    SURFACE,
    HIGHLIGHT,
    BORDER,
    SHADOW,
}
