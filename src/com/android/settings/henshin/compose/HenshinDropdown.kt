/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.henshin.compose

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.Window
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import androidx.activity.ComponentDialog
import androidx.activity.addCallback
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.android.settings.henshin.GlassStyle
import com.android.settings.henshin.HenshinCardMaterial
import com.android.settings.henshin.HenshinGlassFragment
import com.kyant.backdrop.backdrops.rememberCanvasBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.kyant.shapes.RoundedRectangle
import kotlin.math.roundToInt

/** One line of a [HenshinDropdown]. A line that [opensPage] is apart from the choices. */
data class HenshinDropdownItem(
    val label: String,
    val isSelected: Boolean = false,
    val opensPage: Boolean = false,
    val onPick: () -> Unit,
)

/**
 * A menu that grows out of the row it belongs to. It is a window above the page, so the page does
 * not move, and its glass bends a picture of the page that was taken when it opened.
 */
object HenshinDropdown {
    /** The picture is only seen through blur, so half of the size is enough. */
    private const val PICTURE_SCALE = 2

    private var isShowing = false

    fun show(anchor: View, items: List<HenshinDropdownItem>) {
        val activity = anchor.context.findActivity() ?: return
        if (isShowing || items.isEmpty() || activity.isFinishing) return
        isShowing = true
        val window = activity.window
        val width = window.decorView.width / PICTURE_SCALE
        val height = window.decorView.height / PICTURE_SCALE
        if (width <= 0 || height <= 0 || HenshinCardMaterial.isSolid(activity)) {
            open(activity, anchor, items, picture = null)
            return
        }
        val picture = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            PixelCopy.request(
                window,
                picture,
                { result ->
                    open(activity, anchor, items, picture.takeIf { result == PixelCopy.SUCCESS })
                },
                Handler(Looper.getMainLooper()),
            )
        } catch (_: IllegalArgumentException) {
            // The window has nothing to copy yet.
            open(activity, anchor, items, picture = null)
        }
    }

    private fun open(
        activity: Activity,
        anchor: View,
        items: List<HenshinDropdownItem>,
        picture: Bitmap?,
    ) {
        if (activity.isFinishing || activity.isDestroyed || !anchor.isAttachedToWindow) {
            isShowing = false
            return
        }
        val location = IntArray(2)
        anchor.getLocationInWindow(location)
        val bounds =
            Rect(
                location[0],
                location[1],
                location[0] + anchor.width,
                location[1] + anchor.height,
            )
        val dialog = ComponentDialog(activity, android.R.style.Theme_Translucent_NoTitleBar)
        val isClosing = mutableStateOf(false)
        dialog.onBackPressedDispatcher.addCallback { isClosing.value = true }
        dialog.setOnDismissListener { isShowing = false }
        val bars =
            activity.window.decorView.rootWindowInsets?.getInsets(WindowInsets.Type.systemBars())
        dialog.setContentView(
            ComposeView(activity).apply {
                setContent {
                    HenshinSettingsTheme {
                        Menu(
                            anchor = bounds,
                            top = bars?.top ?: 0,
                            bottom = bars?.bottom ?: 0,
                            items = items,
                            picture = picture,
                            isClosing = isClosing,
                            onClosed = {
                                if (dialog.isShowing && !activity.isDestroyed) dialog.dismiss()
                            },
                        )
                    }
                }
            }
        )
        // The window has no decor before it has content.
        dialog.window?.let { cover(it, activity.window) }
        dialog.show()
    }

    /** Makes [window] lie exactly on [below], with the same bars. */
    private fun cover(window: Window, below: Window) {
        window.setLayout(MATCH_PARENT, MATCH_PARENT)
        window.setDecorFitsSystemWindows(false)
        window.setWindowAnimations(0)
        window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
        window.attributes =
            window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
        window.isStatusBarContrastEnforced = false
        window.isNavigationBarContrastEnforced = false
        @Suppress("DEPRECATION")
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        @Suppress("DEPRECATION")
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        val mask =
            WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        val appearance = below.insetsController?.systemBarsAppearance ?: 0
        window.insetsController?.setSystemBarsAppearance(appearance and mask, mask)
    }

    private fun Context.findActivity(): Activity? =
        generateSequence(this) { (it as? ContextWrapper)?.baseContext }
            .filterIsInstance<Activity>()
            .firstOrNull()

    @Composable
    private fun Menu(
        anchor: Rect,
        top: Int,
        bottom: Int,
        items: List<HenshinDropdownItem>,
        picture: Bitmap?,
        isClosing: MutableState<Boolean>,
        onClosed: () -> Unit,
    ) {
        val progress = remember { Animatable(0f) }
        LaunchedEffect(isClosing.value) {
            if (isClosing.value) {
                progress.animateTo(0f, tween(CLOSE_MILLIS))
                onClosed()
            } else {
                progress.animateTo(1f, spring(dampingRatio = .72f, stiffness = 420f))
            }
        }
        val density = LocalDensity.current
        val isDark = isSystemInDarkTheme()
        val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        val lineHeight = LINE_HEIGHT * density.fontScale.coerceAtLeast(1f)
        BoxWithConstraints(
            Modifier.fillMaxSize()
                .drawBehind {
                    drawRect(
                        Color.Black,
                        alpha = (if (isDark) .5f else .28f) * progress.value.coerceIn(0f, 1f),
                    )
                }
                .pointerInput(Unit) { detectTapGestures { isClosing.value = true } }
        ) {
            with(density) {
                val wanted = lineHeight * items.size + PADDING * 2
                val edge = EDGE.roundToPx()
                val roomBelow = constraints.maxHeight - bottom - anchor.bottom - edge
                val roomAbove = anchor.top - top - edge
                val isBelow = wanted.roundToPx() <= roomBelow || roomBelow >= roomAbove
                val height = minOf(wanted.roundToPx(), maxOf(roomBelow, roomAbove))
                val menuWidth = minOf(WIDTH, maxWidth - EDGE * 2)
                val x =
                    if (isRtl) anchor.left + edge
                    else anchor.right - edge - menuWidth.roundToPx()
                val gap = GAP.roundToPx()
                val y = if (isBelow) anchor.bottom + gap else anchor.top - gap - height
                Box(
                    // The place is from the left in both directions.
                    Modifier.align(AbsoluteAlignment.TopLeft)
                        .absoluteOffset { IntOffset(x, y) }
                        .graphicsLayer {
                            val shown = progress.value
                            transformOrigin =
                                TransformOrigin(if (isRtl) 0f else 1f, if (isBelow) 0f else 1f)
                            scaleX = lerp(.4f, 1f, shown)
                            scaleY = lerp(.2f, 1f, shown)
                            alpha = (shown * 3f).coerceIn(0f, 1f)
                        }
                        .width(menuWidth)
                        .height(height.toDp())
                        .menuGlass(picture, x, y, isDark)
                        .clip(MenuShape)
                        // The space around the lines must not close the menu.
                        .pointerInput(Unit) { detectTapGestures {} }
                ) {
                    Column(
                        Modifier.fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(PADDING)
                            .selectableGroup()
                    ) {
                        items.forEachIndexed { index, item ->
                            val order = if (isBelow) index else items.lastIndex - index
                            Line(item, lineHeight, isClosing) {
                                val start = order * .5f / items.size
                                val shown = ((progress.value - start) / .5f).coerceIn(0f, 1f)
                                alpha = shown
                                translationY = (1f - shown) * (if (isBelow) -14 else 14).dp.toPx()
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun Line(
        item: HenshinDropdownItem,
        height: Dp,
        isClosing: MutableState<Boolean>,
        entrance: GraphicsLayerScope.() -> Unit,
    ) {
        val accent = MaterialTheme.colorScheme.primary
        val onClick = {
            if (!isClosing.value) {
                isClosing.value = true
                item.onPick()
            }
        }
        val ground =
            if (item.isSelected) accent.copy(alpha = .18f) else Color.Transparent
        Row(
            Modifier.fillMaxWidth()
                .graphicsLayer(entrance)
                .heightIn(min = height)
                .clip(LineShape)
                .background(ground)
                .then(
                    if (item.opensPage) Modifier.clickable(role = Role.Button, onClick = onClick)
                    else
                        Modifier.selectable(
                            selected = item.isSelected,
                            role = Role.RadioButton,
                            onClick = onClick,
                        )
                )
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = item.label,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (item.isSelected) FontWeight.Medium else FontWeight.Normal,
                color = if (item.isSelected) accent else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.isSelected) {
                Box(Modifier.size(18.dp, 14.dp).drawBehind { drawCheck(accent) })
            } else if (item.opensPage) {
                HenshinChevron()
            }
        }
    }

    private fun DrawScope.drawCheck(color: Color) {
        val path =
            Path().apply {
                moveTo(size.width * .11f, size.height * .54f)
                lineTo(size.width * .36f, size.height * .86f)
                lineTo(size.width * .89f, size.height * .14f)
            }
        drawPath(
            path,
            color,
            style = Stroke(2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }

    /** The ground of the menu: glass over [picture], or a plain color without one. */
    @Composable
    private fun Modifier.menuGlass(picture: Bitmap?, x: Int, y: Int, isDark: Boolean): Modifier {
        val card = MaterialTheme.colorScheme.surface
        val plain = if (isDark) Color(0xFF2C2C30) else card
        val edge = if (isDark) Color.White.copy(alpha = .22f) else Color.Black.copy(alpha = .08f)
        val border =
            Modifier.drawBehind {
                val line = 1.dp.toPx()
                drawRoundRect(
                    edge,
                    topLeft = Offset(line / 2, line / 2),
                    size = Size(size.width - line, size.height - line),
                    cornerRadius =
                        CornerRadius(CORNER.toPx() - line / 2),
                    style = Stroke(line),
                )
            }
        if (picture == null) return this.background(plain, MenuShape).then(border)
        val context = LocalContext.current
        val style: GlassStyle = remember { HenshinGlassFragment.readStyle(context) }
        val image = remember(picture) { picture.asImageBitmap() }
        val scene: DrawScope.() -> Unit =
            remember(image, x, y) {
                {
                    drawImage(
                        image,
                        dstOffset = IntOffset(-x, -y),
                        dstSize = IntSize(image.width * PICTURE_SCALE, image.height * PICTURE_SCALE),
                        filterQuality = FilterQuality.Low,
                    )
                }
            }
        val backdrop = rememberCanvasBackdrop(scene)
        val shape = remember { RoundedRectangle(CORNER) }
        return this.drawBackdrop(
                backdrop = backdrop,
                shape = { shape },
                effects = {
                    // Sharp text of the page would show through the labels.
                    blur(style.blur.coerceAtLeast(MIN_BLUR).dp.toPx())
                    colorControls(saturation = style.saturation)
                },
                highlight = null,
                shadow = null,
                onDrawSurface = { drawRect(plain.copy(alpha = if (isDark) .74f else .8f)) },
            )
            .then(border)
    }

    private const val CLOSE_MILLIS = 170
    private const val MIN_BLUR = 18f
    private val CORNER = 26.dp
    private val WIDTH = 224.dp
    private val EDGE = 16.dp
    /** Less than [EDGE], which the room is measured with. */
    private val GAP = 7.dp
    private val PADDING = 7.dp
    private val LINE_HEIGHT = 46.dp
    private val MenuShape = RoundedCornerShape(CORNER)
    private val LineShape = RoundedCornerShape(19.dp)
}
