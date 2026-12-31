/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.henshin

import android.app.WallpaperManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.provider.MediaStore
import android.util.Log
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import kotlin.math.roundToInt

/** What the examples of glass lie on: the wallpaper of the home screen. */
class HenshinGlassWallpaper(picture: Bitmap) {
    val image: ImageBitmap = picture.asImageBitmap()

    /** How bright the part that is shown is, from 0 to 1. */
    val light: Float

    init {
        // One row of points for the part in the middle is enough to choose the color of a text.
        val small = Bitmap.createScaledBitmap(picture, POINTS, POINTS, true)
        val first = (POINTS * PLACE).toInt()
        val points = IntArray(POINTS * ROWS)
        small.getPixels(points, 0, POINTS, 0, first, POINTS, ROWS)
        light = points.map(::lightOf).average().toFloat()
    }

    /** Where a part of this height starts. The clock and the icons are above and below it. */
    fun topOf(height: Float): Float = (image.height * PLACE).coerceIn(0f, image.height - height)

    companion object {
        private const val PLACE = .46f
        private const val POINTS = 24
        private const val ROWS = 7
        private const val DOCK = 4

        fun lightOf(color: Int): Float =
            (.213f * Color.red(color) + .715f * Color.green(color) + .072f * Color.blue(color)) / 255

        /** Not for the main thread. */
        fun of(context: Context): HenshinGlassWallpaper? {
            val width = context.resources.displayMetrics.widthPixels
            return (HenshinLockscreens(context).home(width) ?: ofSystem(context, width))
                ?.let(::HenshinGlassWallpaper)
        }

        /** Without the app of the lock screens. A wallpaper that moves has no picture. */
        private fun ofSystem(context: Context, width: Int): Bitmap? =
            try {
                val manager = WallpaperManager.getInstance(context)
                val picture = if (manager.wallpaperInfo == null) manager.drawable else null
                picture?.run {
                    val screen = context.resources.displayMetrics
                    val zoom =
                        maxOf(
                            width.toFloat() / intrinsicWidth,
                            screen.heightPixels.toFloat() / intrinsicHeight,
                        )
                    toBitmap(
                        (intrinsicWidth * zoom).roundToInt(),
                        (intrinsicHeight * zoom).roundToInt(),
                        Bitmap.Config.ARGB_8888,
                    )
                }
            } catch (e: RuntimeException) {
                Log.w("HenshinWallpaper", "No picture of the wallpaper", e)
                null
            }

        /** The apps that most people have in the dock. Not for the main thread. */
        fun icons(context: Context, size: Int): List<Bitmap> {
            val packages = context.packageManager
            return listOf(
                    Intent(Intent.ACTION_DIAL),
                    Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MESSAGING),
                    Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_BROWSER),
                    Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
                    // For who has no browser yet, or more than one of them.
                    Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_GALLERY),
                    Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC),
                )
                .mapNotNull { packages.resolveActivity(it, 0)?.activityInfo }
                .filter { it.packageName != "android" }
                .distinctBy { it.packageName }
                .take(DOCK)
                .map { it.loadIcon(packages).toBitmap(size, size) }
        }
    }
}
