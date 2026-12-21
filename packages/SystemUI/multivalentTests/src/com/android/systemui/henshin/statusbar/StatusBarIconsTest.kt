/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.statusbar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StatusBarIconsTest {
    @Test
    fun fourBarCellular_levelsFillFourBars() {
        assertEquals(0, IosCellularSpec.fromPackedState(packed(0, 4)).filledBars)
        assertEquals(1, IosCellularSpec.fromPackedState(packed(1, 4)).filledBars)
        assertEquals(2, IosCellularSpec.fromPackedState(packed(2, 4)).filledBars)
        assertEquals(3, IosCellularSpec.fromPackedState(packed(3, 4)).filledBars)
        assertEquals(4, IosCellularSpec.fromPackedState(packed(4, 4)).filledBars)
    }

    @Test
    fun fiveLevelCellular_spreadsOverFourBars() {
        assertEquals(0, IosCellularSpec.fromPackedState(packed(0, 5)).filledBars)
        assertEquals(1, IosCellularSpec.fromPackedState(packed(1, 5)).filledBars)
        assertEquals(2, IosCellularSpec.fromPackedState(packed(2, 5)).filledBars)
        assertEquals(3, IosCellularSpec.fromPackedState(packed(3, 5)).filledBars)
        assertEquals(4, IosCellularSpec.fromPackedState(packed(4, 5)).filledBars)
        assertEquals(4, IosCellularSpec.fromPackedState(packed(5, 5)).filledBars)
    }

    @Test
    fun outOfRangeLevels_areClampedToFourBars() {
        assertEquals(4, IosCellularSpec.fromPackedState(packed(9, 4)).filledBars)
        assertEquals(0, IosCellularSpec.fromPackedState(packed(-2, 4)).filledBars)
    }

    @Test
    fun aCarrierChange_showsNoFilledBars() {
        val state = packed(4, 4) or (3 shl 16)

        val spec = IosCellularSpec.fromPackedState(state)

        assertEquals(0, spec.filledBars)
        assertTrue(spec.carrierChange)
    }

    @Test
    fun wifiFullIcon_keepsItsLevelFromTheIconTable() {
        val icons = IosWifiIcons(
            fullIcons = intArrayOf(10, 11, 12, 12, 13),
            noInternetIcons = intArrayOf(20, 21, 22, 22, 23),
        )

        assertEquals(IosWifiSpec(level = 0, noInternet = false), icons.specFor(10))
        assertEquals(IosWifiSpec(level = 1, noInternet = false), icons.specFor(11))
        assertEquals(IosWifiSpec(level = 2, noInternet = false), icons.specFor(12))
        assertEquals(IosWifiSpec(level = 4, noInternet = false), icons.specFor(13))
    }

    @Test
    fun wifiErrorIcon_isMarkedAsHavingNoInternet() {
        val icons = IosWifiIcons(
            fullIcons = intArrayOf(10, 11, 12, 12, 13),
            noInternetIcons = intArrayOf(20, 21, 22, 22, 23),
        )

        val spec = icons.specFor(23)

        assertEquals(IosWifiSpec(level = 4, noInternet = true), spec)
        assertTrue(spec!!.noInternet)
    }

    @Test
    fun anUnknownWifiIcon_isLeftToTheStockIcon() {
        val icons = IosWifiIcons(
            fullIcons = intArrayOf(10, 11, 12, 12, 13),
            noInternetIcons = intArrayOf(20, 21, 22, 22, 23),
        )

        assertNull(icons.specFor(99))
    }

    @Test
    fun wifiActiveElements_followTheLevelClampedToFour() {
        assertEquals(0, IosWifiSpec(level = 0).activeElements)
        assertEquals(2, IosWifiSpec(level = 2).activeElements)
        assertEquals(4, IosWifiSpec(level = 4).activeElements)
        assertEquals(4, IosWifiSpec(level = 9).activeElements)
        assertEquals(0, IosWifiSpec(level = -1).activeElements)
    }

    @Test
    fun iosBatteryGlyphs_fitInsideTheBatteryBody() {
        val heightLimited = iosBatteryGlyphScale(glyphHeight = 9.01f, totalWidth = 6.31f)
        val widthLimited =
            iosBatteryGlyphScale(
                glyphHeight = 9.01f,
                totalWidth = 26.26f,
                maxWidth = iosBatteryBodyWidth(true) - IOS_BATTERY_HORIZONTAL_MARGIN * 2f,
            )
        val small = iosBatteryGlyphScale(glyphHeight = 4f, totalWidth = 6f)

        assertTrue(heightLimited * 9.01f <= IOS_BATTERY_MAX_GLYPH_HEIGHT + 0.01f)
        assertTrue(
            widthLimited * 26.26f <=
                iosBatteryBodyWidth(true) - IOS_BATTERY_HORIZONTAL_MARGIN * 2f + 0.01f
        )
        assertTrue(widthLimited < heightLimited)
        assertEquals(1f, small, 0.0001f)
    }

    @Test
    fun iosBatteryBody_widensOnlyForThreeDigitsWithAttribution() {
        assertTrue(iosBatteryBodyWidth(true) > iosBatteryBodyWidth(false))
        assertTrue(iosBatteryTotalWidth(true) > iosBatteryTotalWidth(false))
    }

    @Test
    fun iosMovesMobileTypeMargin_toTheLeftOfTheLabel() {
        assertEquals(12 to 0, mobileTypeMarginsForStyle(0, 16, 12, StatusBarStyle.Ios))
        assertEquals(0 to 16, mobileTypeMarginsForStyle(0, 16, 12, StatusBarStyle.Henshin))
        assertEquals(0 to 16, mobileTypeMarginsForStyle(0, 16, 12, StatusBarStyle.Oem))
    }

    @Test
    fun allNetworkTypes_mapToExpectedIosLabels() {
        val labels =
            IosNetworkTypeLabels(
                twoGIcons = intArrayOf(10, 11),
                threeGIcons = intArrayOf(20, 21),
                lteIcons = intArrayOf(100, 101),
                ltePlusIcons = intArrayOf(102),
                fiveGIcons = intArrayOf(200),
                fiveGPlusIcons = intArrayOf(201),
            )

        assertEquals("2G", labels.labelFor(10))
        assertEquals("2G", labels.labelFor(11))
        assertEquals("3G", labels.labelFor(20))
        assertEquals("3G", labels.labelFor(21))
        assertEquals("4G", labels.labelFor(100))
        assertEquals("4G", labels.labelFor(101))
        assertEquals("4G+", labels.labelFor(102))
        assertEquals("5G", labels.labelFor(200))
        assertEquals("5G+", labels.labelFor(201))
        assertNull(labels.labelFor(999))
    }

    @Test
    fun iosShowsSos_onlyWhenNoBarsAndExclamationWithoutDataOrCarrierChange() {
        val noService = IosCellularSpec(filledBars = 0, showExclamationMark = true)
        val noQuotaWithBars = IosCellularSpec(filledBars = 3, showExclamationMark = true)
        val carrierChange = IosCellularSpec(filledBars = 0, carrierChange = true)
        val zeroBarsInService = IosCellularSpec(filledBars = 0, showExclamationMark = false)

        assertTrue(iosShouldShowSosForSignal(noService, hasNetworkType = false))
        assertFalse(iosShouldShowSosForSignal(noService, hasNetworkType = true))
        assertFalse(iosShouldShowSosForSignal(noQuotaWithBars, hasNetworkType = false))
        assertFalse(iosShouldShowSosForSignal(carrierChange, hasNetworkType = false))
        assertFalse(iosShouldShowSosForSignal(zeroBarsInService, hasNetworkType = false))
    }

    @Test
    fun noSimState_startsFalseAndFollowsUpdates() {
        try {
            HenshinNoSimState.update(false)
            assertFalse(HenshinNoSimState.showSos.value)
            HenshinNoSimState.update(true)
            assertTrue(HenshinNoSimState.showSos.value)
        } finally {
            HenshinNoSimState.update(false)
        }
    }

    @Test
    fun iosMovesTheNetworkType_toTheRightOfTheSignalBars() {
        val original = listOf("inout", "networkType", "roamingSpace", "signal", "roaming")

        assertEquals(
            listOf("inout", "roamingSpace", "signal", "networkType", "roaming"),
            mobileGroupOrderForStyle(original, "networkType", "signal", StatusBarStyle.Ios),
        )
    }

    @Test
    fun henshinAndOem_keepTheStockNetworkTypeOrder() {
        val original = listOf("inout", "networkType", "roamingSpace", "signal", "roaming")

        assertEquals(
            original,
            mobileGroupOrderForStyle(original, "networkType", "signal", StatusBarStyle.Henshin),
        )
        assertEquals(
            original,
            mobileGroupOrderForStyle(original, "networkType", "signal", StatusBarStyle.Oem),
        )
    }

    @Test
    fun iosOrdering_isUnchangedWhenTheSignalOrNetworkTypeIsMissing() {
        val withoutNetworkType = listOf("inout", "signal", "roaming")
        val withoutSignal = listOf("inout", "networkType", "roaming")

        assertEquals(
            withoutNetworkType,
            mobileGroupOrderForStyle(
                withoutNetworkType,
                "networkType",
                "signal",
                StatusBarStyle.Ios,
            ),
        )
        assertEquals(
            withoutSignal,
            mobileGroupOrderForStyle(withoutSignal, "networkType", "signal", StatusBarStyle.Ios),
        )
    }

    @Test
    fun theStatusBarStyle_startsAtHenshinAndFollowsUpdates() {
        try {
            HenshinStatusBarStyle.update(StatusBarStyle.Henshin)
            assertEquals(StatusBarStyle.Henshin, HenshinStatusBarStyle.style.value)

            HenshinStatusBarStyle.update(StatusBarStyle.Ios)
            assertEquals(StatusBarStyle.Ios, HenshinStatusBarStyle.style.value)

            HenshinStatusBarStyle.update(StatusBarStyle.Oem)
            assertEquals(StatusBarStyle.Oem, HenshinStatusBarStyle.style.value)

            assertFalse(HenshinStatusBarStyle.style.value == StatusBarStyle.Henshin)
        } finally {
            HenshinStatusBarStyle.update(StatusBarStyle.Henshin)
        }
    }

    @Test
    fun henshinBatteryWidth_expandsOnlyForInsidePercentAndThreeDigitsWithAttr() {
        assertEquals(22.5f, henshinBatteryWidth(showInside = false, hasThreeDigitsAndAttr = false), 0.001f)
        assertEquals(22.5f, henshinBatteryWidth(showInside = false, hasThreeDigitsAndAttr = true), 0.001f)
        assertEquals(25.5f, henshinBatteryWidth(showInside = true, hasThreeDigitsAndAttr = false), 0.001f)
        assertEquals(28.5f, henshinBatteryWidth(showInside = true, hasThreeDigitsAndAttr = true), 0.001f)
    }

    @Test
    fun henshinCellularWidth_expandsForLongPlusLabels() {
        assertTrue(henshinCellularVirtualWidth("") < henshinCellularVirtualWidth("5G"))
        assertTrue(henshinCellularVirtualWidth("5G") < henshinCellularVirtualWidth("5G+"))
        assertEquals(henshinCellularBarsLeft("4G+"), henshinCellularBarsLeft("5G+"), 0.001f)
        assertTrue(henshinCellularBarsLeft("5G") >= 1.9f)
        assertTrue(henshinCellularBarsLeft("5G+") >= 4.8f)
    }

    @Test
    fun henshinVolteState_tracksActiveSubscriptionsAndRetains() {
        try {
            HenshinVolteState.retain(emptySet())
            assertFalse(HenshinVolteState.isVolteActive.value)

            HenshinVolteState.setRegistered(1, true)
            assertTrue(HenshinVolteState.isVolteActive.value)

            HenshinVolteState.retain(setOf(2))
            assertFalse(HenshinVolteState.isVolteActive.value)

            HenshinVolteState.setRegistered(2, true)
            HenshinVolteState.setRegistered(2, false)
            assertFalse(HenshinVolteState.isVolteActive.value)
        } finally {
            HenshinVolteState.retain(emptySet())
        }
    }

    private fun packed(level: Int, numLevels: Int): Int =
        (level and 0xff) or ((numLevels and 0xff) shl 8)
}
