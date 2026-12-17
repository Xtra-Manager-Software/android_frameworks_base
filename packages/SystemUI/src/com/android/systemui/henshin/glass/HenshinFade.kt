/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.glass

import android.content.Context
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader

/**
 * Lets the notifications fade at the ends of the list, where they would be cut off. There is no
 * shelf with their icons in a panel of HenshinOS.
 */
class HenshinFade(context: Context) {
    private val length = 36 * context.resources.displayMetrics.density
    private val place = Matrix()
    private val shader =
        LinearGradient(0f, 0f, 0f, length, 0xFF000000.toInt(), 0, Shader.TileMode.CLAMP)
    private val paint =
        Paint().apply {
            blendMode = BlendMode.DST_OUT
            shader = this@HenshinFade.shader
        }
    private var top = 0f
    private var bottom = 0f
    private var above = 0f
    private var below = 0f

    /**
     * Starts to draw the list between [top] and [bottom], with so many pixels of it [above] and
     * [below] that. Returns what [end] needs, or -1 if nothing fades.
     */
    fun begin(canvas: Canvas, top: Float, bottom: Float, above: Int, below: Int): Int {
        if (HenshinCards.glass == null || bottom - top < 2 * length) return -1
        if (above <= 0 && below <= 0) return -1
        this.top = top
        this.bottom = bottom
        this.above = (above / length).coerceIn(0f, 1f)
        this.below = (below / length).coerceIn(0f, 1f)
        return canvas.saveLayer(0f, top, canvas.width.toFloat(), bottom, null)
    }

    fun end(canvas: Canvas, layer: Int) {
        if (layer < 0) return
        val width = canvas.width.toFloat()
        if (above > 0) {
            place.setTranslate(0f, top)
            shader.setLocalMatrix(place)
            paint.alpha = (above * 255).toInt()
            canvas.drawRect(0f, top, width, top + length, paint)
        }
        if (below > 0) {
            place.setScale(1f, -1f)
            place.postTranslate(0f, bottom)
            shader.setLocalMatrix(place)
            paint.alpha = (below * 255).toInt()
            canvas.drawRect(0f, bottom - length, width, bottom, paint)
        }
        canvas.restoreToCount(layer)
    }
}
