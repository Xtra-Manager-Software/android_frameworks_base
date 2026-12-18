/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.controls

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExpandedBlockContentTest {
    @Test
    fun gridBlocks_openTheirOwnCard() {
        assertEquals(ExpandedBlockKind.MEDIA, expandedBlockKind("grid:@media"))
        assertEquals(ExpandedBlockKind.BRIGHTNESS, expandedBlockKind("grid:@brightness"))
        assertEquals(ExpandedBlockKind.VOLUME, expandedBlockKind("grid:@volume"))
    }

    @Test
    fun rowsOfTheConnections_openWifiAndBluetooth() {
        assertEquals(ExpandedBlockKind.WIFI, expandedBlockKind("grid:links:internet"))
        assertEquals(ExpandedBlockKind.WIFI, expandedBlockKind("grid:links:wifi"))
        assertEquals(ExpandedBlockKind.BLUETOOTH, expandedBlockKind("grid:links:bt"))
    }

    @Test
    fun tilesAndQuickControls_openWifiAndBluetooth() {
        assertEquals(ExpandedBlockKind.WIFI, expandedBlockKind("grid:internet"))
        assertEquals(ExpandedBlockKind.BLUETOOTH, expandedBlockKind("grid:bt"))
        assertEquals(ExpandedBlockKind.WIFI, expandedBlockKind("quick:wifi"))
        assertEquals(ExpandedBlockKind.BLUETOOTH, expandedBlockKind("quick:bluetooth"))
        assertEquals(ExpandedBlockKind.BRIGHTNESS, expandedBlockKind("quick:@brightness"))
        assertEquals(ExpandedBlockKind.VOLUME, expandedBlockKind("quick:@volume"))
    }

    @Test
    fun playerOfTheCombinedPanel_opensTheMediaCard() {
        assertEquals(ExpandedBlockKind.MEDIA, expandedBlockKind("quick:@media"))
    }

    @Test
    fun otherBlocks_openNothing() {
        assertNull(expandedBlockKind("grid:links:airplane"))
        assertNull(expandedBlockKind("grid:@links"))
        assertNull(expandedBlockKind("grid:flashlight"))
        assertFalse(isExpandedContentAllowed("grid:flashlight"))
    }

    @Test
    fun everyCard_mayShowOverTheLockScreen() {
        listOf("grid:@media", "grid:@brightness", "grid:@volume", "quick:wifi", "grid:links:bt")
            .forEach { assertTrue(it, isExpandedContentAllowed(it)) }
    }
}
