/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.henshin

import android.os.SystemProperties

/** The version of HenshinOS. A ROM build can set the property to move on without a new Settings. */
object HenshinVersion {
    private const val PROPERTY = "ro.henshin.version"
    private const val FIRST = "1.1"

    @JvmStatic
    val name: String
        get() = SystemProperties.get(PROPERTY).ifEmpty { FIRST }
}

/** Everything the update page can show. */
sealed interface HenshinUpdateState {
    /** There is no update service yet, so nothing can be said about newer versions. */
    data object Unavailable : HenshinUpdateState

    data object Checking : HenshinUpdateState

    data object Latest : HenshinUpdateState

    data object Failed : HenshinUpdateState

    data class Available(val version: String, val bytes: Long) : HenshinUpdateState

    /** [progress] goes from 0 to 1. */
    data class Downloading(val version: String, val progress: Float) : HenshinUpdateState

    data class Ready(val version: String) : HenshinUpdateState
}

/**
 * Where the update page gets its state from. The download service does not exist yet. It belongs
 * here, and until then the page says so instead of claiming that the phone is up to date.
 *
 * To look at the other states: `adb shell setprop debug.henshin.update available`. The page marks
 * them as a preview.
 */
object HenshinUpdateService {
    private const val PREVIEW_PROPERTY = "debug.henshin.update"
    private const val PREVIEW_VERSION = "1.2"
    private const val PREVIEW_BYTES = 2_100_000_000L

    fun state(): HenshinUpdateState = preview(previewName()) ?: HenshinUpdateState.Unavailable

    fun isPreview(): Boolean = preview(previewName()) != null

    private fun previewName() = SystemProperties.get(PREVIEW_PROPERTY)

    fun preview(name: String): HenshinUpdateState? =
        when (name) {
            "checking" -> HenshinUpdateState.Checking
            "latest" -> HenshinUpdateState.Latest
            "failed" -> HenshinUpdateState.Failed
            "available" -> HenshinUpdateState.Available(PREVIEW_VERSION, PREVIEW_BYTES)
            "downloading" -> HenshinUpdateState.Downloading(PREVIEW_VERSION, .42f)
            "ready" -> HenshinUpdateState.Ready(PREVIEW_VERSION)
            else -> null
        }

    /** What the button leads to in the preview. Nothing is downloaded or installed. */
    fun previewNext(state: HenshinUpdateState): HenshinUpdateState =
        when (state) {
            is HenshinUpdateState.Available -> HenshinUpdateState.Downloading(state.version, .42f)
            is HenshinUpdateState.Downloading -> HenshinUpdateState.Available(state.version, PREVIEW_BYTES)
            HenshinUpdateState.Latest,
            HenshinUpdateState.Failed -> HenshinUpdateState.Checking
            else -> state
        }
}
