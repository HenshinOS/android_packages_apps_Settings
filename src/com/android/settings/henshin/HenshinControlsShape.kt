/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.henshin

import android.content.Context
import android.content.res.Configuration
import android.database.ContentObserver
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.AttributeSet
import android.view.View
import android.widget.SeekBar
import android.widget.TextView
import androidx.preference.Preference
import androidx.preference.PreferenceViewHolder
import com.android.settings.R
import com.android.settings.system.ShadePanelsPreferenceController

/** How square or round the blocks of the control center and Settings cards are. */
object HenshinControlsShape {
    /** SystemUI reads it. */
    const val KEY = "henshin_controls_corner"
    /** Settings and SettingsIntelligence read it. */
    const val CARD_KEY = "henshin_settings_card_corner"
    const val DEFAULT = 50

    fun read(context: Context) =
        Settings.Secure.getInt(context.contentResolver, KEY, DEFAULT).coerceIn(0, 100)

    fun save(context: Context, value: Int) {
        Settings.Secure.putInt(context.contentResolver, KEY, value.coerceIn(0, 100))
    }

    fun readCard(context: Context) =
        Settings.Secure.getInt(context.contentResolver, CARD_KEY, DEFAULT).coerceIn(0, 100)

    fun saveCard(context: Context, value: Int) {
        Settings.Secure.putInt(context.contentResolver, CARD_KEY, value.coerceIn(0, 100))
    }

    /** The corner in dp, matching HenshinGlass of SystemUI (`8dp -> 26dp -> 40dp`). */
    fun corner(value: Int) =
        if (value < 50) 8f + 18f * value / 50f else 26f + 14f * (value - 50) / 50f
}

/**
 * Appearance > Corners card: independent sliders and live previews for Control center / QS
 * blocks (`henshin_controls_corner`) and Settings cards (`henshin_settings_card_corner`).
 */
class HenshinControlsShapePreference(context: Context, attrs: AttributeSet) :
    Preference(context, attrs) {
    private val observer =
        object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                updateVisibility()
                notifyChanged()
            }
        }

    init {
        layoutResource = R.layout.henshin_controls_shape
        isSelectable = false
        isPersistent = false
        updateVisibility()
    }

    private fun isQsCornerVisible(): Boolean =
        ShadePanelsPreferenceController.isDualShadeAvailable(context) &&
            Settings.Secure.getInt(context.contentResolver, HenshinControlsPreference.STYLE, 0) == 0

    /** Always visible so Settings card corners can be adjusted on every device. */
    private fun updateVisibility() {
        isVisible = true
        parent?.isVisible = true
    }

    override fun onAttached() {
        super.onAttached()
        updateVisibility()
        val uri = Settings.Secure.getUriFor(HenshinControlsPreference.STYLE)
        context.contentResolver.registerContentObserver(uri, false, observer)
    }

    override fun onDetached() {
        context.contentResolver.unregisterContentObserver(observer)
        super.onDetached()
    }

    override fun onBindViewHolder(holder: PreferenceViewHolder) {
        super.onBindViewHolder(holder)
        val qsSection = holder.findViewById(R.id.henshin_qs_shape_section)
        qsSection?.visibility = if (isQsCornerVisible()) View.VISIBLE else View.GONE

        val bar = holder.findViewById(R.id.henshin_shape_slider) as SeekBar
        val sample = holder.findViewById(R.id.henshin_shape_sample) as HenshinShapeSample
        val qsValue = holder.findViewById(R.id.henshin_shape_value) as TextView
        bar.setOnSeekBarChangeListener(null)
        bar.progress = HenshinControlsShape.read(context)
        sample.value = bar.progress
        qsValue.text = "${bar.progress}%"
        bar.setOnSeekBarChangeListener(
            object : SeekBar.OnSeekBarChangeListener {
                private var isHeld = false

                override fun onStartTrackingTouch(view: SeekBar) {
                    isHeld = true
                }

                override fun onStopTrackingTouch(view: SeekBar) {
                    isHeld = false
                    HenshinControlsShape.save(context, view.progress)
                }

                override fun onProgressChanged(view: SeekBar, progress: Int, fromUser: Boolean) {
                    sample.value = progress
                    qsValue.text = "$progress%"
                    if (fromUser && !isHeld) HenshinControlsShape.save(context, progress)
                }
            }
        )

        val cardBar = holder.findViewById(R.id.henshin_card_shape_slider) as SeekBar
        val cardSample = holder.findViewById(R.id.henshin_card_shape_sample) as HenshinCardShapeSample
        val cardValue = holder.findViewById(R.id.henshin_card_shape_value) as TextView
        cardBar.setOnSeekBarChangeListener(null)
        cardBar.progress = HenshinControlsShape.readCard(context)
        cardSample.value = cardBar.progress
        cardValue.text = "${cardBar.progress}%"
        cardBar.setOnSeekBarChangeListener(
            object : SeekBar.OnSeekBarChangeListener {
                private var isHeld = false

                override fun onStartTrackingTouch(view: SeekBar) {
                    isHeld = true
                }

                override fun onStopTrackingTouch(view: SeekBar) {
                    isHeld = false
                    HenshinControlsShape.saveCard(context, view.progress)
                }

                override fun onProgressChanged(view: SeekBar, progress: Int, fromUser: Boolean) {
                    cardSample.value = progress
                    cardValue.text = "$progress%"
                    if (fromUser && !isHeld) HenshinControlsShape.saveCard(context, progress)
                }
            }
        )
    }
}

