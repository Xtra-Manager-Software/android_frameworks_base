/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.glass

import com.android.systemui.henshin.controls.GlassStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class HenshinCardsTest {
    @Test
    fun styleUpdate_keepsEveryDrawingInput() {
        val style =
            GlassStyle.Liquid.copy(corner = 60, refractionHeight = 10f, refractionAmount = 20f)

        val updated = HenshinCardAppearance().update(true, style, isSolid = false)

        assertTrue(updated.isOn)
        assertFalse(updated.isSolid)
        assertEquals(style, updated.style)
    }

    @Test
    fun styleUpdate_onlySolidWhenCardsAreOn() {
        val updated =
            HenshinCardAppearance().update(false, GlassStyle.Liquid.copy(corner = 80), true)

        assertFalse(updated.isOn)
        assertFalse(updated.isSolid)
        assertEquals(80, updated.style.corner)
    }

    @Test
    fun unchangedStyle_doesNotRequestAnotherDraw() {
        val style = GlassStyle.Liquid.copy(corner = 60)
        val updated = HenshinCardAppearance().update(true, style, isSolid = true)

        assertSame(updated, updated.update(true, style, isSolid = true))
    }
}
