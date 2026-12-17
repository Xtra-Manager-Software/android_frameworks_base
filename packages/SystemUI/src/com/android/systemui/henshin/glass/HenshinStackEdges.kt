/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.glass

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.view.View
import kotlin.math.roundToInt

/**
 * The lower edges of the cards which lie behind the first one of a closed stack. Nothing of them is
 * drawn behind a card in front of them, as that can be seen through.
 */
class HenshinStackEdges(context: Context) : View(context) {
    private val density = context.resources.displayMetrics.density
    private val edge = edge(context)
    private val inset = (INSET * density).roundToInt()

    /** From the top of this to the bottom of the first card. More than the largest corner. */
    val reach = (REACH * density).roundToInt()

    private val cards = List(MAX) { HenshinCard(this) }
    private val bounds = Rect()
    private val radii = FloatArray(8)
    private val path = Path()
    private val plain = Paint(Paint.ANTI_ALIAS_FLAG)

    /** How many cards are seen behind the first one. */
    var count = 0
        set(value) {
            if (field == value) return
            field = value.coerceAtMost(MAX)
            invalidate()
        }

    /** The color of the cards while the panel has no glass. */
    var color = Color.TRANSPARENT
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) =
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), reach + MAX * edge)

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        cards.forEach { it.attach() }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        cards.forEach { it.detach() }
    }

    /** The edges do not lie on each other, so that they can fade without a layer. */
    override fun hasOverlappingRendering() = false

    override fun onDraw(canvas: Canvas) {
        radii.fill(HenshinCards.radius(context, 0f))
        for (index in count downTo 1) {
            canvas.save()
            canvas.clipRect(0, 0, width, height)
            setCard(index - 1)
            canvas.clipOutPath(path)
            setCard(index)
            if (!cards[index - 1].draw(canvas, bounds, radii, Color.TRANSPARENT)) {
                plain.color = color
                canvas.drawPath(path, plain)
            }
            canvas.restore()
        }
    }

    /** Sets [bounds] and [path] to the card which is so many cards behind the first one. */
    private fun setCard(index: Int) {
        bounds.set(inset * index, -reach, width - inset * index, reach + edge * index)
        path.rewind()
        path.addRoundRect(
            bounds.left.toFloat(),
            bounds.top.toFloat(),
            bounds.right.toFloat(),
            bounds.bottom.toFloat(),
            radii,
            Path.Direction.CW,
        )
    }

    companion object {
        private const val MAX = 2
        private const val REACH = 48
        private const val INSET = 14

        /** How much of a card is seen below the one in front of it, in pixels. */
        @JvmStatic
        fun edge(context: Context): Int =
            (8 * context.resources.displayMetrics.density).roundToInt()
    }
}
