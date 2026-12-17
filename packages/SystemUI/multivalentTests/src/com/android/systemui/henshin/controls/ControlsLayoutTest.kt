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
        assertEquals(9, pushed["saver"]?.y)
        check(moved)
        check(pushed)
    }

    @Test
    fun move_toABlockOfTheSameSize_changesPlaces() {
        val sliders = layout.moved(VOLUME, 0, 0)
        assertEquals(2, sliders[BRIGHTNESS]?.x)
        assertEquals(9, sliders.rows - 4)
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
    fun drop_leavesNoSlivers() {
        fun dropped(id: String, x: Float, y: Float) =
            layout.dropped(layout[id]!!, x, y)[id]!!.let { it.x to it.y }
        assertEquals(3 to 9, dropped("saver", 3.9f, 8.2f))
        assertEquals(2 to 0, dropped(BRIGHTNESS, 1.6f, .4f))
        assertEquals(4 to 0, dropped(LINKS, 3.6f, 1f))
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
        val right = layout.dropped(layout[VOLUME]!!, 9.6f, .3f)
        assertEquals(ControlBlock(VOLUME, 10, 0, ControlSize(2, 9)), right[VOLUME])
        assertEquals(ControlBlock(LINKS, 2, 0, ControlSize(8, 6)), right[LINKS])
        assertEquals(ControlBlock(MEDIA, 2, 6, ControlSize(8, 3)), right[MEDIA])
        val back = right.dropped(right[VOLUME]!!, 1.8f, 0f)
        assertEquals(layout.blocks.toSet(), back.blocks.toSet())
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
            assertTrue("$id $size", size.width * size.height > 3 * 3)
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
                        val x = random.nextFloat() * 17 - 1
                        now.dropped(block, x, random.nextFloat() * 41 - 1)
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
        val tiles = layout.blocks.filter { it.isTile }
        for (a in tiles) for (b in tiles) {
            assertTrue("line $a $b", a.y == b.y || a.bottom <= b.y || b.bottom <= a.y)
        }
        for (y in 0 until layout.rows) assertTrue(
            "row $y",
            layout.blocks.any { y >= it.y && y < it.bottom },
        )
    }

    @Test
    fun lines_ofTiles_stayLines() {
        // A slider that ends with the buttons does not lift the tile below it.
        val long =
            ControlsLayout(
                    listOf(
                        ControlBlock(BRIGHTNESS, 9, 0, ControlSize(3, 11)),
                        ControlBlock("a", 0, 0, TILE),
                        ControlBlock("b", 0, 4, TILE),
                        ControlBlock("c", 0, 8, TILE),
                    )
                )
                .withTiles(listOf("a", "b", "c", "d", "e", "f", "g", "h", "i", "j"), links)
        assertEquals(setOf(0, 4, 8, 12), long.blocks.map { it.y }.toSet())
        assertEquals(0, long["j"]?.x)
        assertEquals(12, long["j"]?.y)

        // A wide tile that becomes a small one with a name lowers all of the next line by one.
        val wide =
            ControlsLayout(
                listOf(
                    ControlBlock("w", 0, 0, ControlSize(6, 3)),
                    ControlBlock("v", 6, 0, ControlSize(6, 3)),
                    ControlBlock("a", 0, 3, TILE),
                    ControlBlock("b", 9, 3, TILE),
                )
            )
        val small = wide.resized("w", TILE)
        assertEquals(4, small["a"]?.y)
        assertEquals(4, small["b"]?.y)
        check(small)

        // Only the tiles below a block that is put on their line go to the next one.
        val line = ControlsLayout((0..3).map { ControlBlock("t$it", it * 3, 0, TILE) })
        val pushed = line.withTiles(listOf("t0", "t1", "t2", "t3", "w"), links)
        val put = pushed.resized("w", ControlSize(6, 3)).moved("w", 0, 0)
        assertEquals(listOf(4, 4, 0, 0), (0..3).map { put["t$it"]?.y })
        check(put)
    }

    @Test
    fun names_makeRoom_inASavedLayout() {
        fun old(id: String, x: Int, y: Int) = ControlBlock(id, x, y, ControlSize(3, 3))
        val saved =
            ControlsLayout(
                listOf(
                    ControlBlock(LINKS, 0, 0, ControlSize(6, 6)),
                    ControlBlock(MEDIA, 6, 0, ControlSize(6, 6)),
                    ControlBlock(BRIGHTNESS, 6, 6, ControlSize(3, 9)),
                    ControlBlock(VOLUME, 9, 6, ControlSize(3, 9)),
                    old("a", 0, 6),
                    old("b", 3, 6),
                    old("c", 0, 9),
                    old("d", 0, 12),
                    old("e", 0, 15),
                    old("f", 9, 15),
                    ControlBlock("g", 0, 18, ControlSize(6, 3)),
                )
            )
        val new = saved.withNames()
        assertEquals(ControlBlock(BRIGHTNESS, 6, 6, ControlSize(3, 11)), new[BRIGHTNESS])
        assertEquals(saved[LINKS], new[LINKS])
        assertEquals(listOf(6, 6, 10, 14, 18, 18), "abcdef".map { new["$it"]?.y })
        assertEquals(ControlBlock("g", 0, 22, ControlSize(6, 3)), new["g"])
        assertEquals(new, new.withNames())
        check(new)
    }

    @Test
    fun empties_areInLineWithTheTiles() {
        val blocks =
            listOf(
                ControlBlock(BRIGHTNESS, 9, 0, ControlSize(3, 7)),
                ControlBlock("a", 0, 0, TILE),
                ControlBlock("b", 0, 4, TILE),
                ControlBlock("c", 0, 8, TILE),
            )
        assertEquals(
            listOf(3 to 0, 3 to 4, 3 to 8, 6 to 0, 6 to 4, 6 to 8, 9 to 8),
            ControlsLayout(blocks).empties,
        )
    }

    @Test
    fun wide_fillsALargerLeftPart() {
        val wide = layout.wide(16)
        assertEquals(28, wide.columns)
        assertEquals(ControlBlock(LINKS, 4, 0, ControlSize(12, 6)), wide[LINKS])
        assertEquals(ControlBlock(MEDIA, 4, 6, ControlSize(12, 3)), wide[MEDIA])
        assertEquals(ControlBlock("torch", 16, 0, ControlSize(3, 3)), wide["torch"])
        val below =
            ControlsLayout(
                listOf(
                    ControlBlock(LINKS, 0, 0, ControlSize(6, 6)),
                    ControlBlock(MEDIA, 6, 0, ControlSize(6, 6)),
                    ControlBlock(BRIGHTNESS, 6, 6, ControlSize(3, 11)),
                    ControlBlock(VOLUME, 9, 6, ControlSize(3, 11)),
                )
            )
        val low = below.wide(14)
        assertEquals(9, low.rows)
        assertEquals(ControlBlock(LINKS, 0, 0, ControlSize(10, 6)), low[LINKS])
        assertEquals(ControlBlock(MEDIA, 0, 6, ControlSize(10, 3)), low[MEDIA])
        assertEquals(12, low[VOLUME]?.x)
        val squares = below.wide(16)
        assertEquals(9, squares.rows)
        assertEquals(ControlBlock(MEDIA, 6, 0, ControlSize(6, 9)), squares[MEDIA])
        assertEquals(14, squares[VOLUME]?.x)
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

    /** A layout with sliders that end in the line of the names. */
    private val full =
        ControlsLayout(
            listOf(
                ControlBlock(LINKS, 0, 0, ControlSize(6, 6)),
                ControlBlock(MEDIA, 6, 0, ControlSize(6, 6)),
                ControlBlock("a", 0, 6, TILE),
                ControlBlock("b", 3, 6, TILE),
                ControlBlock(BRIGHTNESS, 6, 6, ControlSize(3, 7)),
                ControlBlock(VOLUME, 9, 6, ControlSize(3, 7)),
                ControlBlock("c", 0, 10, TILE),
                ControlBlock("d", 3, 10, TILE),
                ControlBlock("w1", 0, 14, ControlSize(6, 3)),
                ControlBlock("w2", 6, 14, ControlSize(6, 3)),
            ) + (0..9).map { ControlBlock("t$it", it % 4 * 3, 17 + it / 4 * 4, TILE) }
        )

    @Test
    fun compact_keepsWhatIsCompact() {
        assertEquals(full.blocks.toSet(), full.compacted().blocks.toSet())
        for (block in full.blocks) assertEquals(
            block.id,
            full.blocks.toSet(),
            full.dropped(block, block.x.toFloat(), block.y.toFloat()).blocks.toSet(),
        )
    }

    @Test
    fun compact_raisesWhatIsBelowAHole() {
        val gone = full.removed("b")
        assertEquals(3 to 6, gone["d"]!!.let { it.x to it.y })
        assertEquals(14, gone["w1"]?.y)
        check(gone)
        // The last tile below goes too, and the lines stay lines.
        val line = full.removed("t1")
        assertEquals(3 to 17, line["t5"]!!.let { it.x to it.y })
        assertEquals(3 to 21, line["t9"]!!.let { it.x to it.y })
        assertEquals(0 to 21, line["t4"]!!.let { it.x to it.y })
    }

    @Test
    fun compact_fillsTheRoomBesideAWideTile() {
        val layout =
            ControlsLayout(
                listOf(ControlBlock("w", 0, 0, ControlSize(6, 3))) +
                    (0..3).map { ControlBlock("a$it", it * 3, 3, TILE) } +
                    (0..3).map { ControlBlock("b$it", it * 3, 7, TILE) }
            )
        val compact = layout.compacted()
        fun places(name: String) = (0..3).map { compact["$name$it"]?.y }
        assertEquals(0, compact["w"]?.y)
        assertEquals(listOf(4, 4, 0, 0), places("a"))
        assertEquals(listOf(8, 8, 4, 4), places("b"))
        check(compact)
    }

    @Test
    fun drop_belowAnother_changesTheOrder() {
        val two =
            ControlsLayout(
                listOf(ControlBlock("a", 0, 0, TILE), ControlBlock("w", 0, 4, ControlSize(6, 3)))
            )
        val down = two.moved("a", 0, two.below(two["a"]!!))
        assertEquals(0, down["w"]?.y)
        assertEquals(3, down["a"]?.y)
        val up = down.moved("a", 0, down.above(down["a"]!!))
        assertEquals(two.blocks.toSet(), up.blocks.toSet())
    }

    @Test
    fun slider_goesOnToWhatIsBelowIt() {
        assertEquals(14, full.end(full[BRIGHTNESS]!!))
        assertEquals(6, full.end(full[LINKS]!!))
        // Nothing is below it, so that it ends with the buttons.
        assertEquals(
            7,
            ControlsLayout(listOf(ControlBlock(VOLUME, 0, 0, ControlSize(3, 7)))).let {
                it.end(it[VOLUME]!!)
            },
        )
        assertEquals(17, full.end(full["w1"]!!))
    }

    private val names = full.blocks.filter { it.hasName }.associate { it.id to 17f }

    private fun places(height: Float, names: Map<String, Float> = this.names) =
        ControlPlaces(full, ControlRoom(height, UNIT, GAP, 0f, 26f), names)

    @Test
    fun gaps_areTheSameEverywhere() {
        for (high in listOf(17f, 29f, 37f)) {
            // Of two names in a line the higher one counts.
            val all = names + ("a" to high)
            val places = places(9999f, all)
            assertEquals(1, places.pages.size)
            val page = places.pages.single()
            for (block in page.blocks) {
                val place = places[block.id]!!
                val next =
                    page.blocks
                        .filter { it.y >= block.bottom && it.x < block.right && block.x < it.right }
                        .minOfOrNull { places[it.id]!!.y } ?: continue
                assertEquals(block.id, GAP, next - place.y - place.height, .01f)
            }
            assertEquals(3 * UNIT - GAP + high, places["a"]!!.height, .01f)
            for (row in 0 until page.rows) {
                val rows = places.rows.single()
                assertEquals(row + .5f, rows.rowAt((rows.top(row) + rows.top(row + 1)) / 2), .01f)
            }
        }
    }

    @Test
    fun pages_keepBlocksWhole_andLoseNone() {
        for (height in 0..900 step 7) {
            val places = places(height.toFloat())
            val ids = places.pages.flatMap { page -> page.blocks.map { it.id } }
            assertEquals(full.blocks.map { it.id }.toSet(), ids.toSet())
            assertEquals(ids.size, ids.toSet().size)
            places.pages.forEach(::check)
            if (height < 300) continue
            val most = if (places.pages.size == 1) height.toFloat() else height - 26f
            assertTrue("$height", places.height <= most + .5f)
            for (id in ids) {
                val place = places[id]!!
                assertTrue("$height $id", place.y + place.height <= most + 1f)
            }
        }
        // The page of the phone, on which this was seen first.
        val places = places(700f)
        assertEquals(2, places.pages.size)
        assertEquals(setOf("t8", "t9"), places.pages[1].blocks.map { it.id }.toSet())
    }

    @Test
    fun drop_onAnotherPage() {
        val places = places(700f)
        val there = places.dropped("t0", 1, 2 * 3 * UNIT, 0f)
        assertEquals(full.blocks.size, there.blocks.size)
        check(there)
        val next = ControlPlaces(there, ControlRoom(700f, UNIT, GAP, 0f, 26f), names)
        // The others close the gap, and the tile is after them.
        assertEquals(0 to 17, there["t4"]!!.let { it.x to it.y })
        assertTrue(there["t0"]!!.y > there["t4"]!!.y)
        val back = next.dropped("t9", 0, 0f, next["a"]!!.y)
        assertEquals(0 to 6, back["t9"]!!.let { it.x to it.y })
        assertEquals(0 to 10, back["a"]!!.let { it.x to it.y })
        check(back)
    }

    @Test
    fun manyRandomPages_loseNothing() {
        val random = Random(11)
        var now = full
        repeat(4000) {
            val height = random.nextInt(50, 900).toFloat()
            val places = ControlPlaces(now, ControlRoom(height, UNIT, GAP, 0f, 26f), names)
            val page = random.nextInt(places.pages.size)
            val x = random.nextFloat() * 344
            now = places.dropped(now.blocks.random(random).id, page, x, random.nextFloat() * height)
            if (it % 5 == 0) {
                val block = now.blocks.random(random)
                val size = ControlsLayout.sizesOf(block.id).random(random)
                now = now.resized(block.id, size)
            }
            assertEquals(full.blocks.size, now.blocks.size)
            check(now)
        }
    }

    private companion object {
        const val UNIT = 344f / 12
        const val GAP = 16f
        val TILE = ControlSize(3, 4)
    }

    @Test
    fun list_hasTheTilesOfTheUserInTheirOrder_belowTheLargeBlocks() {
        val tiles = listOf("torch", "wifi", "rotation", "nfc", "saver", "cast")
        val list = ControlsPanel.COMBINED.start.withTiles(tiles, setOf("wifi"))
        assertEquals(tiles - "wifi", list.tiles)
        assertEquals(10, list["torch"]?.y)
        check(list)
    }

    @Test
    fun onlyTiles_keepTheirOrder_andLeaveNoGap() {
        val only = layout.onlyTiles()
        assertEquals(layout.tiles, only.tiles)
        assertEquals(layout.tiles, only.blocks.map { it.id })
        assertEquals(0, only["torch"]?.y)
        check(only)
    }

    @Test
    fun panels_areSavedUnderNamesOfTheirOwn() {
        // The first one is in the files of those who used it before there were two.
        assertEquals(listOf("grid", "combined"), ControlsPanel.entries.map { it.key })
    }
}
