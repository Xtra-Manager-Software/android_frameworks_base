/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.volume

import com.android.systemui.henshin.controls.GlassStyle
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
internal fun GlassStyle.volumeSurface(tint: Int): Int = surfaceColor ?: tint

private fun Int.withAlpha(alpha: Float): Int =
    (this and 0x00FFFFFF) or ((alpha * 255).roundToInt().coerceIn(0, 255) shl 24)

private fun Int.withScaledAlpha(scale: Float): Int =
    withAlpha((this ushr 24) * scale / 255f)

private const val NIGHT_SHADOW = .6f
private const val DEFAULT_SHADOW = 0xFF0B1220.toInt()