/** The top of the control center at about three quarters of its size. */
class HenshinShapeSample(context: Context, attrs: AttributeSet) : View(context, attrs) {
    var value = 50
        set(value) {
            field = value
            invalidate()
        }

    private val isDark =
        context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
            Configuration.UI_MODE_NIGHT_YES
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG)
    private val mask = Path()
    private val accent = context.getColor(R.color.henshin_icon_blue)
    private val glass = if (isDark) 0x4DFFFFFF else 0xA6FFFFFF.toInt()
    /** Behind what is white while it is on, as in SystemUI. */
    private val idle = if (isDark) glass else 0x3355647E
    private val soft = if (isDark) 0x40FFFFFF else 0x29000000
    private val text = if (isDark) 0xE6FFFFFF.toInt() else 0xB3000000.toInt()
    private var gradient: Shader? = null

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val density = resources.displayMetrics.density
        gradient =
            LinearGradient(
                0f,
                0f,
                w / density,
                h / density,
                if (isDark) intArrayOf(0xff253e89.toInt(), 0xff63479d.toInt(), 0xffb2606d.toInt())
                else intArrayOf(0xff6ba9ff.toInt(), 0xffb4aeff.toInt(), 0xffffb18a.toInt()),
                null,
                Shader.TileMode.CLAMP,
            )
    }

    override fun onDraw(canvas: Canvas) {
        val density = resources.displayMetrics.density
        canvas.scale(density, density)
        val w = width / density
        val h = height / density
        mask.rewind()
        mask.addRoundRect(0f, 0f, w, h, 20f, 20f, Path.Direction.CW)
        canvas.clipPath(mask)
        ink.shader = gradient
        canvas.drawPaint(ink)
        ink.shader = null

        val corner = HenshinControlsShape.corner(value) * SCALE
        val top = (h - 2 * TILE - GAP) / 2
        val left = (w - 2 * (SLIM + GAP) - CARD - 2 * (GAP + TILE)) / 2
        for (i in 0..1) {
            val x = left + i * (SLIM + GAP)
            val bottom = top + 2 * TILE + GAP
            canvas.box(x, top, SLIM, bottom - top, corner, idle)
            canvas.save()
            canvas.clipRect(x, top + 30f + 26f * i, x + SLIM, bottom)
            canvas.box(x, top, SLIM, bottom - top, corner, ON)
            canvas.restore()
        }
        val card = left + 2 * (SLIM + GAP)
        canvas.box(card, top, CARD, 2 * TILE + GAP, corner, glass)
        for (i in 0..1) {
            val y = top + 11f + 46f * i
            canvas.box(card + 11f, y, 36f, 36f, corner * .81f, if (i == 0) accent else soft)
            canvas.box(card + 56f, y + 11f, 44f - 8f * i, 5f, 2.5f, text)
            canvas.box(card + 56f, y + 21f, 30f, 4f, 2f, soft)
        }
        for (i in 0..3) {
            val x = card + CARD + GAP + i % 2 * (TILE + GAP)
            val y = top + i / 2 * (TILE + GAP)
            canvas.box(x, y, TILE, TILE, corner, if (i == 1) ON else idle)
        }
    }

    private fun Canvas.box(x: Float, y: Float, w: Float, h: Float, corner: Float, color: Int) {
        ink.color = color
        val radius = minOf(corner, w / 2, h / 2)
        drawRoundRect(x, y, x + w, y + h, radius, radius, ink)
    }

    private companion object {
        const val SCALE = .7f
        const val GAP = 8f
        const val TILE = 48f
        const val SLIM = 32f
        const val CARD = 112f
        const val ON = 0xFFFFFFFF.toInt()
    }
}

