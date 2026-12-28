/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.henshin.compose

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.android.settings.R
import com.android.settings.henshin.GlassColorField
import com.android.settings.henshin.GlassPreset
import com.android.settings.henshin.GlassStyle
import com.android.settings.henshin.HenshinGlassEditor
import com.android.settings.henshin.HenshinGlassIntensity
import com.kyant.backdrop.backdrops.rememberCanvasBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.highlight.HighlightStyle
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.RoundedRectangle
import kotlin.math.roundToInt

private fun Float.dpText() = "${roundToInt()} dp"

private fun Float.percentText() = "${(this * 100).roundToInt()}%"

private fun Float.timesText() = "%.2f".format(this)

/** The style with one color changed, or with the color of the theme back. */
private fun GlassStyle.withColor(field: GlassColorField, color: Int?): GlassStyle =
    when (field) {
        GlassColorField.TINT -> copy(tint = color)
        GlassColorField.SURFACE -> copy(surfaceColor = color)
        GlassColorField.HIGHLIGHT -> copy(highlightColor = color)
        GlassColorField.BORDER -> copy(borderColor = color)
        GlassColorField.SHADOW -> copy(shadowColor = color)
    }

private fun GlassStyle.colorOf(field: GlassColorField): Int? =
    when (field) {
        GlassColorField.TINT -> tint
        GlassColorField.SURFACE -> surfaceColor
        GlassColorField.HIGHLIGHT -> highlightColor
        GlassColorField.BORDER -> borderColor
        GlassColorField.SHADOW -> shadowColor
    }

@Composable
private fun glassTitle(field: GlassColorField): String =
    stringResource(
        when (field) {
            GlassColorField.TINT -> R.string.henshin_glass_tint_color
            GlassColorField.SURFACE -> R.string.henshin_glass_surface_color
            GlassColorField.HIGHLIGHT -> R.string.henshin_glass_highlight_color
            GlassColorField.BORDER -> R.string.henshin_glass_border_color
            GlassColorField.SHADOW -> R.string.henshin_glass_shadow_color
        }
    )

/** Sticky live preview of the glass: draggable tile, volume pill, scene/theme chips, and presets. */
@Composable
fun GlassPreviewCard(editor: HenshinGlassEditor) {
    val style = editor.style
    val systemNight = isSystemInDarkTheme()
    var previewDark by remember(systemNight) { mutableStateOf(systemNight) }
    var gridScene by remember { mutableStateOf(true) }
    HenshinCategory {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PreviewChip(
                label = stringResource(R.string.henshin_glass_bg_soft),
                selected = !gridScene,
                onClick = { gridScene = false },
            )
            PreviewChip(
                label = stringResource(R.string.henshin_glass_bg_grid),
                selected = gridScene,
                onClick = { gridScene = true },
            )
            PreviewChip(
                label =
                    stringResource(
                        if (previewDark) R.string.henshin_glass_theme_dark
                        else R.string.henshin_glass_theme_light
                    ),
                selected = previewDark,
                onClick = { previewDark = !previewDark },
            )
        }
        GlassSample(
            style = style,
            night = previewDark,
            grid = gridScene,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        GlassChoiceRow(
            title = stringResource(R.string.henshin_glass_preset),
            choices =
                listOf(
                    stringResource(R.string.henshin_glass_preset_liquid),
                    stringResource(R.string.henshin_glass_preset_vibrant),
                    stringResource(R.string.henshin_glass_preset_gaussian),
                    stringResource(R.string.henshin_glass_preset_custom),
                ),
            selected = style.preset.ordinal,
            onSelect = { index ->
                editor.style =
                    when (GlassPreset.entries[index]) {
                        GlassPreset.Liquid -> GlassStyle.Liquid
                        GlassPreset.Vibrant -> GlassStyle.Vibrant
                        GlassPreset.Gaussian -> GlassStyle.Gaussian
                        GlassPreset.Custom -> style
                    }
            },
        )
    }
}

@Composable
private fun PreviewChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val bg =
        if (selected) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.surfaceVariant
    val fg =
        if (selected) MaterialTheme.colorScheme.onPrimary
        else MaterialTheme.colorScheme.onSurfaceVariant
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = fg,
        modifier =
            Modifier.clip(RoundedCornerShape(10.dp))
                .background(bg)
                .clickable(onClick = onClick)
                .padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

