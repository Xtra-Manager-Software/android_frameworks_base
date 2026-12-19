/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.glass

import com.android.systemui.henshin.controls.GlassStyle
import com.android.systemui.henshin.volume.relativeLuminance
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

    @Test
    fun unchangedStyle_solidChangeRequestsAnotherDraw() {
        val style = GlassStyle.Liquid.copy(corner = 60)
        val glass = HenshinCardAppearance().update(true, style, isSolid = false)
        val solid = glass.update(true, style, isSolid = true)

        assertTrue(solid.isSolid)
        assertEquals(glass, solid.update(true, style, isSolid = false))
    }

    @Test
    fun refraction_usesStyleAndDensity() {
        val style = GlassStyle.Liquid.copy(refractionHeight = 10f, refractionAmount = 20f)

        assertArrayEquals(floatArrayOf(25f, 50f), style.cardRefraction(density = 2.5f), 0f)
    }

    @Test
    fun chosenSurface_replacesTheThemeSurface() {
        val style = GlassStyle.Liquid.copy(surfaceColor = 0xFF102030.toInt())

        assertEquals(0xFF102030.toInt(), style.cardSurface(0xFF405060.toInt(), isNight = true))
        assertEquals(
            0xFF405060.toInt(),
            GlassStyle.Liquid.cardSurface(0xFF405060.toInt(), isNight = true),
        )
    }

    @Test
    fun chosenLightSurface_isDarkenedForNightCardInk() {
        val style = GlassStyle.Liquid.copy(surfaceColor = 0xFFFFFFFF.toInt())

        val ground = style.cardSurface(0, isNight = true)

        assertEquals(0xFF, ground ushr 24)
        assertTrue(relativeLuminance(ground) <= .16f)
    }

    @Test
    fun disabledBorder_hasNoEdgeColors() {
        val style = GlassStyle.Liquid.copy(border = false)

        assertNull(style.cardEdgeColors(isNight = true, isSolid = false))
    }

    @Test
    fun chosenBorder_usesItsColorAndTheStyleAlpha() {
        val style =
            GlassStyle.Liquid.copy(borderColor = 0x40112233, borderAlpha = .5f)

        assertArrayEquals(
            intArrayOf(0x80112233.toInt(), 0x80112233.toInt(), 0x80112233.toInt()),
            style.cardEdgeColors(isNight = true, isSolid = false),
        )
    }

    @Test
    fun themeBorder_scalesEachGradientAlpha() {
        val style = GlassStyle.Liquid.copy(borderAlpha = .5f)

        assertArrayEquals(
            intArrayOf(0x2EFFFFFF, 0x0AFFFFFF, 0x1CFFFFFF),
            style.cardEdgeColors(isNight = true, isSolid = false),
        )
        assertArrayEquals(
            intArrayOf(0x1FFFFFFF, 0x0AFFFFFF, 0x14FFFFFF),
            GlassStyle.Liquid.cardEdgeColors(isNight = true, isSolid = true),
        )
    }
}
