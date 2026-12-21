/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.statusbar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StatusBarLookTest {
    @Test
    fun theHenshinStyle_usesSignatureFluidLook() {
        val henshin = StatusBarLook.of(StatusBarStyle.Henshin)
        assertEquals(StatusBarLook.Henshin, henshin)
        assertTrue(henshin.henshinSignature)
        assertFalse(henshin.batteryPercentInside)
        assertFalse(henshin.batteryPill)
        assertFalse(henshin.useSystemClockDefaults)
    }

    @Test
    fun theIosStyle_drawsTheBatteryWithoutAnOuterPill() {
        val ios = StatusBarLook.of(StatusBarStyle.Ios)
        assertFalse(ios.batteryPill)
        assertFalse(ios.henshinSignature)
        assertFalse(ios.useSystemClockDefaults)
    }

    @Test
    fun theOemStyle_usesStockAndroidDefaults() {
        val oem = StatusBarLook.of(StatusBarStyle.Oem)
        assertFalse(oem.batteryPill)
        assertFalse(oem.henshinSignature)
        assertFalse(oem.batteryPercentInside)
        assertTrue(oem.useSystemClockDefaults)
    }

    @Test
    fun theIosIcons_areTighterThanHenshinAndAndroid() {
        assertTrue(
            StatusBarLook.of(StatusBarStyle.Ios).iconSpacingDp <
                StatusBarLook.of(StatusBarStyle.Henshin).iconSpacingDp
        )
        assertTrue(
            StatusBarLook.of(StatusBarStyle.Henshin).iconSpacingDp <
                StatusBarLook.of(StatusBarStyle.Oem).iconSpacingDp
        )
    }

    @Test
    fun onlyTheIosStyle_locksPercentInsideTheBattery() {
        assertTrue(StatusBarLook.of(StatusBarStyle.Ios).batteryPercentInside)
        assertFalse(StatusBarLook.of(StatusBarStyle.Henshin).batteryPercentInside)
        assertFalse(StatusBarLook.of(StatusBarStyle.Oem).batteryPercentInside)
    }

    @Test
    fun everyStyle_hasItsLook() {
        assertEquals(StatusBarLook.Ios, StatusBarLook.of(StatusBarStyle.Ios))
        assertEquals(StatusBarLook.Oem, StatusBarLook.of(StatusBarStyle.Oem))
    }
}
