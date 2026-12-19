/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.statusbar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StatusBarLayoutTest {
    @Test
    fun theHenshinLayout_isAsTheBarWas() {
        val layout = StatusBarLayout.of(StatusBarStyle.Henshin)
        assertEquals(ClockSide.Start, layout.clockSide)
        assertEquals(BatteryPlace.End, layout.batteryPlace)
    }

    @Test
    fun theIosLayout_hasTheTimeOnTheStartSide() {
        assertEquals(ClockSide.Start, StatusBarLayout.of(StatusBarStyle.Ios).clockSide)
    }

    @Test
    fun theOemLayout_hasTheTimeInTheMiddle() {
        assertEquals(ClockSide.Center, StatusBarLayout.of(StatusBarStyle.Oem).clockSide)
    }

    @Test
    fun onlyTheIosLayout_putsTheBatteryOutsideTheIcons() {
        assertTrue(StatusBarLayout.of(StatusBarStyle.Ios).batteryPlace == BatteryPlace.Outside)
        assertFalse(StatusBarLayout.of(StatusBarStyle.Henshin).batteryPlace == BatteryPlace.Outside)
        assertFalse(StatusBarLayout.of(StatusBarStyle.Oem).batteryPlace == BatteryPlace.Outside)
    }

    @Test
    fun theOemLayout_hasTheMostInset() {
        val oem = StatusBarLayout.of(StatusBarStyle.Oem).sideInsetDp
        assertTrue(oem > StatusBarLayout.of(StatusBarStyle.Henshin).sideInsetDp)
    }
}