/** Interactive preview scene with a draggable Control Center tile and a volume pill. */
@Composable
private fun GlassSample(
    style: GlassStyle,
    night: Boolean,
    grid: Boolean,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val scene: DrawScope.() -> Unit = remember(night, grid) { { drawScene(night, grid) } }
    val backdrop = rememberCanvasBackdrop(scene)
    val interaction = remember { MutableInteractionSource() }
    val isPressed by interaction.collectIsPressedAsState()
    val damping = if (style.elastic) style.damping * .55f else style.damping
    val scale by
        animateFloatAsState(
            targetValue = if (isPressed) style.pressScale else 1f,
            animationSpec = spring(stiffness = style.stiffness, dampingRatio = damping),
            label = "glassScale",
        )
    val sink by
        animateFloatAsState(
            targetValue = if (isPressed) style.pressDepth else 0f,
            animationSpec = spring(stiffness = style.stiffness, dampingRatio = style.damping),
            label = "glassSink",
        )
    val corner = HenshinGlassIntensity.corner(style.corner)
    val tileShape = RoundedRectangle(corner)
    val pillShape = RoundedRectangle(24.dp)
    val surface = MaterialTheme.colorScheme.surface
    // Keep preview glass translucent so blur, refraction, and grid lines show through vividly.
    // GlassStyle.Liquid defaults tintAlpha to 1f (opaque surface fallback in SystemUI).
    val previewAlpha = (style.tintAlpha * 0.34f).coerceIn(0f, 0.55f)
    val ground =
        (style.surfaceColor?.let(::Color) ?: style.tint?.let(::Color) ?: surface).copy(
            alpha = previewAlpha
        )
    val textPrimary = if (night) Color(0xFFFFFFFF) else Color(0xFF0F172A)
    val textSecondary = if (night) Color(0xFFE2E8F0) else Color(0xFF1E293B)
    var offsetX by remember { mutableFloatStateOf(with(density) { 14.dp.toPx() }) }
    var offsetY by remember { mutableFloatStateOf(with(density) { 26.dp.toPx() }) }
    val tileW = 166.dp
    val tileH = 92.dp

    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(172.dp)
            .graphicsLayer { clip = true }
            .clip(RoundedCornerShape(18.dp))
    ) {
        val maxXPx = with(density) { (maxWidth - tileW - 8.dp).toPx().coerceAtLeast(0f) }
        val maxYPx = with(density) { (maxHeight - tileH - 8.dp).toPx().coerceAtLeast(0f) }

        // Background scene drawn via rememberCanvasBackdrop (reused by both glass surfaces)
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize(), onDraw = scene)

        // Volume pill reference (stationary right-bottom)
        Box(
            Modifier.align(Alignment.BottomEnd)
                .padding(end = 14.dp, bottom = 14.dp)
                .width(134.dp)
                .height(44.dp)
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { pillShape },
                    effects = {
                        blur(style.blur.dp.toPx())
                        lens(
                            style.refractionHeight.dp.toPx(),
                            style.refractionAmount.dp.toPx(),
                            depthEffect = style.depth,
                            chromaticAberration = style.chromaticAberration,
                        )
                        colorControls(
                            brightness = style.brightness,
                            contrast = style.contrast,
                            saturation = style.saturation,
                        )
                    },
                    onDrawSurface = { drawRect(ground) },
                    onDrawFront = {
                        if (style.border) {
                            val edge =
                                style.borderColor?.let(::Color) ?: Color.White.copy(alpha = .35f)
                            val line = 1.dp.toPx()
                            drawRoundRect(
                                color = edge.copy(alpha = edge.alpha * style.borderAlpha),
                                topLeft = Offset(line / 2, line / 2),
                                size = Size(size.width - line, size.height - line),
                                cornerRadius = CornerRadius(24.dp.toPx()),
                                style = Stroke(line),
                            )
                        }
                    },
                )
                .clip(pillShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.henshin_glass_preview_pill),
                style = MaterialTheme.typography.labelMedium,
                color = textPrimary,
            )
        }

        // Draggable Control Center tile
        Box(
            Modifier.offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
                .size(width = tileW, height = tileH)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationY = sink.dp.toPx()
                }
                .pointerInput(maxXPx, maxYPx) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        offsetX = (offsetX + dragAmount.x).coerceIn(0f, maxXPx)
                        offsetY = (offsetY + dragAmount.y).coerceIn(0f, maxYPx)
                    }
                }
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { tileShape },
                    effects = {
                        blur(style.blur.dp.toPx())
                        lens(
                            style.refractionHeight.dp.toPx(),
                            style.refractionAmount.dp.toPx(),
                            depthEffect = style.depth,
                            chromaticAberration = style.chromaticAberration,
                        )
                        colorControls(
                            brightness = style.brightness,
                            contrast = style.contrast,
                            saturation = style.saturation,
                        )
                    },
                    highlight = {
                        if (!style.highlight) null
                        else
                            Highlight(
                                width = style.highlightWidth.dp,
                                blurRadius = style.highlightBlur.dp,
                                alpha =
                                    if (night) style.highlightAlpha * .8f else style.highlightAlpha,
                                style =
                                    style.highlightColor?.let {
                                        HighlightStyle.Default(color = Color(it))
                                    } ?: HighlightStyle.Default,
                            )
                    },
                    shadow = {
                        if (!style.shadow) null
                        else
                            Shadow(
                                radius = style.shadowRadius.dp,
                                offset = DpOffset(0.dp, style.shadowOffset.dp),
                                color =
                                    (style.shadowColor?.let(::Color) ?: Color(0xFF0B1220)).copy(
                                        alpha =
                                            if (night) style.shadowAlpha * .6f
                                            else style.shadowAlpha
                                    ),
                            )
                    },
                    onDrawSurface = { drawRect(ground) },
                    onDrawFront = {
                        if (style.border) {
                            val edge =
                                style.borderColor?.let(::Color) ?: Color.White.copy(alpha = .35f)
                            val line = 1.dp.toPx()
                            drawRoundRect(
                                color = edge.copy(alpha = edge.alpha * style.borderAlpha),
                                topLeft = Offset(line / 2, line / 2),
                                size = Size(size.width - line, size.height - line),
                                cornerRadius = CornerRadius(corner.toPx()),
                                style = Stroke(line),
                            )
                        }
                        if (isPressed && style.touchHighlight) {
                            drawRoundRect(
                                color = Color.White.copy(alpha = .1f),
                                cornerRadius = CornerRadius(corner.toPx()),
                            )
                        }
                    },
                )
                .clip(tileShape)
                .clickable(interactionSource = interaction, indication = null) {}
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        Modifier.size(30.dp).clip(CircleShape).background(Color(0xFF007AFF)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("W", style = MaterialTheme.typography.labelMedium, color = Color.White)
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.henshin_glass_preview_tile_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = textPrimary,
                        )
                        Text(
                            text = stringResource(R.string.henshin_glass_preview_tile_status),
                            style = MaterialTheme.typography.bodySmall,
                            color = textSecondary,
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.henshin_glass_preview_drag_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = textSecondary,
                )
            }
        }
    }
}

