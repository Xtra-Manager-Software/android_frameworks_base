/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.statusbar

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import kotlin.math.roundToInt

abstract class TintDrawable(
    context: Context,
    intrinsicWidthDp: Float,
    intrinsicHeightDp: Float,
) : Drawable() {
    private val density = context.resources.displayMetrics.density
    private val intrinsicWidth =
        (intrinsicWidthDp * density).roundToInt().coerceAtLeast(1)
    private val intrinsicHeight =
        (intrinsicHeightDp * density).roundToInt().coerceAtLeast(1)

    private var tintList: ColorStateList? = null
    private var tintColor: Int = Color.BLACK
    private var alphaValue: Int = 255

    protected val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    protected val currentTintColor: Int
        get() = tintColor

    override fun getIntrinsicWidth(): Int = intrinsicWidth

    override fun getIntrinsicHeight(): Int = intrinsicHeight

    override fun setAlpha(alpha: Int) {
        if (alphaValue != alpha) {
            alphaValue = alpha
            invalidateSelf()
        }
    }

    override fun getAlpha(): Int = alphaValue

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
        invalidateSelf()
    }

    override fun getColorFilter(): ColorFilter? = paint.colorFilter

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    override fun isStateful(): Boolean = tintList?.isStateful == true

    override fun setTintList(tint: ColorStateList?) {
        tintList = tint
        updateTintColor(state)
        invalidateSelf()
    }

    override fun setTint(tintColor: Int) {
        setTintList(ColorStateList.valueOf(tintColor))
    }

    override fun onStateChange(state: IntArray): Boolean {
        val changed = updateTintColor(state)
        return changed || super.onStateChange(state)
    }

    private fun updateTintColor(state: IntArray): Boolean {
        val tint = tintList ?: return false
        val color = tint.getColorForState(state, tint.defaultColor)
        if (color == tintColor) return false
        tintColor = color
        return true
    }

    protected fun paintFor(alphaFraction: Float): Paint {
        paint.color = tintColor
        paint.alpha =
            (((Color.alpha(tintColor) * alphaValue) / 255f) * alphaFraction)
                .roundToInt()
                .coerceIn(0, 255)
        return paint
    }
}

/** Four rounded bars with dimmed empty slots, like the iOS cellular indicator. */
class IosCellularDrawable(context: Context) : TintDrawable(context, 17f, 12f) {
    private var spec = IosCellularSpec(filledBars = 0)
    private val rect = RectF()

    fun setPackedState(packedState: Int) {
        setSpec(IosCellularSpec.fromPackedState(packedState))
    }

    fun setSpec(newSpec: IosCellularSpec) {
        if (spec != newSpec) {
            spec = newSpec
            invalidateSelf()
        }
    }

    override fun draw(canvas: Canvas) {
        val bounds = bounds
        if (bounds.isEmpty) return

        canvas.save()
        canvas.translate(bounds.left.toFloat(), bounds.top.toFloat())
        canvas.scale(bounds.width() / 16f, bounds.height() / 12f)

        if (spec.carrierChange) {
            drawCarrierChange(canvas)
        } else {
            drawBars(canvas)
        }

        canvas.restore()
    }

    private fun drawBars(canvas: Canvas) {
        val widths = 2.55f
        val step = 4.45f
        val left = 0.15f
        val bottom = 11.9f
        val heights = floatArrayOf(4.8f, 7.1f, 9.4f, 11.7f)

        // iOS never replaces the fourth signal bar with an exclamation mark when data has no
        // quota/internet validation; always render all four rounded bars.
        for (index in 0 until 4) {
            val height = heights[index]
            val top = bottom - height
            drawBar(
                canvas,
                left + index * step,
                top,
                widths,
                height,
                if (index < spec.filledBars) 1f else 0.32f,
            )
        }
    }

    private fun drawBar(
        canvas: Canvas,
        x: Float,
        top: Float,
        width: Float,
        height: Float,
        alpha: Float,
    ) {
        val p = paintFor(alpha)
        p.style = Paint.Style.FILL
        rect.set(x, top, x + width, top + height)
        canvas.drawRoundRect(rect, width / 2f, width / 2f, p)
    }

    private fun drawCarrierChange(canvas: Canvas) {
        val dots = floatArrayOf(4f, 8f, 12f)
        val cy = 8f
        for ((index, x) in dots.withIndex()) {
            val p = paintFor(if (index == 0) 0.95f else 0.35f)
            p.style = Paint.Style.FILL
            canvas.drawCircle(x, cy, 1.4f, p)
        }
    }
}

/** The iOS Wi-Fi glyph: a dot and three round-capped arcs, with dimmed outer levels. */
class IosWifiDrawable(context: Context) : TintDrawable(context, 15.6f, 12f) {
    private var spec = IosWifiSpec(level = 0)
    private val arcRect = RectF()

