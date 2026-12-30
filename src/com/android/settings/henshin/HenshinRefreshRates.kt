/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.henshin

import android.content.Context
import android.database.ContentObserver
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Display
import android.view.DisplayAddress
import android.view.Surface
import android.view.SurfaceControl
import androidx.fragment.app.Fragment
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The choices for the refresh rate, all from the modes of the panel. A choice is [AUTOMATIC],
 * [HIGHEST] or a rate in Hz that the screen does not go above.
 */
class HenshinRefreshRates(modes: List<Float>) {
    /** The rates of the panel from the lowest to the highest, without those for reading only. */
    val rates: List<Int> =
        modes.map { it.roundToInt() }.filter { it >= STANDARD }.distinct().sorted().ifEmpty {
            listOf(STANDARD)
        }

    val lowest = rates.first()
    val highest = rates.last()

    /** A panel with one rate has nothing to choose. */
    val isAdjustable = highest > STANDARD && rates.size > 1

    val choices: List<Int> = listOf(AUTOMATIC, HIGHEST) + rates.dropLast(1).reversed()

    /** The choice that the two settings stand for. They may be infinite or 0, which is unset. */
    fun choice(minRate: Float, peakRate: Float): Int =
        when {
            minRate >= highest - 1 -> HIGHEST
            peakRate <= 0f || peakRate >= highest - 1 -> AUTOMATIC
            else -> rates.minBy { abs(it - peakRate) }
        }

    fun minRate(choice: Int): Float = if (choice == HIGHEST) Float.POSITIVE_INFINITY else 0f

    fun peakRate(choice: Int): Float =
        if (choice == HIGHEST || choice == AUTOMATIC) Float.POSITIVE_INFINITY else choice.toFloat()

    /** The highest rate that [choice] lets the screen reach. */
    fun ceiling(choice: Int): Int =
        if (choice == HIGHEST || choice == AUTOMATIC) highest else choice

    companion object {
        const val AUTOMATIC = 0
        const val HIGHEST = -1
        const val STANDARD = 60

        // The same keys as RefreshRateStyle of SystemUI.
        const val KEY_INDICATOR = "henshin_refresh_rate_indicator"
        const val KEY_INDICATOR_STYLE = "henshin_refresh_rate_style"

        private fun display(context: Context): Display? =
            context
                .getSystemService(DisplayManager::class.java)
                ?.getDisplay(Display.DEFAULT_DISPLAY)

        /** The rates at the resolution in use. */
        @JvmStatic
        fun of(context: Context): HenshinRefreshRates {
            val display = display(context) ?: return HenshinRefreshRates(emptyList())
            val current = display.mode
            return HenshinRefreshRates(
                display.supportedModes
                    .filter {
                        it.physicalWidth == current.physicalWidth &&
                            it.physicalHeight == current.physicalHeight
                    }
                    .map { it.refreshRate }
            )
        }

        /**
         * The rate that the panel runs at. SurfaceFlinger lowers the rate of a still screen without
         * telling the framework, so [Display.getRefreshRate] would keep the higher one.
         */
        fun now(context: Context): Int {
            val display = display(context) ?: return STANDARD
            val id =
                when (val address = display.address) {
                    is DisplayAddress.StablePhysical -> address.physicalDisplayId
                    is DisplayAddress.Physical -> address.physicalDisplayId
                    else -> null
                }
            val rate =
                id?.let { SurfaceControl.getDynamicDisplayInfo(it) }?.renderFrameRate
                    ?: display.refreshRate
            return rate.roundToInt()
        }

        fun read(context: Context, rates: HenshinRefreshRates): Int {
            val resolver = context.contentResolver
            val defaultPeak =
                context.resources
                    .getInteger(com.android.internal.R.integer.config_defaultPeakRefreshRate)
                    .toFloat()
            return rates.choice(
                Settings.System.getFloat(resolver, Settings.System.MIN_REFRESH_RATE, 0f),
                Settings.System.getFloat(
                    resolver,
                    Settings.System.PEAK_REFRESH_RATE,
                    defaultPeak,
                ),
            )
        }

        fun write(context: Context, rates: HenshinRefreshRates, choice: Int) {
            val resolver = context.contentResolver
            Settings.System.putFloat(
                resolver,
                Settings.System.PEAK_REFRESH_RATE,
                rates.peakRate(choice),
            )
            Settings.System.putFloat(
                resolver,
                Settings.System.MIN_REFRESH_RATE,
                rates.minRate(choice),
            )
        }
    }
}

/** Tells the rate of the panel and the choice of the user, between start and stop. */
class HenshinRefreshRateMonitor(
    private val fragment: Fragment,
    private val state: HenshinRefreshRateState,
) {
    private val context = fragment.requireContext().applicationContext
    private val handler = Handler(Looper.getMainLooper())
    private val readRate =
        object : Runnable {
            override fun run() {
                val rate = HenshinRefreshRates.now(context)
                if (rate != state.now) {
                    drawQuietly(isLower = rate < state.now)
                    state.report(rate)
                }
                handler.postDelayed(this, INTERVAL_MILLIS)
            }
        }
    private val observer =
        object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean) = readChoice()
        }

    fun start() {
        for (key in listOf(Settings.System.MIN_REFRESH_RATE, Settings.System.PEAK_REFRESH_RATE)) {
            context.contentResolver.registerContentObserver(
                Settings.System.getUriFor(key),
                false,
                observer,
            )
        }
        // The window would ask for a rate at its first frame after a pause, and end the lower rate
        // that this frame shows.
        fragment.activity?.window?.setFrameRatePowerSavingsBalanced(false)
        readChoice()
        readRate.run()
    }

    fun stop() {
        handler.removeCallbacks(readRate)
        fragment.activity?.window?.setFrameRatePowerSavingsBalanced(true)
        drawQuietly(isLower = false)
        context.contentResolver.unregisterContentObserver(observer)
    }

    private fun readChoice() {
        state.choice = HenshinRefreshRates.read(context, state.rates)
    }

    /**
     * Makes the next frame of the window one that does not raise the refresh rate, or showing a
     * lower rate would end it. The vote of the window comes back with the next higher rate.
     */
    private fun drawQuietly(isLower: Boolean) {
        val root = fragment.view?.viewRootImpl ?: return
        val surface = root.surfaceControl
        if (surface == null || !surface.isValid) return
        SurfaceControl.Transaction().use {
            // Without a vote, SurfaceFlinger would take the highest rate when nothing else has one.
            it.setFrameRateCategory(
                surface,
                if (isLower) Surface.FRAME_RATE_CATEGORY_NO_PREFERENCE
                else Surface.FRAME_RATE_CATEGORY_DEFAULT,
                /* smoothSwitchOnly= */ false,
            )
            root.applyTransactionOnDraw(it)
        }
    }

    private companion object {
        const val INTERVAL_MILLIS = 400L
    }
}
