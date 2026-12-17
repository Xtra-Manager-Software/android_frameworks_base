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
        assertEquals(ControlBlock("torch", 0, 9, TILE), layout["torch"])
        assertEquals(6, layout["saver"]?.x)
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
        val moved = layout.moved("saver", 9, 9)
        assertEquals(9, moved["saver"]?.x)
        assertEquals(0, moved["torch"]?.x)
        val pushed = layout.moved(MEDIA, 4, 0)
        assertEquals(0, pushed[MEDIA]?.y)
        assertEquals(3, pushed[LINKS]?.y)
        assertEquals(9, pushed["torch"]?.y)
        check(moved)
        check(pushed)
    }

    @Test
    fun move_toABlockOfTheSameSize_changesPlaces() {
        val sliders = layout.moved(VOLUME, 0, 0)
        assertEquals(2, sliders[BRIGHTNESS]?.x)
        assertEquals(9, sliders.rows - 3)
        val tiles = layout.moved("torch", 6, 9)
        assertEquals(0, tiles["saver"]?.x)
        assertEquals(9, tiles["saver"]?.y)
        check(sliders)
        check(tiles)
    }

    @Test
    fun move_staysInTheGrid() {
        assertEquals(4, layout.moved(LINKS, 19, 0)[LINKS]?.x)
        assertEquals(0, layout.moved(LINKS, -3, -3)[LINKS]?.y)
    }

    @Test
    fun snap_leavesNoSlivers() {
        assertEquals(3 to 9, layout.snapped("saver", 3.9f, 8.2f))
        assertEquals(2 to 0, layout.snapped(BRIGHTNESS, 1.6f, .4f))
        assertEquals(4 to 0, layout.snapped(LINKS, 3.6f, 1f))
    }

    @Test
    fun slider_takesAndGivesRoom_withoutGaps() {
        val broad = layout.resized(BRIGHTNESS, ControlSize(3, 9))
        assertEquals(3, broad[VOLUME]?.x)
        assertEquals(ControlBlock(LINKS, 5, 0, ControlSize(7, 6)), broad[LINKS])
        assertEquals(ControlBlock(MEDIA, 5, 6, ControlSize(7, 3)), broad[MEDIA])
        assertEquals(layout.rows, broad.rows)
        assertEquals(layout[LINKS], broad.resized(BRIGHTNESS, ControlSize(2, 9))[LINKS])
        check(broad)
    }

    @Test
    fun slider_movesToTheOtherSide_andTheCardsFollow() {
        val (x, y) = layout.snapped(VOLUME, 9.6f, .3f)
        val right = layout.moved(VOLUME, x, y)
        assertEquals(ControlBlock(VOLUME, 10, 0, ControlSize(2, 9)), right[VOLUME])
        assertEquals(ControlBlock(LINKS, 2, 0, ControlSize(8, 6)), right[LINKS])
        assertEquals(ControlBlock(MEDIA, 2, 6, ControlSize(8, 3)), right[MEDIA])
        val (left, top) = right.snapped(VOLUME, 1.8f, 0f)
        assertEquals(layout.blocks.toSet(), right.moved(VOLUME, left, top).blocks.toSet())
        check(right)
    }

    @Test
    fun sliders_asBars_leaveNoGapBesideTheCards() {
        val bar = layout.resized(BRIGHTNESS, ControlSize(12, 2))
        assertEquals(ControlBlock(VOLUME, 0, 2, ControlSize(2, 9)), bar[VOLUME])
        assertEquals(ControlBlock(LINKS, 2, 2, ControlSize(10, 6)), bar[LINKS])
        check(bar)
    }

    @Test
    fun slider_thatGoes_leavesNoGap_andComesBackNextToTheOther() {
        val alone = layout.removed(BRIGHTNESS)
        assertEquals(0, alone[VOLUME]?.x)
        assertEquals(ControlBlock(LINKS, 2, 0, ControlSize(10, 6)), alone[LINKS])
        val both = alone.added(BRIGHTNESS)
        assertEquals(2, both[BRIGHTNESS]?.x)
        assertEquals(layout[LINKS], both[LINKS])
        check(alone)
        check(both)
    }

    @Test
    fun card_thatGetsLower_takesTheOneBelowWithIt() {
        val low = layout.resized(LINKS, ControlSize(8, 3))
        assertEquals(3, low[MEDIA]?.y)
        assertEquals(6, low.resized(LINKS, ControlSize(8, 6))[MEDIA]?.y)
        check(low)
    }

    @Test
    fun resize_atTheEdge_movesInwards() {
        val wide = layout.moved("torch", 9, 9).resized("torch", ControlSize(6, 3))
        assertEquals(6, wide["torch"]?.x)
        assertEquals(12, layout.resized(VOLUME, ControlSize(12, 2))[VOLUME]?.size?.width)
        check(wide)
    }

    @Test
    fun tidy_closesGaps() {
        val tidy = layout.removed("torch").moved("saver", 9, 12).tidy()
        assertEquals(ControlBlock("dark", 0, 9, TILE), tidy["dark"])
        assertEquals(ControlBlock("saver", 3, 9, TILE), tidy["saver"])
        val bars =
            layout
                .resized(BRIGHTNESS, ControlSize(12, 2))
                .resized(VOLUME, ControlSize(12, 2))
                .tidy()
        assertEquals(12, bars[LINKS]?.size?.width)
        check(tidy)
        check(bars)
    }

    @Test
    fun onlyTiles_areAsSmallAsATile() {
        for (id in ControlsLayout.SPECIAL) for (size in ControlsLayout.sizesOf(id)) {
            assertTrue("$id $size", size.width * size.height > TILE.width * TILE.height)
        }
    }

    @Test
    fun manyRandomChanges_neverOverlap() {
        val random = Random(7)
        var now = layout
        repeat(20000) {
            val block = now.blocks.random(random)
            now =
                when (random.nextInt(9)) {
                    0 -> now.tidy()
                    1,
                    2,
                    3 -> now.resized(block.id, ControlsLayout.sizesOf(block.id).random(random))
                    4 -> now.removed(block.id).also(::check).added(block.id)
                    5 -> now.moved(block.id, random.nextInt(-1, 16), random.nextInt(-1, 40))
                    else -> {
                        val x = random.nextInt(-1, 16).toFloat()
                        val (left, top) = now.snapped(block.id, x, random.nextInt(-1, 40).toFloat())
                        now.moved(block.id, left, top)
                    }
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

        assertEquals(24, wide.columns)
        assertEquals(9, wide.rows)
        assertTrue(wide.blocks.filter { it.id in tiles }.all { it.x >= 12 })
        assertTrue(wide.blocks.filter { it.id !in tiles }.all { it.right <= 12 })
    }

    @Test
    fun wide_usesTheLeftHalfForManyTiles() {
        val wide = ControlsLayout.START.withTiles((1..20).map { "t$it" }, emptySet()).wide()

        assertEquals(12, wide.rows)
        for (a in wide.blocks) for (b in wide.blocks) {
            if (a.id != b.id) assertFalse(a.overlaps(b))
        }
    }

    private companion object {
        val TILE = ControlSize(3, 3)
    }
}
