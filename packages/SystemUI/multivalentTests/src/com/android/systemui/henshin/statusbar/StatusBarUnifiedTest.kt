/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.statusbar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class StatusBarUnifiedTest {

    @Before
    fun setUp() {
        HenshinUnifiedStatusState.resetForTest()
    }

    @Test
    fun unifiedClusterMode_unknownFallsBackToOff() {
        assertEquals(UnifiedClusterMode.Off, UnifiedClusterMode.from(-1))
        assertEquals(UnifiedClusterMode.Off, UnifiedClusterMode.from(99))
        assertEquals(UnifiedClusterMode.IosRing, UnifiedClusterMode.from(1))
        assertEquals(UnifiedClusterMode.HenshinHalo, UnifiedClusterMode.from(2))
        assertEquals(UnifiedClusterMode.DuoPill, UnifiedClusterMode.from(3))
    }

    @Test
    fun isUnifiedClusterActive_neverActiveOnAndroidStock() {
        val tuning = StatusBarTuning(unifiedClusterMode = UnifiedClusterMode.HenshinHalo)
        assertTrue(tuning.isUnifiedClusterActive(StatusBarStyle.Henshin))
        assertTrue(tuning.isUnifiedClusterActive(StatusBarStyle.Ios))
        assertFalse(tuning.isUnifiedClusterActive(StatusBarStyle.Oem))
        assertFalse(StatusBarTuning.Default.isUnifiedClusterActive(StatusBarStyle.Henshin))
    }

    @Test
    fun centerGlyph_prefersWifiThenSosThenCellularLabel() {
        val base =
            UnifiedStatusSnapshot(
                wifiVisible = true,
                wifiLevel = 3,
                wifiNoInternet = false,
                filledBars = 4,
                networkLabel = "5G",
            )
        assertEquals(UnifiedCenterGlyph.Wifi(3, false), base.centerGlyph())

        val cellOnly = base.copy(wifiVisible = false)
        assertEquals(UnifiedCenterGlyph.CellularLabel("5G"), cellOnly.centerGlyph())

        val noSim = cellOnly.copy(noSim = true, networkLabel = "")
        assertEquals(UnifiedCenterGlyph.Sos, noSim.centerGlyph())
        assertTrue(noSim.showEmptyDots())
    }

    @Test
    fun arcSweepDeg_clampsToZeroThrough240() {
        assertEquals(0f, UnifiedStatusSnapshot.arcSweepDeg(-5), 0.01f)
        assertEquals(120f, UnifiedStatusSnapshot.arcSweepDeg(50), 0.01f)
        assertEquals(240f, UnifiedStatusSnapshot.arcSweepDeg(100), 0.01f)
        assertEquals(240f, UnifiedStatusSnapshot.arcSweepDeg(140), 0.01f)
    }

    @Test
    fun dualSim_picksDefaultDataSubIdOrFirstActive() {
        val sim1 = UnifiedCellState(subId = 1, filledBars = 2, networkLabel = "4G")
        val sim2 = UnifiedCellState(subId = 2, filledBars = 4, networkLabel = "5G")

        HenshinUnifiedStatusState.updateCell(sim1)
        HenshinUnifiedStatusState.updateCell(sim2)
        HenshinUnifiedStatusState.updateActiveSubs(listOf(1, 2), dataSubId = 2)
        assertEquals(4, HenshinUnifiedStatusState.snapshot.value.filledBars)
        assertEquals("5G", HenshinUnifiedStatusState.snapshot.value.networkLabel)

        HenshinUnifiedStatusState.updateActiveSubs(listOf(1, 2), dataSubId = -1)
        assertEquals(2, HenshinUnifiedStatusState.snapshot.value.filledBars)
        assertEquals("4G", HenshinUnifiedStatusState.snapshot.value.networkLabel)
    }
}
