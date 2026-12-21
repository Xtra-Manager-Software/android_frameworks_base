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
    fun theHenshinStyle_isThePlainLook() {
        assertEquals(StatusBarLook.Henshin, StatusBarLook.of(StatusBarStyle.Henshin))
    }

    @Test
    fun theIosStyle_drawsTheBatteryWithoutAnOuterPill() {
        assertFalse(StatusBarLook.of(StatusBarStyle.Ios).batteryPill)
    }

    @Test
    fun theOemStyle_hasNoPill() {
        assertFalse(StatusBarLook.of(StatusBarStyle.Oem).batteryPill)
    }

    @Test
    fun theOemClock_isBolderAndLargerThanTheHenshinOne() {
        val oem = StatusBarLook.of(StatusBarStyle.Oem)
        assertTrue(oem.clockWeight > StatusBarLook.Henshin.clockWeight)
        assertTrue(oem.clockSizeSp > StatusBarLook.Henshin.clockSizeSp)
    }

    @Test
    fun theIosIcons_areTighterThanTheOemOnes() {
        assertTrue(
            StatusBarLook.of(StatusBarStyle.Ios).iconSpacingDp <
                StatusBarLook.of(StatusBarStyle.Oem).iconSpacingDp
        )
    }

    @Test
    fun onlyTheIosStyle_putsThePercentInsideTheBattery() {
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
