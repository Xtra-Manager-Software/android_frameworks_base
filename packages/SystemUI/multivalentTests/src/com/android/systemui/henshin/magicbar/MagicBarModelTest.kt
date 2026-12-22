/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.magicbar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MagicBarModelTest {
    @Test
    fun defaultModeIsDynamicIslandAndLegacyBothFallsBack() {
        val settings = MagicBarSettings.Default
        assertEquals(MagicBarMode.DynamicIsland, settings.mode)
        assertEquals(MagicBarMode.DynamicIsland, MagicBarMode.from(3))
        assertTrue(settings.shouldSuppressAospBatteryEvent())
        assertFalse(settings.copy(mode = MagicBarMode.Off).shouldSuppressAospBatteryEvent())
        assertFalse(
            settings
                .copy(categoryOverrides = mapOf(MagicBarCategory.Charging to false))
                .shouldSuppressAospBatteryEvent()
        )
    }

    @Test
    fun priorityQueueOrdersCallAboveMediaAboveHotspot() {
        val media = MagicBarItem("media", MagicBarCategory.Media, "Track", updatedAtMs = 500)
        val hotspot = MagicBarItem("hotspot", MagicBarCategory.Hotspot, "Hotspot", updatedAtMs = 900)
        val call = MagicBarItem("call", MagicBarCategory.Call, "Alex", updatedAtMs = 100)
        val resolved = MagicBarQueue.resolve(listOf(media, hotspot, call), emptyList(), MagicBarSettings.Default, 1000)
        assertEquals(listOf("call", "media", "hotspot"), resolved.map { it.id })
    }

    @Test
    fun categoryDefaultsRespectOptInAndOverrides() {
        val vpn = MagicBarItem("vpn", MagicBarCategory.Vpn, "VPN")
        val hotspot = MagicBarItem("hotspot", MagicBarCategory.Hotspot, "Hotspot")
        val listDefault = MagicBarQueue.resolve(listOf(vpn, hotspot), emptyList(), MagicBarSettings.Default, 1000)
        assertEquals(listOf("hotspot"), listDefault.map { it.id })

        val enabledVpn = MagicBarSettings.Default.copy(categoryOverrides = mapOf(MagicBarCategory.Vpn to true))
        val listOptIn = MagicBarQueue.resolve(listOf(vpn, hotspot), emptyList(), enabledVpn, 1000)
        assertEquals(listOf("hotspot", "vpn"), listOptIn.map { it.id })
    }

    @Test
    fun transientItemsExpireAndPackageMuteFilters() {
        val chg =
            MagicBarItem(
                id = "charging",
                category = MagicBarCategory.Charging,
                title = "Charging",
                isTransient = true,
                expiresAtMs = 4000,
            )
        val mutedMedia =
            MagicBarItem("m1", MagicBarCategory.Media, "Song", packageName = "com.example.muted")
        val settings = MagicBarSettings.Default.copy(disabledPackages = setOf("com.example.muted"))

        val before = MagicBarQueue.resolve(listOf(mutedMedia), listOf(chg), settings, nowMs = 3000)
        assertEquals(listOf("charging"), before.map { it.id })

        val after = MagicBarQueue.resolve(listOf(mutedMedia), listOf(chg), settings, nowMs = 4001)
        assertTrue(after.isEmpty())
    }

    @Test
    fun dualSplitUsesPrimaryAndNextItem() {
        val call = MagicBarItem("call", MagicBarCategory.Call, "Alex")
        val media = MagicBarItem("media", MagicBarCategory.Media, "Song")
        val ui = MagicBarUiState(items = listOf(call, media), activeIndex = 0)
        assertEquals("call", ui.primaryItem?.id)
        assertEquals("media", ui.secondaryItem?.id)

        val single = MagicBarUiState(items = listOf(call))
        assertNull(single.secondaryItem)
    }

    @Test
    fun cutoutGeometryCentersOnTopPunchHoleAndFallsBackInLandscape() {
        val portrait =
            IslandCutoutGeometry.compute(
                screenWidthPx = 1080,
                cutoutLeft = 500,
                cutoutTop = 20,
                cutoutRight = 580,
                cutoutBottom = 94,
                density = 2.75f,
                isLandscape = false,
            )
        assertTrue(portrait.hasCutout)
        assertEquals(540, portrait.centerX)
        assertEquals(20, portrait.topY)

        val landscape =
            IslandCutoutGeometry.compute(
                screenWidthPx = 2400,
                cutoutLeft = 20,
                cutoutTop = 500,
                cutoutRight = 94,
                cutoutBottom = 580,
                density = 2.75f,
                isLandscape = true,
            )
        assertFalse(landscape.hasCutout)
        assertEquals(1200, landscape.centerX)
    }

    @Test
    fun foregroundAppItemHidesWhileInsideAppAndReturnsOnHome() {
        val spotify =
            MagicBarItem("sys_media", MagicBarCategory.Media, "Track", packageName = "com.spotify.music")
        val hotspot = MagicBarItem("sys_hotspot", MagicBarCategory.Hotspot, "Hotspot")

        val insideSpotify =
            MagicBarQueue.resolve(
                listOf(spotify, hotspot),
                emptyList(),
                MagicBarSettings.Default,
                nowMs = 1000,
                foregroundPackage = "com.spotify.music",
            )
        assertEquals(listOf("sys_hotspot"), insideSpotify.map { it.id })

        val onHome =
            MagicBarQueue.resolve(
                listOf(spotify, hotspot),
                emptyList(),
                MagicBarSettings.Default,
                nowMs = 1000,
                foregroundPackage = "com.android.launcher3",
            )
        assertEquals(listOf("sys_media", "sys_hotspot"), onHome.map { it.id })
    }

    @Test
    fun commaDecimalFormattingAndBatteryTempFallbackWork() {
        assertEquals("99,10%", MagicBarFormat.formatDecimalPercent(99.1))
        assertEquals("100,00%", MagicBarFormat.formatDecimalPercent(100.0))
        assertEquals("18,5 W", MagicBarFormat.formatWatts(18.5))
        assertEquals("33,2°C", MagicBarFormat.formatTempC(332))

        val accurate =
            MagicBarFormat.computeDecimalPercent(
                level = 99,
                scale = 100,
                chargeCounterUah = 3_552_735,
                maxCapacityUah = 3_585_000,
                isFull = false,
            )
        assertEquals("99,10%", MagicBarFormat.formatDecimalPercent(accurate))

        // Drifted counter (e.g. simulated dumpsys level) safely falls back to integer level.
        val fallback =
            MagicBarFormat.computeDecimalPercent(
                level = 78,
                scale = 100,
                chargeCounterUah = 3_585_000,
                maxCapacityUah = 3_585_000,
                isFull = false,
            )
        assertEquals("78,00%", MagicBarFormat.formatDecimalPercent(fallback))
        assertEquals(MagicBarAccent.Cyan, MagicBarFormat.batteryTempAccent(332))
        assertEquals(MagicBarAccent.Amber, MagicBarFormat.batteryTempAccent(370))
        assertEquals(MagicBarAccent.Red, MagicBarFormat.batteryTempAccent(415))
    }

    @Test
    fun islandAlwaysOnAndNowBarBatteryTempOnlyApplyToTheirOwnMode() {
        val temp = MagicBarItem("sys_battery_temp", MagicBarCategory.BatteryTemp, "Battery Temp")
        val hotspot = MagicBarItem("sys_hotspot", MagicBarCategory.Hotspot, "Hotspot")

        val islandIdle =
            MagicBarUiState(
                settings = MagicBarSettings(mode = MagicBarMode.DynamicIsland, islandAlwaysOn = true),
                items = emptyList(),
            )
        assertTrue(islandIdle.showIdleIsland)
        assertTrue(islandIdle.showDynamicIsland)
        assertNull(islandIdle.primaryItem)

        val islandNoTemp =
            MagicBarQueue.resolve(
                listOf(temp),
                emptyList(),
                MagicBarSettings(mode = MagicBarMode.DynamicIsland, nowBarBatteryTempAlwaysOn = true),
                nowMs = 1000,
            )
        assertTrue(islandNoTemp.isEmpty())

        val nowBarTempOnly =
            MagicBarQueue.resolve(
                listOf(temp),
                emptyList(),
                MagicBarSettings(mode = MagicBarMode.NowBar, nowBarBatteryTempAlwaysOn = true),
                nowMs = 1000,
            )
        assertEquals(listOf("sys_battery_temp"), nowBarTempOnly.map { it.id })

        val nowBarWithHotspot =
            MagicBarQueue.resolve(
                listOf(temp, hotspot),
                emptyList(),
                MagicBarSettings(mode = MagicBarMode.NowBar, nowBarBatteryTempAlwaysOn = true),
                nowMs = 1000,
            )
        assertEquals(listOf("sys_hotspot", "sys_battery_temp"), nowBarWithHotspot.map { it.id })
    }

    @Test
    fun compactVisualKeyIgnoresTickUpdatesToPreventMusicAndChargingFlicker() {
        val media1 =
            MagicBarItem(
                id = "sys_media",
                category = MagicBarCategory.Media,
                title = "Song A",
                isPlaying = true,
                positionMs = 1000L,
                durationMs = 180_000L,
                progress = 0.01f,
            )
        val media2 = media1.copy(positionMs = 2000L, progress = 0.02f)
        assertEquals(media1.compactVisualKey(), media2.compactVisualKey())

        val chg1 =
            MagicBarItem(
                id = "sys_charging",
                category = MagicBarCategory.Charging,
                title = "Charging",
                decimalPercentText = "99,10%",
                wattageText = "18,5 W",
            )
        val chg2 = chg1.copy(decimalPercentText = "99,12%", wattageText = "19,2 W")
        assertEquals(chg1.compactVisualKey(), chg2.compactVisualKey())
    }
}
