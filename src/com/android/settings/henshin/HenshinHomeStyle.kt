/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.henshin

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.Settings
import android.util.Log
import com.android.systemui.plugins.keyguard.ui.clocks.ClockSettings
import com.henshin.lockscreen.HomeScreen
import org.json.JSONException
import org.json.JSONObject

/** A lock screen of the user, with all that is needed to show it. */
class HenshinLockscreen(
    val id: String,
    val isUsed: Boolean,
    val clock: ClockSettings,
    val isDark: Boolean,
    val wallpaper: Bitmap,
    /** What of the wallpaper stands before the clock. */
    val near: Bitmap?,
    /** The blurred wallpaper for a clock of glass. */
    val glass: Bitmap?,
)

/** The lock screens, which belong to an app of their own. Not for the main thread. */
class HenshinLockscreens(private val context: Context) {
    fun all(width: Int): List<HenshinLockscreen> =
        try {
            context.contentResolver.query(uri("shelf"), null, null, null)?.use { rows ->
                buildList {
                    while (rows.moveToNext()) {
                        val id = rows.getString(0)
                        add(
                            HenshinLockscreen(
                                id,
                                isUsed = rows.getInt(1) == 1,
                                clock = ClockSettings.fromJson(JSONObject(rows.getString(2))),
                                isDark = rows.getInt(3) == 1,
                                wallpaper = picture("wallpaper", id, width) ?: continue,
                                near = picture("near", id, width),
                                glass = picture("glass", id, width),
                            )
                        )
                    }
                }
            } ?: emptyList()
        } catch (e: Exception) {
            Log.w(TAG, "No lock screens", e)
            emptyList()
        }

    /** The wallpaper of the home screen. */
    fun home(width: Int): Bitmap? = picture("wallpaper", "home", width)

    fun use(id: String) {
        try {
            context.contentResolver.call(uri(""), "use", id, null)
        } catch (e: Exception) {
            Log.w(TAG, "Cannot use the lock screen", e)
        }
    }

    private fun picture(what: String, id: String, width: Int): Bitmap? =
        try {
            context.contentResolver
                .openFileDescriptor(uri("$what/$id/$width"), "r")
                ?.let(ParcelFileDescriptor::AutoCloseInputStream)
                ?.use(BitmapFactory::decodeStream)
        } catch (e: java.io.FileNotFoundException) {
            null // Not every wallpaper has everything.
        }

    private fun uri(path: String) = Uri.parse("content://com.henshin.lockscreen.facts/$path")

    companion object {
        private const val TAG = "HenshinWallpaper"
        private const val APP = "com.henshin.lockscreen.editor"

        /**
         * [extra] is "new" for another lock screen, "home" for the home screen, or "shortcuts" for
         * those of the lock screen in use.
         */
        @JvmStatic
        @JvmOverloads
        fun editor(extra: String? = null): Intent =
            Intent("com.henshin.lockscreen.action.EDIT").setPackage(APP).apply {
                if (extra != null) putExtra(extra, true)
            }

        @JvmStatic
        fun isThere(context: Context): Boolean =
            editor().resolveActivity(context.packageManager) != null
    }
}

/** A shape for the icons, as a path on a square of 100. */
data class HenshinIconShape(
    val key: String,
    val name: String,
    val path: String,
    val isChosen: Boolean,
)

data class HenshinHomeGrid(val key: String, val columns: Int, val rows: Int, val isChosen: Boolean)

/** The look of the home screen, which its app keeps. Not for the main thread. */
class HenshinHomeStyle(private val context: Context) {
    private val home = HomeScreen(context)

    fun picture(width: Int, height: Int): Bitmap? = home.picture(width, height)

    fun shapes(): List<HenshinIconShape> =
        query("shape_options") {
            HenshinIconShape(
                it("shape_key"),
                it("shape_title"),
                it("path"),
                it("is_default").toBoolean(),
            )
        }

    fun grids(): List<HenshinHomeGrid> =
        query("list_options") {
            HenshinHomeGrid(
                it("name"),
                it("cols").toInt(),
                it("rows").toInt(),
                it("is_default").toBoolean(),
            )
        }

    /** Null if the home screen cannot do this. */
    fun isOn(path: String): Boolean? = query(path) { it("boolean_value") == "1" }.firstOrNull()

    fun setShape(key: String) = update("shape", ContentValues().apply { put("shape_key", key) })

    fun setGrid(key: String) = update("default_grid", ContentValues().apply { put("name", key) })

    fun setOn(path: String, isOn: Boolean) =
        update("set_$path", ContentValues().apply { put("boolean_value", isOn) })

    private fun <T> query(path: String, read: ((String) -> String) -> T): List<T> {
        val uri = home.uri(path) ?: return emptyList()
        return try {
            context.contentResolver.query(uri, null, null, null)?.use { rows ->
                buildList {
                    while (rows.moveToNext()) {
                        add(read { rows.getString(rows.getColumnIndexOrThrow(it)).orEmpty() })
                    }
                }
            } ?: emptyList()
        } catch (e: Exception) {
            Log.w(TAG, "No $path", e)
            emptyList()
        }
    }

    private fun update(path: String, values: ContentValues) {
        val uri = home.uri(path) ?: return
        try {
            context.contentResolver.update(uri, values, null, null)
        } catch (e: Exception) {
            Log.w(TAG, "Cannot set $path", e)
        }
    }

    companion object {
        private const val TAG = "HenshinWallpaper"
        const val THEMED_ICONS = "icon_themed"
        const val LABELS_HIDDEN = "workspace_items_label_hidden"
    }
}

/** The color from which the system makes all others. SystemUI reads it from the settings. */
class HenshinSystemColor(private val context: Context) {
    /** Null while the color comes from the wallpaper. */
    var chosen: Int?
        get() {
            val theme = read()
            if (theme.optString(SOURCE) != PRESET) return null
            return theme.optString(PALETTE).toLongOrNull(16)?.toInt()?.or(0xFF shl 24)
        }
        set(color) {
            val theme = read()
            theme.remove(INDEX)
            if (color == null) {
                theme.remove(PALETTE)
                theme.remove(ACCENT)
                theme.put(SOURCE, "home_wallpaper")
            } else {
                val hex = "%06X".format(color and 0xFFFFFF)
                theme.put(PALETTE, hex)
                theme.put(ACCENT, hex)
                theme.put(SOURCE, PRESET)
            }
            theme.put("_applied_timestamp", System.currentTimeMillis())
            Settings.Secure.putString(context.contentResolver, SETTING, theme.toString())
        }

    private fun read(): JSONObject =
        try {
            JSONObject(Settings.Secure.getString(context.contentResolver, SETTING).orEmpty())
        } catch (e: JSONException) {
            JSONObject()
        }

    companion object {
        private const val SETTING = Settings.Secure.THEME_CUSTOMIZATION_OVERLAY_PACKAGES
        private const val PALETTE = "android.theme.customization.system_palette"
        private const val ACCENT = "android.theme.customization.accent_color"
        private const val SOURCE = "android.theme.customization.color_source"
        private const val INDEX = "android.theme.customization.color_index"
        private const val PRESET = "preset"

        val PRESETS =
            listOf(0x3B6FE0, 0x1F9E8A, 0x8A56E0, 0xD9822B, 0xD9486E, 0x4F9E3A)
                .map { it or (0xFF shl 24) }
    }
}
