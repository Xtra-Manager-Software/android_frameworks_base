/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.volume

import com.android.systemui.henshin.controls.GlassStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HenshinVolumeAppearanceTest {
    @Test
    fun disabledShadow_isNotDrawn() {
        assertNull(GlassStyle.Liquid.copy(shadow = false).volumeShadow(isNight = false))
    }

    @Test
    fun chosenShadow_usesItsDimensionsColorAndAlpha() {
        val style =
            GlassStyle.Liquid.copy(
                shadowRadius = 20f,
                shadowOffset = -4f,
                shadowColor = 0xAA112233.toInt(),
                shadowAlpha = .25f,
            )

        assertEquals(
            HenshinVolumeShadow(20f, -4f, 0x40112233),
            style.volumeShadow(isNight = false),
        )
    }

    @Test
    fun nightShadow_isDamped() {
        val style =
            GlassStyle.Liquid.copy(shadowColor = 0xFF112233.toInt(), shadowAlpha = .5f)

        assertEquals(0x4D112233, style.volumeShadow(isNight = true)?.color)
    }

    @Test
    fun disabledBorder_isNotDrawn() {
        assertNull(
            GlassStyle.Liquid.copy(border = false)
                .volumeBorder(themeTop = 0x80FFFFFF.toInt(), themeBottom = 0x20112233)
        )
    }

    @Test
    fun chosenBorder_usesItsColorAndTheStyleAlpha() {
        val style = GlassStyle.Liquid.copy(borderColor = 0x40112233, borderAlpha = .5f)

        assertEquals(
            HenshinVolumeBorder(0x80112233.toInt(), 0x80112233.toInt()),
            style.volumeBorder(themeTop = 0x80FFFFFF.toInt(), themeBottom = 0x20112233),
        )
    }

    @Test
    fun themeBorder_scalesBothGradientStops() {
        val style = GlassStyle.Liquid.copy(borderAlpha = .5f)

        assertEquals(
            HenshinVolumeBorder(0x40FFFFFF, 0x10112233),
            style.volumeBorder(themeTop = 0x80FFFFFF.toInt(), themeBottom = 0x20112233),
        )
    }

    @Test
    fun chosenSurface_replacesTheTintGround() {
        val style = GlassStyle.Liquid.copy(surfaceColor = 0xFF102030.toInt())

        assertEquals(
            0xFF102030.toInt(),
            style.volumeSurface(0xFF405060.toInt(), isNight = true),
        )
        assertEquals(
            0xFF405060.toInt(),
            GlassStyle.Liquid.volumeSurface(0xFF405060.toInt(), isNight = true),
        )
    }

    @Test
    fun chosenLightSurface_isDarkenedForNightInk() {
        val style = GlassStyle.Liquid.copy(surfaceColor = 0x80FFFFFF.toInt())

        val ground = style.volumeSurface(0, isNight = true)

        assertEquals(0x80, ground ushr 24)
        assertTrue(relativeLuminance(ground) <= .16f)
    }

    @Test
    fun chosenDarkSurface_isLightenedForDayInk() {
        val style = GlassStyle.Liquid.copy(surfaceColor = 0xFF000000.toInt())

        val ground = style.volumeSurface(0, isNight = false)

        assertEquals(0xFF, ground ushr 24)
        assertTrue(relativeLuminance(ground) >= .55f)
    }
}