    fun setSpec(newSpec: IosWifiSpec) {
        if (spec != newSpec) {
            spec = newSpec
            invalidateSelf()
        }
    }

    override fun draw(canvas: Canvas) {
        val bounds = bounds
        if (bounds.isEmpty) return

        canvas.save()
        canvas.translate(bounds.left.toFloat(), bounds.top.toFloat())
        canvas.scale(bounds.width() / 15.6f, bounds.height() / 12f)

        val compact = spec.noInternet
        val centerX = if (compact) 6.3f else 7.8f
        val centerY = 10.45f
        val radii =
            if (compact) {
                floatArrayOf(7f, 4.9f, 2.8f)
            } else {
                floatArrayOf(9f, 6.2f, 3.4f)
            }
        val arcStrokeWidth = if (compact) 1.85f else 2.1f
        val activeElements = spec.activeElements

        for (index in radii.indices) {
            val threshold = 4 - index
            val radius = radii[index]
            val alpha = if (activeElements >= threshold) 1f else 0.32f
            paintFor(alpha).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeWidth = arcStrokeWidth
            }
            arcRect.set(
                centerX - radius,
                centerY - radius,
                centerX + radius,
                centerY + radius,
            )
            canvas.drawArc(arcRect, 225f, 90f, false, paint)
        }

        paintFor(if (activeElements >= 1) 1f else 0.32f).apply {
            style = Paint.Style.FILL
        }
        canvas.drawCircle(centerX, centerY, 1.32f, paint)

        if (compact) {
            val exclamationX = 13.7f
            paintFor(1f).style = Paint.Style.FILL
            rectForExclamation(exclamationX)
            canvas.drawRoundRect(arcRect, 0.85f, 0.85f, paint)
            canvas.drawCircle(exclamationX, 9.25f, 0.98f, paint)
        }

        canvas.restore()
    }

    private fun rectForExclamation(x: Float) {
        arcRect.set(x - 0.85f, 1.8f, x + 0.85f, 7.1f)
    }
}

/**
 * The short iOS network type label ("4G", "4G+") used in place of the stock LTE glyph. Uses a
 * dynamic intrinsic width matching the label so there is no dead horizontal padding next to the
 * battery or signal bars.
 */
class IosNetworkTypeDrawable(context: Context) : TintDrawable(context, 15.5f, VIRTUAL_HEIGHT) {
    private val density = context.resources.displayMetrics.density
    private var label = ""
    private var virtualWidth = DEFAULT_VIRTUAL_WIDTH
    private val typeface = Typeface.create(Typeface.DEFAULT, 700, false)
    private val textBounds = Rect()
    private val measurePaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            typeface = this@IosNetworkTypeDrawable.typeface
            textSize = BASE_TEXT_SIZE
            letterSpacing = -0.02f
        }

    override fun getIntrinsicWidth(): Int =
        (virtualWidth * density).roundToInt().coerceAtLeast(1)

    override fun getIntrinsicHeight(): Int =
        (VIRTUAL_HEIGHT * density).roundToInt().coerceAtLeast(1)

    /** Updates the displayed label; returns true if the drawable width changed and needs layout. */
    fun setLabel(newLabel: String): Boolean {
        if (label == newLabel) return false
        label = newLabel
        val prevWidth = virtualWidth
        virtualWidth =
            if (newLabel.isEmpty()) {
                DEFAULT_VIRTUAL_WIDTH
            } else {
                (measurePaint.measureText(newLabel) + HORIZONTAL_PADDING * 2f)
                    .coerceAtLeast(MIN_VIRTUAL_WIDTH)
            }
        invalidateSelf()
        return kotlin.math.abs(prevWidth - virtualWidth) > 0.05f
    }

    override fun draw(canvas: Canvas) {
        val bounds = bounds
        if (bounds.isEmpty || label.isEmpty()) return

        canvas.save()
        canvas.translate(bounds.left.toFloat(), bounds.top.toFloat())
        canvas.scale(bounds.width() / virtualWidth, bounds.height() / VIRTUAL_HEIGHT)

        val p = paintFor(1f)
        p.typeface = typeface
        p.textAlign = Paint.Align.CENTER
        p.textSize = BASE_TEXT_SIZE
        p.letterSpacing = -0.02f
        p.getTextBounds(label, 0, label.length, textBounds)
        val baseline = VIRTUAL_HEIGHT / 2f - textBounds.exactCenterY()
        canvas.drawText(label, virtualWidth / 2f, baseline, p)

        canvas.restore()
    }

    private companion object {
        private const val VIRTUAL_HEIGHT = 12f
        private const val BASE_TEXT_SIZE = 12.6f
        private const val HORIZONTAL_PADDING = 0.45f
        private const val DEFAULT_VIRTUAL_WIDTH = 15.5f
        private const val MIN_VIRTUAL_WIDTH = 10f
    }
}