/** Mini preview of grouped Settings cards and search pill responding to [value] (0..100). */
class HenshinCardShapeSample(context: Context, attrs: AttributeSet) : View(context, attrs) {
    var value = 50
        set(value) {
            field = value
            invalidate()
        }

    private val ink = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
    private val mask = Path()
    private val bgColor = context.getColor(R.color.henshin_bg)
    private val cardColor = context.getColor(R.color.henshin_card)
    private val sepColor = context.getColor(R.color.henshin_separator)
    private val labelColor = context.getColor(R.color.henshin_label)
    private val detailColor = context.getColor(R.color.henshin_detail)
    private val blue = context.getColor(R.color.henshin_icon_blue)
    private val green = context.getColor(R.color.henshin_switch_on)
    private val orange = 0xFFFF9500.toInt()

    override fun onDraw(canvas: Canvas) {
        val density = resources.displayMetrics.density
        canvas.scale(density, density)
        val w = width / density
        val h = height / density

        mask.rewind()
        mask.addRoundRect(0f, 0f, w, h, 20f, 20f, Path.Direction.CW)
        canvas.clipPath(mask)

        ink.color = bgColor
        canvas.drawPaint(ink)

        val corner = HenshinControlsShape.corner(value) * 0.72f
        val padX = 16f
        val cardW = w - padX * 2f

        // Grouped 2-row card preview
        val cardTop = 12f
        val rowH = 32f
        val cardH = rowH * 2f
        val rCard = minOf(corner, cardW / 2f, cardH / 2f)
        ink.color = cardColor
        canvas.drawRoundRect(padX, cardTop, padX + cardW, cardTop + cardH, rCard, rCard, ink)
        stroke.color = sepColor
        canvas.drawRoundRect(padX + 0.5f, cardTop + 0.5f, padX + cardW - 0.5f, cardTop + cardH - 0.5f, rCard, rCard, stroke)

        // Internal hairline divider
        ink.color = sepColor
        canvas.drawRect(padX + 46f, cardTop + rowH - 0.4f, padX + cardW, cardTop + rowH + 0.4f, ink)

        val iconColors = intArrayOf(orange, blue)
        val barWidths = floatArrayOf(cardW * 0.34f, cardW * 0.24f)
        for (i in 0..1) {
            val cy = cardTop + rowH * i + rowH / 2f
            val iconSize = 18f
            ink.color = iconColors[i]
            canvas.drawRoundRect(padX + 14f, cy - iconSize / 2f, padX + 14f + iconSize, cy + iconSize / 2f, 5f, 5f, ink)
            ink.color = labelColor
            canvas.globalAlphaBar(padX + 46f, cy - 3.5f, barWidths[i], 7f, 0.78f)
            if (i == 0) {
                ink.color = green
                canvas.drawRoundRect(padX + cardW - 38f, cy - 8f, padX + cardW - 14f, cy + 8f, 8f, 8f, ink)
                ink.color = 0xFFFFFFFF.toInt()
                canvas.drawCircle(padX + cardW - 22f, cy, 6.2f, ink)
            } else {
                ink.color = detailColor
                canvas.globalAlphaBar(padX + cardW - 44f, cy - 3f, 24f, 6f, 0.55f)
            }
        }

        // Mini search pill preview below card
        val barTop = cardTop + cardH + 10f
        val barH = 26f
        val rBar = minOf(corner, cardW / 2f, barH / 2f)
        ink.color = cardColor
        canvas.drawRoundRect(padX, barTop, padX + cardW, barTop + barH, rBar, rBar, ink)
        stroke.color = sepColor
        canvas.drawRoundRect(padX + 0.5f, barTop + 0.5f, padX + cardW - 0.5f, barTop + barH - 0.5f, rBar, rBar, stroke)
        ink.color = detailColor
        ink.style = Paint.Style.STROKE
        ink.strokeWidth = 1.6f
        canvas.drawCircle(padX + 16f, barTop + barH / 2f - 1f, 4.2f, ink)
        canvas.drawLine(padX + 19f, barTop + barH / 2f + 2f, padX + 22f, barTop + barH / 2f + 5f, ink)
        ink.style = Paint.Style.FILL
        canvas.globalAlphaBar(padX + 30f, barTop + barH / 2f - 3f, cardW * 0.28f, 6f, 0.45f)
    }

    private fun Canvas.globalAlphaBar(x: Float, y: Float, w: Float, h: Float, factor: Float) {
        val old = ink.alpha
        ink.alpha = (old * factor).toInt().coerceIn(0, 255)
        drawRoundRect(x, y, x + w, y + h, h / 2f, h / 2f, ink)
        ink.alpha = old
    }
}
