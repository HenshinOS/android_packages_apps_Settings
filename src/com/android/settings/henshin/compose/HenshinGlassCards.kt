/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.henshin.compose

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.android.settings.R
import com.android.settings.henshin.GlassPreset
import com.android.settings.henshin.GlassStyle
import com.android.settings.henshin.HenshinGlassEditor
import com.android.settings.henshin.HenshinGlassWallpaper
import com.android.settings.henshin.label
import com.kyant.backdrop.backdrops.rememberCanvasBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.GlassRim
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.effects.liquid
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.RoundedRectangle
import kotlin.math.roundToInt

private val StageShape = RoundedCornerShape(26.dp)
private val Dark = Color(0xFF101A16)

/** The glass on the wallpaper of the user: a tile, a button and a dock, which can be moved. */
@Composable
fun GlassStage(editor: HenshinGlassEditor) {
    val picture = editor.picture
    Stage(picture, 206.dp) { size ->
        Movable(DpOffset(14.dp, 16.dp), DpSize(150.dp, 64.dp), 24.dp, size, editor.style, picture) {
            Row(
                Modifier.fillMaxSize().padding(horizontal = 13.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(38.dp).background(Color(0xFF2F7BE6), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painterResource(R.drawable.henshin_glyph_wifi),
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                        tint = Color.White,
                    )
                }
                Column {
                    Text(
                        stringResource(R.string.henshin_glass_preview_tile_title),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        stringResource(R.string.henshin_glass_preview_tile_status),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
        Movable(DpOffset(196.dp, 26.dp), DpSize(118.dp, 44.dp), 22.dp, size, editor.style, picture) {
            Row(
                Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painterResource(R.drawable.henshin_glyph_sound),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    stringResource(R.string.henshin_glass_preview_pill),
                    style = MaterialTheme.typography.titleSmall,
                )
            }
        }
        val icons = editor.icons
        Movable(DpOffset(28.dp, 112.dp), DpSize(276.dp, 74.dp), 28.dp, size, editor.style, picture) {
            Row(
                Modifier.fillMaxSize().padding(horizontal = 18.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                for (icon in icons) {
                    Image(
                        remember(icon) { icon.asImageBitmap() },
                        contentDescription = null,
                        modifier = Modifier.size(46.dp),
                    )
                }
            }
        }
    }
}

/** One pane of glass, for the page where only details change. */
@Composable
fun GlassSmallStage(editor: HenshinGlassEditor) {
    Stage(editor.picture, 124.dp) { size ->
        Movable(
            DpOffset(size.width / 2 - 110.dp, 26.dp),
            DpSize(220.dp, 72.dp),
            28.dp,
            size,
            editor.style,
            editor.picture,
        ) {
            Text(
                stringResource(R.string.henshin_glass_title),
                Modifier.align(Alignment.Center),
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}

@Composable
private fun Stage(
    picture: HenshinGlassWallpaper?,
    height: Dp,
    content: @Composable BoxScope.(DpSize) -> Unit,
) {
    BoxWithConstraints(
        Modifier.fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 12.dp)
            .height(height)
            .clip(StageShape)
            // It shows what the sliders say already.
            .clearAndSetSemantics {}
    ) {
        Canvas(Modifier.fillMaxSize()) { drawWallpaper(picture, size) }
        content(DpSize(maxWidth, maxHeight))
    }
}

/** A part of the wallpaper as large as it is on the home screen, or something colorful. */
private fun DrawScope.drawWallpaper(picture: HenshinGlassWallpaper?, area: Size) {
    if (picture == null) {
        drawRect(
            Brush.linearGradient(
                listOf(Color(0xFF0F3B3A), Color(0xFF2E7A6B), Color(0xFFE0A458), Color(0xFF6B3FA0)),
                start = Offset.Zero,
                end = Offset(area.width, area.height),
            ),
            topLeft = Offset(-area.width, -area.height),
            size = area * 3f,
        )
        return
    }
    val image = picture.image
    val zoom = maxOf(1f, area.width / image.width, area.height / image.height)
    val part = Size(area.width / zoom, area.height / zoom)
    val left = (image.width - part.width) / 2
    val top = picture.topOf(part.height)
    // What lies around it is there as well, for glass that hangs over the edge.
    translate(-left * zoom, -top * zoom) {
        drawImage(
            image,
            dstSize = IntSize((image.width * zoom).roundToInt(), (image.height * zoom).roundToInt()),
        )
    }
}

/** A pane that follows the finger and gives way to it. */
@Composable
private fun Movable(
    start: DpOffset,
    pane: DpSize,
    corner: Dp,
    stage: DpSize,
    style: GlassStyle,
    picture: HenshinGlassWallpaper?,
    content: @Composable BoxScope.() -> Unit,
) {
    val density = LocalDensity.current
    val room =
        with(density) {
            Offset(
                (stage.width - pane.width).toPx().coerceAtLeast(0f),
                (stage.height - pane.height).toPx().coerceAtLeast(0f),
            )
        }
    fun Offset.within() = Offset(x.coerceIn(0f, room.x), y.coerceIn(0f, room.y))
    var place by
        remember(room) {
            mutableStateOf(with(density) { Offset(start.x.toPx(), start.y.toPx()).within() })
        }
    var isPressed by remember { mutableStateOf(false) }
    val scale by
        animateFloatAsState(
            if (isPressed) style.pressScale else 1f,
            spring(
                stiffness = style.stiffness,
                dampingRatio = if (style.elastic) style.damping * .55f else style.damping,
            ),
            label = "press",
        )
    Pane(
        style,
        picture,
        corner,
        with(density) { stage.toSize() },
        { place },
        Modifier.offset { IntOffset(place.x.roundToInt(), place.y.roundToInt()) }
            .size(pane)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .pointerInput(room) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    isPressed = true
                    try {
                        drag(down.id) { change ->
                            place = (place + change.position - change.previousPosition).within()
                            change.consume()
                        }
                    } finally {
                        isPressed = false
                    }
                }
            },
        content,
    )
}

/** Glass on the wallpaper of an [area], at a [place] in it. */
@Composable
private fun Pane(
    style: GlassStyle,
    picture: HenshinGlassWallpaper?,
    corner: Dp,
    area: Size,
    place: () -> Offset,
    modifier: Modifier,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val placeNow by rememberUpdatedState(place)
    val scene: DrawScope.() -> Unit =
        remember(picture, area) {
            { translate(-placeNow().x, -placeNow().y) { drawWallpaper(picture, area) } }
        }
    val shape = remember(corner) { RoundedRectangle(corner) }
    val rim = remember { GlassRim() }
    val milk = (style.tint?.let(::Color) ?: Color.White).copy(alpha = style.milkAlpha)
    // The glass keeps what it has recorded of a wallpaper, also once there is another one.
    key(picture) {
        Box(
            modifier.drawBackdrop(
                backdrop = rememberCanvasBackdrop(scene),
                shape = { shape },
                effects = {
                    blur(style.blur.dp.toPx())
                    liquid(
                        style.refractionHeight.dp.toPx(),
                        style.refractionAmount.dp.toPx(),
                        style.wave.dp.toPx(),
                        depthEffect = style.depth,
                        chromaticAberration = style.chromaticAberration,
                    )
                    colorControls(
                        brightness = style.brightness,
                        contrast = style.contrast,
                        saturation = style.saturation,
                    )
                },
                highlight = null,
                shadow = {
                    if (!style.shadow) null
                    else
                        Shadow(
                            radius = style.shadowRadius.dp,
                            offset = DpOffset(0.dp, style.shadowOffset.dp),
                            color = Color(0xFF0B1220).copy(alpha = style.shadowAlpha),
                        )
                },
                onDrawSurface = { drawRect(milk) },
                onDrawFront = {
                    drawIntoCanvas {
                        rim.draw(
                            it.nativeCanvas,
                            0f,
                            0f,
                            size.width,
                            size.height,
                            corner.toPx(),
                            style.rim,
                            density,
                        )
                    }
                },
            )
        ) {
            CompositionLocalProvider(LocalContentColor provides inkOn(style, picture)) { content() }
        }
    }
}

/** Dark on glass that is mostly bright, or else white. */
private fun inkOn(style: GlassStyle, picture: HenshinGlassWallpaper?): Color {
    val behind = picture?.light ?: .4f
    val seen = ((behind - .5f) * style.contrast + .5f + style.brightness).coerceIn(0f, 1f)
    val tint = style.tint?.let { HenshinGlassWallpaper.lightOf(it) } ?: 1f
    val light = seen + (tint - seen) * style.milkAlpha
    return if (light > .58f) Dark else Color.White
}

// The presets

@Composable
fun GlassPresets(editor: HenshinGlassEditor) {
    val area = DpSize(98.dp, 84.dp)
    val density = LocalDensity.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).selectableGroup(),
        horizontalArrangement = Arrangement.SpaceAround,
    ) {
        for (preset in listOf(GlassPreset.Liquid, GlassPreset.Vibrant, GlassPreset.Gaussian)) {
            val isChosen = editor.base == preset
            val accent = MaterialTheme.colorScheme.primary
            Column(
                Modifier.selectable(isChosen, null, null, role = Role.RadioButton) {
                    editor.choose(preset)
                },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    Modifier.border(
                            2.5.dp,
                            if (isChosen) accent else Color.Transparent,
                            RoundedCornerShape(24.dp),
                        )
                        .padding(5.dp)
                        .size(area)
                        .clip(RoundedCornerShape(19.dp))
                ) {
                    val size = with(density) { area.toSize() }
                    val place = with(density) { Offset(15.dp.toPx(), 18.dp.toPx()) }
                    Canvas(Modifier.fillMaxSize()) { drawWallpaper(editor.picture, size) }
                    Pane(
                        GlassStyle.preset(preset.key),
                        editor.picture,
                        20.dp,
                        size,
                        { place },
                        Modifier.offset(15.dp, 18.dp).size(68.dp, 48.dp),
                    )
                }
                Text(
                    stringResource(preset.label),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (isChosen) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isChosen) accent else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

// What can be changed

@Composable
fun GlassLook(editor: HenshinGlassEditor) {
    val style = editor.style
    Column {
        GlassFeelRow(
            stringResource(R.string.henshin_glass_blur),
            stringResource(R.string.henshin_glass_blur_low),
            stringResource(R.string.henshin_glass_blur_high),
            style.blur,
            { editor.change(style.copy(blur = it)) },
            to = 36f,
        )
        GlassFeelRow(
            stringResource(R.string.henshin_glass_bend),
            stringResource(R.string.henshin_glass_bend_low),
            stringResource(R.string.henshin_glass_bend_high),
            style.bend,
            { editor.change(style.withBend(it)) },
        )
        GlassFeelRow(
            stringResource(R.string.henshin_glass_color),
            stringResource(R.string.henshin_glass_color_low),
            stringResource(R.string.henshin_glass_color_high),
            style.saturation,
            { editor.change(style.copy(saturation = it)) },
            from = .6f,
            to = 2.6f,
        )
    }
}

private val Tints =
    listOf(
        null to R.string.henshin_glass_tint_none,
        0xFF78BEFF.toInt() to R.string.henshin_glass_tint_blue,
        0xFF6EE1AA.toInt() to R.string.henshin_glass_tint_green,
        0xFFFFCD6E.toInt() to R.string.henshin_glass_tint_yellow,
        0xFFFF8C96.toInt() to R.string.henshin_glass_tint_pink,
        0xFF14181E.toInt() to R.string.henshin_glass_tint_dark,
    )

@Composable
fun GlassTints(editor: HenshinGlassEditor) {
    val ring = MaterialTheme.colorScheme.primary
    val edge = MaterialTheme.colorScheme.onSurface.copy(alpha = .16f)
    val clear =
        listOf(
            colorResource(android.R.color.system_accent1_200),
            colorResource(android.R.color.system_accent1_500),
            colorResource(android.R.color.system_accent1_800),
            colorResource(android.R.color.system_accent1_200),
        )
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp).selectableGroup(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        for ((tint, title) in Tints) {
            val isChosen = editor.style.tint == tint
            val name = stringResource(title)
            Box(
                Modifier.size(48.dp)
                    .selectable(isChosen, null, null, role = Role.RadioButton) {
                        editor.change(editor.style.copy(tint = tint))
                    }
                    .border(2.5.dp, if (isChosen) ring else Color.Transparent, CircleShape)
                    .padding(6.dp)
                    .clip(CircleShape)
                    .background(tint?.let { Brush.linearGradient(listOf(Color(it), Color(it))) }
                        ?: Brush.sweepGradient(clear))
                    .border(1.dp, edge, CircleShape)
                    .semantics { contentDescription = name }
            )
        }
    }
}

@Composable
fun GlassTone(editor: HenshinGlassEditor) {
    val style = editor.style
    Column {
        GlassFeelRow(
            stringResource(R.string.henshin_glass_brightness),
            stringResource(R.string.henshin_glass_brightness_low),
            stringResource(R.string.henshin_glass_brightness_high),
            style.brightness,
            { editor.change(style.copy(brightness = it)) },
            from = -.2f,
            to = .24f,
        )
        GlassFeelRow(
            stringResource(R.string.henshin_glass_contrast),
            stringResource(R.string.henshin_glass_contrast_low),
            stringResource(R.string.henshin_glass_contrast_high),
            style.contrast,
            { editor.change(style.copy(contrast = it)) },
            from = .7f,
            to = 1.4f,
        )
        GlassFeelRow(
            stringResource(R.string.henshin_glass_tint_strength),
            stringResource(R.string.henshin_glass_tint_low),
            stringResource(R.string.henshin_glass_tint_high),
            style.milk,
            { editor.change(style.copy(milk = it)) },
            to = .6f,
        )
    }
}

@Composable
fun GlassLight(editor: HenshinGlassEditor) {
    val style = editor.style
    Column {
        GlassFeelRow(
            stringResource(R.string.henshin_glass_edge),
            stringResource(R.string.henshin_glass_edge_low),
            stringResource(R.string.henshin_glass_edge_high),
            style.rim,
            { editor.change(style.withRim(it)) },
        )
        GlassFeelRow(
            stringResource(R.string.henshin_glass_shade),
            stringResource(R.string.henshin_glass_shade_low),
            stringResource(R.string.henshin_glass_shade_high),
            style.shade,
            { editor.change(style.withShade(it)) },
        )
        GlassSwitchRow(
            stringResource(R.string.henshin_glass_rainbow),
            style.chromaticAberration,
        ) {
            editor.change(editor.style.copy(chromaticAberration = it))
        }
        GlassFeelRow(
            stringResource(R.string.henshin_glass_bounce),
            stringResource(R.string.henshin_glass_bounce_low),
            stringResource(R.string.henshin_glass_bounce_high),
            style.bounce,
            { editor.change(style.withBounce(it)) },
        )
    }
}
