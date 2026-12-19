/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.volume

import com.android.systemui.henshin.controls.GlassStyle
import kotlin.math.pow
import kotlin.math.roundToInt

internal data class HenshinVolumeShadow(
    val radius: Float,
    val offset: Float,
    val color: Int,
)

internal data class HenshinVolumeBorder(val top: Int, val bottom: Int)

/** The shadow's dimensions in dp and its ARGB color, or null when it is disabled. */
internal fun GlassStyle.volumeShadow(isNight: Boolean): HenshinVolumeShadow? {
    if (!shadow) return null
    val alpha = shadowAlpha * if (isNight) NIGHT_SHADOW else 1f
    return HenshinVolumeShadow(
        shadowRadius,
        shadowOffset,
        (shadowColor ?: DEFAULT_SHADOW).withAlpha(alpha),
    )
}

/** The vertical edge gradient, or null when the edge is disabled. */
internal fun GlassStyle.volumeBorder(themeTop: Int, themeBottom: Int): HenshinVolumeBorder? {
    if (!border) return null
    borderColor?.let {
        val chosen = it.withAlpha(borderAlpha)
        return HenshinVolumeBorder(chosen, chosen)
    }
    return HenshinVolumeBorder(
        themeTop.withScaledAlpha(borderAlpha),
        themeBottom.withScaledAlpha(borderAlpha),
    )
}

/** The user's ground, or the tint ground when none was chosen. */
internal fun GlassStyle.volumeSurface(tint: Int, isNight: Boolean): Int =
    (surfaceColor ?: tint).readableGround(isNight)

/** Keeps the theme's ink readable on a chosen ground without losing its hue. */
internal fun Int.readableGround(isNight: Boolean): Int {
    val luminance = relativeLuminance(this)
    val target = if (isNight) NIGHT_GROUND_MAX else DAY_GROUND_MIN
    if (if (isNight) luminance <= target else luminance >= target) return this
    val alpha = this and 0xFF000000.toInt()
    fun blend(amount: Float): Int {
        fun channel(shift: Int): Int {
            val from = (this shr shift) and 0xFF
            val to = if (isNight) 0 else 255
            return (from + (to - from) * amount).roundToInt().coerceIn(0, 255)
        }
        return alpha or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }
    var low = 0f
    var high = 1f
    repeat(10) {
        val middle = (low + high) / 2
        val result = relativeLuminance(blend(middle))
        if (if (isNight) result > target else result < target) low = middle else high = middle
    }
    return blend(high)
}

internal fun relativeLuminance(color: Int): Float {
    fun linear(channel: Int): Float {
        val s = channel / 255f
        return if (s <= .04045f) s / 12.92f else ((s + .055f) / 1.055f).pow(2.4f)
    }
    return .2126f * linear(color shr 16 and 0xFF) +
        .7152f * linear(color shr 8 and 0xFF) +
        .0722f * linear(color and 0xFF)
}

private fun Int.withAlpha(alpha: Float): Int =
    (this and 0x00FFFFFF) or ((alpha * 255).roundToInt().coerceIn(0, 255) shl 24)

private fun Int.withScaledAlpha(scale: Float): Int =
    withAlpha((this ushr 24) * scale / 255f)

private const val NIGHT_SHADOW = .6f
private const val DEFAULT_SHADOW = 0xFF0B1220.toInt()
private const val NIGHT_GROUND_MAX = .16f
private const val DAY_GROUND_MIN = .55f