/** A lively picture behind the glass: color, light, and optional high-contrast grid lines to bend. */
private fun DrawScope.drawScene(night: Boolean, grid: Boolean) {
    drawRect(if (night) Color(0xFF0F172A) else Color(0xFFE6EEFA))
    drawCircle(
        color = Color(0xFF3B82F6).copy(alpha = .85f),
        radius = size.minDimension * .62f,
        center = Offset(size.width * .16f, size.height * .22f),
    )
    drawCircle(
        color = Color(0xFF14B8A6).copy(alpha = .75f),
        radius = size.minDimension * .55f,
        center = Offset(size.width * .56f, size.height * .82f),
    )
    drawCircle(
        color = Color(0xFFF59E0B).copy(alpha = .78f),
        radius = size.minDimension * .48f,
        center = Offset(size.width * .92f, size.height * .88f),
    )
    drawCircle(
        color = Color(0xFF8B5CF6).copy(alpha = .72f),
        radius = size.minDimension * .42f,
        center = Offset(size.width * .78f, size.height * .10f),
    )
    if (grid) {
        val lineColor = (if (night) Color.White else Color(0xFF0F172A)).copy(alpha = if (night) .18f else .14f)
        val step = size.height / 6f
        var x = step
        while (x < size.width) {
            drawLine(lineColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 2f)
            x += step
        }
        var y = step
        while (y < size.height) {
            drawLine(lineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 2f)
            y += step
        }
        drawLine(
            Color.White.copy(alpha = if (night) .45f else .75f),
            Offset(size.width * .08f, size.height * .92f),
            Offset(size.width * .88f, size.height * .08f),
            strokeWidth = 6f,
            cap = StrokeCap.Round,
        )
    }
    drawCircle(
        color = Color.White.copy(alpha = if (night) .55f else .9f),
        radius = size.minDimension * .08f,
        center = Offset(size.width * .85f, size.height * .26f),
    )
}

