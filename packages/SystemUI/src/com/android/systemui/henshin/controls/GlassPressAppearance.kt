/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.controls

internal data class GlassPressAppearance(
    val scale: Float,
    val depth: Float,
    val highlight: Boolean,
)

/** The immediate targets of a press; Compose animates between these values. */
internal fun GlassStyle.pressAppearance(isPressed: Boolean): GlassPressAppearance =
    if (isPressed) GlassPressAppearance(pressScale, pressDepth, touchHighlight)
    else GlassPressAppearance(scale = 1f, depth = 0f, highlight = false)
