/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.henshin

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Display
import com.android.settingslib.display.DisplayDensityConfiguration

/**
 * A display size that is only kept when the user says so. The page starts again with every size, and
 * with a wrong one nobody may find the button, so the way back does not depend on the page.
 */
object HenshinDisplaySizeTrial {
    private const val DURATION_MS = 15_000L

    private val handler = Handler(Looper.getMainLooper())
    private val giveUp = Runnable { revert() }
    private var before: Size? = null
    private var end = 0L

    /** @param default the size the device came with */
    private class Size(val dpi: Int, val default: Int)

    val isRunning
        get() = before != null

    /** How many seconds are left, rounded up. */
    val secondsLeft: Int
        get() = ((end - SystemClock.uptimeMillis() + 999) / 1000).toInt().coerceAtLeast(0)

    fun start(dpi: Int, current: Int, default: Int) {
        if (before == null) before = Size(current, default)
        end = SystemClock.uptimeMillis() + DURATION_MS
        handler.removeCallbacks(giveUp)
        handler.postAtTime(giveUp, end)
        apply(dpi, default)
    }

    fun keep() {
        handler.removeCallbacks(giveUp)
        before = null
    }

    fun revert() {
        val size = before ?: return
        keep()
        apply(size.dpi, size.default)
    }

    private fun apply(dpi: Int, default: Int) {
        if (dpi == default) {
            DisplayDensityConfiguration.clearForcedDisplayDensity(Display.DEFAULT_DISPLAY)
        } else {
            DisplayDensityConfiguration.setForcedDisplayDensity(Display.DEFAULT_DISPLAY, dpi)
        }
    }
}
