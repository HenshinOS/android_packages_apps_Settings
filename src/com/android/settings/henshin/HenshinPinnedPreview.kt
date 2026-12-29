/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.henshin

import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.LinearLayout
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.recyclerview.widget.RecyclerView
import com.android.settings.R
import com.android.settings.henshin.compose.HenshinSettingsTheme

/** A preview that stays above a preference list while the list scrolls. */
object HenshinPinnedPreview {

    /** Returns [list] with the preview above it, to be returned from `onCreateView`. */
    fun above(list: View, content: @Composable () -> Unit): View {
        val context = list.context
        val background = context.getColor(R.color.henshin_bg)
        val lift = 8f * context.resources.displayMetrics.density
        val preview =
            ComposeView(context).apply {
                setBackgroundColor(background)
                elevation = lift
                translationZ = lift
                // It lies on the page itself, so nothing falls on the rows below.
                outlineAmbientShadowColor = Color.TRANSPARENT
                outlineSpotShadowColor = Color.TRANSPARENT
                clipToOutline = true
                outlineProvider = ViewOutlineProvider.BOUNDS
                setViewCompositionStrategy(
                    ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed
                )
                setContent { HenshinSettingsTheme(content) }
            }
        if (list is ViewGroup) clip(list)
        list.findViewById<ViewGroup>(android.R.id.list_container)?.let(::clip)
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(background)
            layoutParams = ViewGroup.LayoutParams(MATCH, MATCH)
            addView(preview, LinearLayout.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(list, LinearLayout.LayoutParams(MATCH, 0, 1f))
        }
    }

    /** Keeps the rows below the preview, once the fragment has set up its list. */
    fun clipList(view: View, list: RecyclerView?) {
        list?.let(::clip)
        view.findViewById<ViewGroup>(android.R.id.list_container)?.let(::clip)
        view.findViewById<ViewGroup>(R.id.container_material)?.let(::clip)
    }

    private fun clip(group: ViewGroup) {
        group.clipChildren = true
        group.clipToPadding = true
        group.clipToOutline = true
        group.outlineProvider = ViewOutlineProvider.BOUNDS
    }

    private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
}
