/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.controls

import com.android.systemui.henshin.controls.ControlsLayout.Companion.CELL
import com.android.systemui.henshin.controls.ControlsLayout.Companion.COLUMNS

/**
 * Where the rows of units are in pixels. A row in which tiles have their [names] is as high as the
 * highest of these, so that the next blocks follow with the same gap as everywhere.
 */
class ControlsRows(layout: ControlsLayout, private val unit: Float, names: Map<String, Float>) {
    private val tops =
        FloatArray(layout.rows + 1).also { tops ->
            val named = layout.blocks.filter { it.hasName }.groupBy { it.bottom - 1 }
            for (row in 0 until layout.rows) {
                val most = named[row]?.maxOf { names[it.id] ?: unit }
                tops[row + 1] = tops[row] + (most ?: unit)
            }
        }

    /** Below the last row, with the gap that follows it. */
    val bottom
        get() = tops.last()

    fun top(row: Int): Float = tops[row]

    /** The row with its parts at some pixels, as if there were more rows on both sides. */
    fun rowAt(pixels: Float): Float {
        val last = tops.lastIndex
        if (pixels < 0f || last == 0) return pixels / unit
        if (pixels >= bottom) return last + (pixels - bottom) / unit
        val row = (0 until last).last { tops[it] <= pixels }
        return row + (pixels - tops[row]) / (tops[row + 1] - tops[row])
    }
}

/**
 * The row at which a block ends on the screen. Sliders and cards go on to what is below them. Where
 * a button would fit, the room stays free.
 */
fun ControlsLayout.end(block: ControlBlock): Int {
    if (block.isTile) return block.bottom
    val next =
        blocks
            .filter { it.y >= block.bottom && it.x < block.right && block.x < it.right }
            .minOfOrNull { it.y } ?: return block.bottom
    return if (next - block.bottom < CELL) next else block.bottom
}

/**
 * Cuts the blocks into pages, of which each is as high as [room]. Blocks stay whole, tiles of one
 * line stay together, and nothing comes before what was above it.
 */
fun ControlsLayout.pages(
    room: Float,
    unit: Float,
    gap: Float,
    names: Map<String, Float>,
): List<ControlsLayout> {
    val pages = mutableListOf<ControlsLayout>()
    var rest = this
    while (rest.blocks.isNotEmpty()) {
        val rows = ControlsRows(rest, unit, names)
        val late = mutableSetOf<ControlBlock>()
        fun isLate(block: ControlBlock) =
            // Half a pixel is lost in the sum.
            rows.top(block.bottom) - gap > room + .5f ||
                late.any { it.y < block.y && it.x < block.right && block.x < it.right }
        for ((_, line) in rest.blocks.groupBy { it.y }.toSortedMap()) {
            val (tiles, large) = line.partition { it.isTile }
            if (tiles.any(::isLate)) late += tiles
            late += large.filter(::isLate)
        }
        // Something has to be there, even if it is too high.
        val here = (rest.blocks - late).ifEmpty { rest.blocks.filter { it.y == 0 } }
        pages += ControlsLayout(here, columns)
        rest = ControlsLayout(rest.blocks - here.toSet(), columns).compacted()
    }
    return pages.ifEmpty { listOf(this) }
}

/** The pages below each other again. */
fun List<ControlsLayout>.stacked(): ControlsLayout {
    var top = 0
    return ControlsLayout(
        flatMap { page -> page.blocks.map { it.copy(y = it.y + top) }.also { top += page.rows } },
        first().columns,
    )
}

/** The layout after a finger left [id] on a [page]. */
fun List<ControlsLayout>.dropped(id: String, page: Int, x: Float, y: Float): ControlsLayout {
    val block = firstNotNullOfOrNull { it[id] } ?: return stacked()
    return mapIndexed { i, it ->
            when {
                i == page -> it.dropped(block, x, y)
                it[id] == null -> it
                block.isTile -> it.without(id)
                else -> it.removed(id)
            }
        }
        .stacked()
        .compacted()
}

/** Where a block is on its [page], in pixels. */
data class ControlPlace(
    val page: Int,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
)

/** The measures of the room, which the blocks have. */
data class ControlRoom(
    val height: Float,
    val unit: Float,
    val gap: Float,
    /** Between the two parts of a wide grid. */
    val middle: Float,
    /** What the dots need if there is more than one page. */
    val dots: Float,
)

/** All blocks of a layout with their places. */
class ControlPlaces(
    layout: ControlsLayout,
    private val room: ControlRoom,
    names: Map<String, Float>,
) {
    /** Where the right part of a wide grid begins. */
    private val right = layout.columns - COLUMNS

    val pages: List<ControlsLayout> =
        layout.pages(room.height, room.unit, room.gap, names).let {
            if (it.size == 1) it
            else layout.pages(room.height - room.dots, room.unit, room.gap, names)
        }
    val rows = pages.map { ControlsRows(it, room.unit, names) }

    /** Of the highest page. */
    val height = (rows.maxOf { it.bottom } - room.gap).coerceAtLeast(0f)

    private val places = buildMap {
        for ((i, page) in pages.withIndex()) for (block in page.blocks) {
            val top = rows[i].top(block.y)
            put(
                block.id,
                ControlPlace(
                    i,
                    left(block.x),
                    top,
                    block.size.width * room.unit - room.gap,
                    rows[i].top(page.end(block)) - room.gap - top,
                ),
            )
        }
    }

    operator fun get(id: String): ControlPlace? = places[id]

    /** For a block of this layout. */
    fun getValue(id: String): ControlPlace = places.getValue(id)

    /** The places for a button, where nothing is. */
    val empties: List<ControlPlace>
        get() {
            val side = CELL * room.unit - room.gap
            return pages.flatMapIndexed { i, page ->
                page.empties.map { (x, y) -> ControlPlace(i, left(x), rows[i].top(y), side, side) }
            }
        }

    /** The layout after a finger left [id] at some pixels of a [page]. */
    fun dropped(id: String, page: Int, x: Float, y: Float): ControlsLayout =
        pages.dropped(id, page, x / room.unit, rows[page].rowAt(y))

    private fun left(x: Int) = x * room.unit + if (right > 0 && x >= right) room.middle else 0f
}
