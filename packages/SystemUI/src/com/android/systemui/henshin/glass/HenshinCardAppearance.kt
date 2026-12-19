/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.glass

import com.android.systemui.henshin.controls.GlassStyle
import com.android.systemui.henshin.volume.readableGround
import kotlin.math.roundToInt

/** The style inputs which can make a notification card draw differently. */
internal data class HenshinCardAppearance(
    val isOn: Boolean = false,
    val style: GlassStyle = GlassStyle.Liquid,
    val isSolid: Boolean = false,
) {
    /** Returns this instance when a settings emission would not change any card. */
    fun update(isOn: Boolean, style: GlassStyle, isSolid: Boolean): HenshinCardAppearance {
        val solid = isOn && isSolid
        if (this.isOn == isOn && this.style == style && this.isSolid == solid) return this
        return copy(isOn = isOn, style = style, isSolid = solid)
    }
}

/** The height and amount of the lens, in the pixels of the card's window. */
internal fun GlassStyle.cardRefraction(density: Float): FloatArray =
    floatArrayOf(refractionHeight * density, refractionAmount * density)

/** The user's ground, adjusted for the theme's ink, or the theme ground when none was chosen. */
internal fun GlassStyle.cardSurface(fallback: Int, isNight: Boolean): Int =
    (surfaceColor ?: fallback).readableGround(isNight)

/** The three stops of the card's edge gradient, or null when the edge is disabled. */
internal fun GlassStyle.cardEdgeColors(isNight: Boolean, isSolid: Boolean): IntArray? {
    if (!border) return null
    borderColor?.let {
        val chosen = it.withAlpha(borderAlpha)
        return intArrayOf(chosen, chosen, chosen)
    }
    val themed =
        when {
            isSolid && isNight -> NIGHT_SOLID_EDGE
            isSolid -> DAY_SOLID_EDGE
            isNight -> NIGHT_EDGE
            else -> DAY_EDGE
        }
    return IntArray(themed.size) { at -> themed[at].withScaledAlpha(borderAlpha) }
}

private fun Int.withAlpha(alpha: Float): Int =
    (this and 0x00FFFFFF) or ((alpha * 255).roundToInt().coerceIn(0, 255) shl 24)

private fun Int.withScaledAlpha(scale: Float): Int =
    withAlpha((this ushr 24) * scale / 255f)

private val NIGHT_EDGE = intArrayOf(0x5CFFFFFF, 0x14FFFFFF, 0x38FFFFFF)
private val DAY_EDGE = intArrayOf(0xE6FFFFFF.toInt(), 0x4DFFFFFF, 0xB3FFFFFF.toInt())
private val NIGHT_SOLID_EDGE = intArrayOf(0x1FFFFFFF, 0x0AFFFFFF, 0x14FFFFFF)
private val DAY_SOLID_EDGE = intArrayOf(0x0F0B1220, 0x0A0B1220, 0x140B1220)