@Composable
fun GlassShapeCard(editor: HenshinGlassEditor) {
    val style = editor.style
    HenshinCategory {
        GlassSliderRow(
            title = stringResource(R.string.henshin_glass_corner),
            value = style.corner.toString(),
            from = 0f,
            to = 100f,
            current = style.corner.toFloat(),
            steps = 99,
            onChange = { editor.style = style.copy(corner = it.roundToInt()) },
        )
        GlassSliderRow(
            title = stringResource(R.string.henshin_glass_blur),
            value = style.blur.dpText(),
            from = 0f,
            to = GlassStyle.MAX_BLUR,
            current = style.blur,
            onChange = { editor.style = style.copy(blur = it) },
        )
        GlassSliderRow(
            title = stringResource(R.string.henshin_glass_saturation),
            value = style.saturation.timesText(),
            from = GlassStyle.MIN_SATURATION,
            to = 3f,
            current = style.saturation,
            onChange = { editor.style = style.copy(saturation = it) },
        )
        GlassSliderRow(
            title = stringResource(R.string.henshin_glass_brightness),
            value = style.brightness.timesText(),
            from = -1f,
            to = 1f,
            current = style.brightness,
            onChange = { editor.style = style.copy(brightness = it) },
        )
        GlassSliderRow(
            title = stringResource(R.string.henshin_glass_contrast),
            value = style.contrast.timesText(),
            from = .5f,
            to = 1.5f,
            current = style.contrast,
            onChange = { editor.style = style.copy(contrast = it) },
        )
    }
}

@Composable
fun GlassRefractionCard(editor: HenshinGlassEditor) {
    val style = editor.style
    HenshinCategory {
        GlassSliderRow(
            title = stringResource(R.string.henshin_glass_refraction_height),
            value = style.refractionHeight.dpText(),
            from = 0f,
            to = 60f,
            current = style.refractionHeight,
            onChange = { editor.style = style.copy(refractionHeight = it) },
        )
        GlassSliderRow(
            title = stringResource(R.string.henshin_glass_refraction_amount),
            value = style.refractionAmount.dpText(),
            from = 0f,
            to = 80f,
            current = style.refractionAmount,
            onChange = { editor.style = style.copy(refractionAmount = it) },
        )
        GlassSwitchRow(
            title = stringResource(R.string.henshin_glass_depth),
            checked = style.depth,
            onChange = { editor.style = style.copy(depth = it) },
        )
        GlassSwitchRow(
            title = stringResource(R.string.henshin_glass_chromatic),
            checked = style.chromaticAberration,
            onChange = { editor.style = style.copy(chromaticAberration = it) },
        )
    }
}

