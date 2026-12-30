/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.henshin

/** Decides whether a summary is short enough to be the value at the end of its row. */
object HenshinRowValue {

    /** A value may take this much of the row. Anything longer reads as a description. */
    const val MAX_FRACTION = 0.45f

    /** The choice of a dropdown is a value however long its name is. */
    const val MAX_CHOICE_FRACTION = 0.7f

    /** All widths are in pixels at the current font size. */
    fun fitsAtEnd(
        summary: CharSequence?,
        titleWidth: Float,
        summaryWidth: Float,
        available: Float,
        maxFraction: Float = MAX_FRACTION,
    ): Boolean =
        !summary.isNullOrBlank() &&
            '\n' !in summary &&
            summaryWidth <= available * maxFraction &&
            titleWidth + summaryWidth <= available
}
