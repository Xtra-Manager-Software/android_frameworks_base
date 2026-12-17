/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.controls

import com.android.systemui.henshin.controls.ControlsLayout.Companion.BRIGHTNESS
import com.android.systemui.henshin.controls.ControlsLayout.Companion.LINKS
import com.android.systemui.henshin.controls.ControlsLayout.Companion.MEDIA
import com.android.systemui.henshin.controls.ControlsLayout.Companion.START
import com.android.systemui.henshin.controls.ControlsLayout.Companion.VOLUME
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4

@RunWith(JUnit4::class)
class ControlsLayoutTest {
    private val links = setOf("wifi", "bt")
    private val layout = START.withTiles(listOf("wifi", "bt", "torch", "dark", "saver"), links)

    @Test
    fun tiles_followTheStart_andThoseOfTheCardAreLeftOut() {
        assertNull(layout["wifi"])
        assertEquals(ControlBlock("torch", 0, 3, ControlSize(1, 1)), layout["torch"])
        assertEquals(2, layout["saver"]?.x)
        check(layout)
    }

    @Test
    fun withoutTheCard_itsTilesComeBack() {
        val alone = layout.removed(LINKS).withTiles(listOf("wifi", "torch"), links)
        assertTrue(alone["wifi"] != null && alone["torch"] != null && alone["dark"] == null)
        check(alone)
    }

    @Test
    fun move_pushesOthersDown_andLeavesAGap() {
        val moved = layout.moved("saver", 3, 3)
        assertEquals(3, moved["saver"]?.x)
        assertEquals(0, moved["torch"]?.x)
        val pushed = layout.moved(MEDIA, 0, 0)
        assertEquals(0, pushed[MEDIA]?.y)
        assertEquals(1, pushed[BRIGHTNESS]?.y)
        assertEquals(3, pushed["torch"]?.y)
        check(moved)
        check(pushed)
    }

    @Test
    fun move_staysInTheGrid() {
        assertEquals(2, layout.moved(LINKS, 9, 0)[LINKS]?.x)
        assertEquals(0, layout.moved(LINKS, -3, -3)[LINKS]?.y)
    }

    @Test
    fun resize_atTheEdge_movesInwards() {
        val wide = layout.moved("torch", 3, 3).resized("torch", ControlSize(2, 1))
        assertEquals(2, wide["torch"]?.x)
        assertEquals(4, layout.resized(VOLUME, ControlSize(4, 1))[VOLUME]?.size?.width)
        check(wide)
    }

    @Test
    fun tidy_closesGaps() {
        val tidy = layout.removed(VOLUME).removed("torch").moved("saver", 3, 5).tidy()
        assertEquals(ControlBlock("dark", 3, 0, ControlSize(1, 1)), tidy["dark"])
        assertEquals(1, tidy["saver"]?.y)
        check(tidy)
    }

    @Test
    fun manyRandomChanges_neverOverlap() {
        val random = Random(7)
        var now = layout
        repeat(5000) {
            val block = now.blocks.random(random)
            now =
                when (random.nextInt(8)) {
                    0 -> now.tidy()
                    1,
                    2 -> now.resized(block.id, ControlsLayout.sizesOf(block.id).random(random))
                    else -> now.moved(block.id, random.nextInt(-1, 6), random.nextInt(-1, 12))
                }
            assertEquals(layout.blocks.size, now.blocks.size)
            check(now)
        }
    }

    private fun check(layout: ControlsLayout) {
        for ((i, a) in layout.blocks.withIndex()) {
            assertTrue("$a", a.x >= 0 && a.y >= 0 && a.right <= ControlsLayout.COLUMNS)
            for (b in layout.blocks.drop(i + 1)) assertFalse("$a $b", a.overlaps(b))
        }
        for (y in 0 until layout.rows) assertTrue(
            "row $y",
            layout.blocks.any { y >= it.y && y < it.bottom },
        )
    }

    @Test
    fun wide_separatesLargeBlocksAndTiles() {
        val tiles = (1..12).map { "t$it" }
        val wide = ControlsLayout.START.withTiles(tiles, emptySet()).wide()

        assertEquals(8, wide.columns)
        assertEquals(3, wide.rows)
        assertTrue(wide.blocks.filter { it.id in tiles }.all { it.x >= 4 })
        assertTrue(wide.blocks.filter { it.id !in tiles }.all { it.right <= 4 })
    }

    @Test
    fun wide_usesTheLeftHalfForManyTiles() {
        val wide = ControlsLayout.START.withTiles((1..20).map { "t$it" }, emptySet()).wide()

        assertEquals(4, wide.rows)
        for (a in wide.blocks) for (b in wide.blocks) {
            if (a.id != b.id) assertFalse(a.overlaps(b))
        }
    }
}