@Composable
fun GlassColorsCard(editor: HenshinGlassEditor) {
    val style = editor.style
    val theme = MaterialTheme.colorScheme
    HenshinCategory {
        GlassColorRow(
            title = glassTitle(GlassColorField.TINT),
            color = style.tint,
            themeColor = theme.surface,
            onPick = { editor.picking = GlassColorField.TINT },
            onClear = { editor.style = style.withColor(GlassColorField.TINT, null) },
        )
        GlassSliderRow(
            title = stringResource(R.string.henshin_glass_tint_opacity),
            value = style.tintAlpha.percentText(),
            from = 0f,
            to = 1f,
            current = style.tintAlpha,
            onChange = { editor.style = style.copy(tintAlpha = it) },
        )
        GlassColorRow(
            title = glassTitle(GlassColorField.SURFACE),
            color = style.surfaceColor,
            themeColor = theme.surface,
            onPick = { editor.picking = GlassColorField.SURFACE },
            onClear = { editor.style = style.withColor(GlassColorField.SURFACE, null) },
        )
        GlassColorRow(
            title = glassTitle(GlassColorField.HIGHLIGHT),
            color = style.highlightColor,
            themeColor = Color.White,
            onPick = { editor.picking = GlassColorField.HIGHLIGHT },
            onClear = { editor.style = style.withColor(GlassColorField.HIGHLIGHT, null) },
        )
        GlassColorRow(
            title = glassTitle(GlassColorField.BORDER),
            color = style.borderColor,
            themeColor = theme.outline,
            onPick = { editor.picking = GlassColorField.BORDER },
            onClear = { editor.style = style.withColor(GlassColorField.BORDER, null) },
        )
        GlassColorRow(
            title = glassTitle(GlassColorField.SHADOW),
            color = style.shadowColor,
            themeColor = Color(0xFF0B1220),
            onPick = { editor.picking = GlassColorField.SHADOW },
            onClear = { editor.style = style.withColor(GlassColorField.SHADOW, null) },
        )
    }
    GlassColorDialog(editor)
}

@Composable
private fun GlassColorDialog(editor: HenshinGlassEditor) {
    val field = editor.picking ?: return
    val current = editor.style.colorOf(field)
    var color by remember(field) { mutableStateOf(current) }
    val fallback =
        when (field) {
            GlassColorField.HIGHLIGHT -> Color.White
            GlassColorField.SHADOW -> Color(0xFF0B1220)
            else -> MaterialTheme.colorScheme.primary
        }
    Dialog(onDismissRequest = { editor.picking = null }) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = colorResource(R.color.henshin_alert_bg),
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            Column(
                Modifier.padding(20.dp).verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = glassTitle(field),
                    style = MaterialTheme.typography.titleMedium,
                )
                GlassColorPicker(
                    initial = color,
                    fallback = fallback,
                    onChange = { color = it },
                    modifier = Modifier.padding(top = 12.dp),
                )
                Row(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                    GlassDialogButton(
                        text = stringResource(R.string.henshin_glass_color_clear),
                        modifier = Modifier.weight(1f),
                    ) {
                        editor.style = editor.style.withColor(field, null)
                        editor.picking = null
                    }
                    GlassDialogButton(
                        text = stringResource(R.string.cancel),
                        modifier = Modifier.weight(1f),
                    ) {
                        editor.picking = null
                    }
                    GlassDialogButton(
                        text = stringResource(android.R.string.ok),
                        isPrimary = true,
                        modifier = Modifier.weight(1f),
                    ) {
                        editor.style = editor.style.withColor(field, color)
                        editor.picking = null
                    }
                }
            }
        }
    }
}

