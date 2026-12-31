/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.henshin.homepage

import android.content.Context
import android.content.Intent
import com.android.settings.core.BasePreferenceController

/** Homepage row that opens the settings of the launcher, if it is there. */
class HenshinHomeScreenController(context: Context, key: String) :
    BasePreferenceController(context, key) {

    override fun getAvailabilityStatus(): Int {
        val intent = Intent(Intent.ACTION_APPLICATION_PREFERENCES).setPackage(LAUNCHER)
        val found = mContext.packageManager.resolveActivity(intent, 0) != null
        return if (found) AVAILABLE else UNSUPPORTED_ON_DEVICE
    }

    private companion object {
        const val LAUNCHER = "com.android.launcher3"
    }
}
