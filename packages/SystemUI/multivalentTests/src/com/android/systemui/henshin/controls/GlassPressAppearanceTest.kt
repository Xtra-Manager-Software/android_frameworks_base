/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.controls

import org.junit.Assert.assertEquals
import org.junit.Test

class GlassPressAppearanceTest {
    @Test
    fun released_hasNoPressEffect() {
        val style = GlassStyle.Liquid.copy(pressScale = .85f, pressDepth = 6f)

        assertEquals(
            GlassPressAppearance(scale = 1f, depth = 0f, highlight = false),
            style.pressAppearance(isPressed = false),
        )
    }

    @Test
    fun pressed_usesTheStyleTransformAndHighlight() {
        val style = GlassStyle.Liquid.copy(pressScale = .85f, pressDepth = 6f)

        assertEquals(
            GlassPressAppearance(scale = .85f, depth = 6f, highlight = true),
            style.pressAppearance(isPressed = true),
        )
    }

    @Test
    fun disabledTouchHighlight_doesNotDisableTheTransform() {
        val style =
            GlassStyle.Liquid.copy(
                pressScale = 1.1f,
                pressDepth = 3f,
                touchHighlight = false,
            )

        assertEquals(
            GlassPressAppearance(scale = 1.1f, depth = 3f, highlight = false),
            style.pressAppearance(isPressed = true),
        )
    }
}