@Composable
private fun GlassDialogButton(
    text: String,
    modifier: Modifier = Modifier,
    isPrimary: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        modifier =
            modifier.padding(horizontal = 3.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onClick)
                .padding(vertical = 12.dp),
        contentAlignment = androidx.compose.ui.Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color =
                if (isPrimary) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
fun GlassLightCard(editor: HenshinGlassEditor) {
    val style = editor.style
    HenshinCategory {
        GlassSwitchRow(
            title = stringResource(R.string.henshin_glass_highlight),
            checked = style.highlight,
            onChange = { editor.style = style.copy(highlight = it) },
        )
        GlassSliderRow(
            title = stringResource(R.string.henshin_glass_highlight_width),
            value = style.highlightWidth.dpText(),
            from = 0f,
            to = 4f,
            current = style.highlightWidth,
            onChange = { editor.style = style.copy(highlightWidth = it) },
        )
        GlassSliderRow(
            title = stringResource(R.string.henshin_glass_highlight_blur),
            value = style.highlightBlur.dpText(),
            from = 0f,
            to = 8f,
            current = style.highlightBlur,
            onChange = { editor.style = style.copy(highlightBlur = it) },
        )
        GlassSliderRow(
            title = stringResource(R.string.henshin_glass_highlight_opacity),
            value = style.highlightAlpha.percentText(),
            from = 0f,
            to = 1f,
            current = style.highlightAlpha,
            onChange = { editor.style = style.copy(highlightAlpha = it) },
        )
        GlassSwitchRow(
            title = stringResource(R.string.henshin_glass_border),
            checked = style.border,
            onChange = { editor.style = style.copy(border = it) },
        )
        GlassSliderRow(
            title = stringResource(R.string.henshin_glass_border_opacity),
            value = style.borderAlpha.percentText(),
            from = 0f,
            to = 1f,
            current = style.borderAlpha,
            onChange = { editor.style = style.copy(borderAlpha = it) },
        )
    }
}

@Composable
fun GlassShadowCard(editor: HenshinGlassEditor) {
    val style = editor.style
    HenshinCategory {
        GlassSwitchRow(
            title = stringResource(R.string.henshin_glass_shadow_enabled),
            checked = style.shadow,
            onChange = { editor.style = style.copy(shadow = it) },
        )
        GlassSliderRow(
            title = stringResource(R.string.henshin_glass_shadow_radius),
            value = style.shadowRadius.dpText(),
            from = 0f,
            to = 40f,
            current = style.shadowRadius,
            onChange = { editor.style = style.copy(shadowRadius = it) },
        )
        GlassSliderRow(
            title = stringResource(R.string.henshin_glass_shadow_offset),
            value = style.shadowOffset.dpText(),
            from = -20f,
            to = 20f,
            current = style.shadowOffset,
            onChange = { editor.style = style.copy(shadowOffset = it) },
        )
        GlassSliderRow(
            title = stringResource(R.string.henshin_glass_shadow_opacity),
            value = style.shadowAlpha.percentText(),
            from = 0f,
            to = .6f,
            current = style.shadowAlpha,
            onChange = { editor.style = style.copy(shadowAlpha = it) },
        )
    }
}

@Composable
fun GlassInteractionCard(editor: HenshinGlassEditor) {
    val style = editor.style
    HenshinCategory {
        GlassSliderRow(
            title = stringResource(R.string.henshin_glass_press_scale),
            value = style.pressScale.timesText(),
            from = GlassStyle.MIN_PRESS_SCALE,
            to = GlassStyle.MAX_PRESS_SCALE,
            current = style.pressScale,
            onChange = { editor.style = style.copy(pressScale = it) },
        )
        GlassSliderRow(
            title = stringResource(R.string.henshin_glass_press_depth),
            value = style.pressDepth.dpText(),
            from = 0f,
            to = 8f,
            current = style.pressDepth,
            onChange = { editor.style = style.copy(pressDepth = it) },
        )
        GlassSwitchRow(
            title = stringResource(R.string.henshin_glass_elastic),
            checked = style.elastic,
            onChange = { editor.style = style.copy(elastic = it) },
        )
        GlassSliderRow(
            title = stringResource(R.string.henshin_glass_drag),
            value = style.dragResponsiveness.timesText(),
            from = .2f,
            to = 2f,
            current = style.dragResponsiveness,
            onChange = { editor.style = style.copy(dragResponsiveness = it) },
        )
        GlassSliderRow(
            title = stringResource(R.string.henshin_glass_stiffness),
            value = style.stiffness.roundToInt().toString(),
            from = GlassStyle.MIN_STIFFNESS,
            to = 2000f,
            current = style.stiffness,
            onChange = { editor.style = style.copy(stiffness = it) },
        )
        GlassSliderRow(
            title = stringResource(R.string.henshin_glass_damping),
            value = style.damping.timesText(),
            from = .1f,
            to = 2f,
            current = style.damping,
            onChange = { editor.style = style.copy(damping = it) },
        )
        GlassSwitchRow(
            title = stringResource(R.string.henshin_glass_touch_highlight),
            checked = style.touchHighlight,
            onChange = { editor.style = style.copy(touchHighlight = it) },
        )
    }
}
