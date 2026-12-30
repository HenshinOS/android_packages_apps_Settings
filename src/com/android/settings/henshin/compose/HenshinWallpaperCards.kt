/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.henshin.compose

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.android.internal.graphics.cam.Cam
import com.android.settings.R
import com.android.settings.henshin.HenshinIconShape
import com.android.settings.henshin.HenshinLockscreen
import com.android.settings.henshin.HenshinWallpaperState
import com.henshin.lockscreen.LockscreenPreview
import com.henshin.lockscreen.Miniature
import com.henshin.lockscreen.miniatureShape
import com.henshin.lockscreen.screenSize

/** The lock screen and the home screen as they are, and the way to another wallpaper. */
@Composable
fun WallpaperPreviews(
    state: HenshinWallpaperState,
    onLock: () -> Unit,
    onHome: () -> Unit,
    onChange: () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().padding(start = 16.dp, top = 4.dp, end = 16.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BoxWithConstraints {
            val width = minOf((maxWidth - 24.dp) / 2, 152.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                NamedScreen(stringResource(R.string.henshin_wallpaper_lock), width, onLock) {
                    state.lockscreens.firstOrNull { it.isUsed }?.let { Lockscreen(it) }
                }
                NamedScreen(stringResource(R.string.henshin_wallpaper_home), width, onHome) {
                    state.homeWallpaper?.let { Whole(it) }
                    state.homeIcons?.let { Whole(it) }
                }
            }
        }
        val (ground, ink) = activeColors()
        Row(
            Modifier.fillMaxWidth()
                .padding(top = 16.dp)
                .height(52.dp)
                .clip(CircleShape)
                .background(ground)
                .clickable(role = Role.Button, onClick = onChange),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painterResource(R.drawable.henshin_glyph_wallpaper),
                contentDescription = null,
                modifier = Modifier.size(24.dp),
                tint = ink,
            )
            Text(
                stringResource(R.string.henshin_wallpaper_change),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = ink,
            )
        }
    }
}

@Composable
private fun NamedScreen(
    name: String,
    width: Dp,
    onClick: () -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    Column(
        Modifier.clickable(null, null, role = Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Miniature(
            width,
            Modifier.background(
                    MaterialTheme.colorScheme.onSurface.copy(alpha = .1f),
                    miniatureShape(width),
                )
                .border(
                    2.dp,
                    MaterialTheme.colorScheme.onSurface.copy(alpha = .22f),
                    miniatureShape(width),
                ),
            content,
        )
        Text(
            name,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun Whole(picture: Bitmap) =
    Image(
        remember(picture) { picture.asImageBitmap() },
        contentDescription = null,
        modifier = Modifier.fillMaxSize(),
        contentScale = ContentScale.Crop,
    )

/** For the inside of a [Miniature]. */
@Composable
private fun Lockscreen(lockscreen: HenshinLockscreen) {
    Whole(lockscreen.wallpaper)
    LockscreenPreview(
        lockscreen.clock,
        lockscreen.glass,
        lockscreen.isDark,
        statusBar = 46.dp,
        front = { lockscreen.near?.let { Whole(it) } },
    )
}

/** The presets for the color of the system, each with a light, a middle and a dark tone of it. */
@Composable
fun SystemColors(presets: List<Int>, chosen: Int?, onChoose: (Int) -> Unit) {
    val accent = MaterialTheme.colorScheme.onSurface
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 14.dp).selectableGroup(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        presets.forEachIndexed { index, preset ->
            val isChosen = preset == chosen
            val name = stringResource(R.string.henshin_wallpaper_color, index + 1)
            val tones =
                remember(preset) {
                    val color = Cam.fromInt(preset)
                    listOf(80f, 60f, 35f).map { Color(Cam.getInt(color.hue, color.chroma, it)) }
                }
            Box(
                Modifier.size(50.dp)
                    .selectable(isChosen, null, null, role = Role.RadioButton) { onChoose(preset) }
                    .border(2.5.dp, if (isChosen) accent else Color.Transparent, CircleShape)
                    .padding(6.dp)
                    .semantics { contentDescription = name }
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    drawArc(tones[0], 180f, 180f, useCenter = true)
                    drawArc(tones[1], 90f, 90f, useCenter = true)
                    drawArc(tones[2], 0f, 90f, useCenter = true)
                }
            }
        }
    }
}

/** The lock screens of the user. A tap puts one in use. */
@Composable
fun LockscreenStrip(
    lockscreens: List<HenshinLockscreen>,
    onUse: (HenshinLockscreen) -> Unit,
    onNew: () -> Unit,
) {
    val width = 76.dp
    val screen = screenSize()
    val height = width * (screen.height / screen.width.coerceAtLeast(1).toFloat())
    val shape = miniatureShape(width)
    val colors = MaterialTheme.colorScheme
    LazyRow(
        Modifier.fillMaxWidth().height(height + 28.dp).selectableGroup(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(lockscreens, key = { it.id }) { lockscreen ->
            val name =
                stringResource(
                    R.string.henshin_wallpaper_lock_number,
                    lockscreens.indexOf(lockscreen) + 1,
                )
            Box(
                Modifier.selectable(lockscreen.isUsed, null, null, role = Role.RadioButton) {
                        onUse(lockscreen)
                    }
                    .semantics { contentDescription = name }
            ) {
                Miniature(
                    width,
                    Modifier.border(
                        if (lockscreen.isUsed) 3.dp else 1.dp,
                        if (lockscreen.isUsed) colors.primary
                        else colors.onSurface.copy(alpha = .22f),
                        shape,
                    ),
                ) {
                    Lockscreen(lockscreen)
                }
            }
        }
        item {
            val name = stringResource(R.string.henshin_wallpaper_new_lock)
            Box(
                Modifier.size(width, height)
                    .clip(shape)
                    .background(colors.onSurface.copy(alpha = .1f))
                    .clickable(role = Role.Button, onClick = onNew)
                    .semantics { contentDescription = name },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(R.drawable.henshin_glyph_plus),
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                    tint = colors.onSurface,
                )
            }
        }
    }
}

@Composable
fun IconShapes(shapes: List<HenshinIconShape>, onChoose: (HenshinIconShape) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val frame = RoundedCornerShape(20.dp)
    LazyRow(
        Modifier.fillMaxWidth().height(124.dp).selectableGroup(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(shapes, key = { it.key }) { shape ->
            Column(
                Modifier.width(92.dp)
                    .height(96.dp)
                    .clip(frame)
                    .background(
                        if (shape.isChosen) colors.primary.copy(alpha = .16f)
                        else colors.onSurface.copy(alpha = .05f)
                    )
                    .border(
                        2.dp,
                        if (shape.isChosen) colors.primary
                        else colors.onSurface.copy(alpha = .14f),
                        frame,
                    )
                    .selectable(shape.isChosen, null, null, role = Role.RadioButton) {
                        onChoose(shape)
                    }
                    .padding(horizontal = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
            ) {
                val path =
                    remember(shape.path) {
                        PathParser().parsePathString(shape.path).toPath()
                    }
                Canvas(Modifier.size(38.dp)) {
                    scale(size.width / 100f, Offset.Zero) {
                        drawPath(path, colors.primary)
                    }
                }
                Text(
                    shape.name,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
