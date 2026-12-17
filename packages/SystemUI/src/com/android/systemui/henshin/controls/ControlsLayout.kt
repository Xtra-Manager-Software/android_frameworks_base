/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.controls

import kotlin.math.abs

/** The width and height of a block in units, of which a tile has [ControlsLayout.CELL] each. */
data class ControlSize(val width: Int, val height: Int)

/**
 * One thing in the control center. The [id] is the spec of a tile, or one of the special blocks in
 * [ControlsLayout].
 */
data class ControlBlock(val id: String, val x: Int, val y: Int, val size: ControlSize) {
    val right
        get() = x + size.width

    val bottom
        get() = y + size.height

    fun overlaps(other: ControlBlock) =
        x < other.right && other.x < right && y < other.bottom && other.y < bottom
}

/**
 * The free grid of the control center. Blocks never overlap, cells may stay empty, but there are no
 * empty rows. Every change returns a new layout.
 *
 * The units are finer than the tiles, so that a slim slider takes no more room than it shows. The
 * cards next to it take the rest, and all gaps stay the same.
 */
data class ControlsLayout(val blocks: List<ControlBlock>, val columns: Int = COLUMNS) {
    val rows: Int = blocks.maxOfOrNull { it.bottom } ?: 0

    operator fun get(id: String): ControlBlock? = blocks.firstOrNull { it.id == id }

    /**
     * Puts [id] at a place. A block of the same size there changes places with it. A slider slips
     * in between the others. Anything else makes way downwards, and so does what is below it.
     */
    fun moved(id: String, x: Int, y: Int): ControlsLayout {
        val block = get(id) ?: return this
        val target =
            block.copy(x = x.coerceIn(0, COLUMNS - block.size.width), y = y.coerceIn(0, rows))
        if (block.isSlider) {
            val rest = removed(id)
            return rest.inserted(target) ?: rest.placed(target)
        }
        val other = blocks.firstOrNull { it.id != id && it.x == target.x && it.y == target.y }
        if (other?.size == block.size)
            return ControlsLayout(
                blocks.map {
                    when (it.id) {
                        id -> target
                        other.id -> it.copy(x = block.x, y = block.y)
                        else -> it
                    }
                }
            )
        return placed(target)
    }

    /** The place next to [x] and [y], where [id] leaves no sliver between itself and the others. */
    fun snapped(id: String, x: Float, y: Float): Pair<Int, Int> {
        val block = get(id) ?: return 0 to 0
        val others = if (block.isSlider) removed(id).blocks else blocks.filter { it.id != id }
        val top = (others.flatMap { listOf(it.y, it.bottom) } + 0).minBy { abs(it - y) }
        val last = COLUMNS - block.size.width
        val beside = others.filter { it.y < top + block.size.height && it.bottom > top }
        val columns =
            (0..last step CELL) +
                last +
                beside.flatMap { listOf(it.x, it.right, it.x - block.size.width) }
        return columns.filter { it in 0..last }.minBy { abs(it - x) } to top
    }

    /** The tops of the other blocks, for moves without a finger. */
    fun above(block: ControlBlock): Int =
        blocks.map { it.y }.filter { it < block.y }.maxOrNull() ?: 0

    fun below(block: ControlBlock): Int =
        blocks.map { it.y }.filter { it > block.y }.minOrNull() ?: block.bottom

    fun resized(id: String, size: ControlSize): ControlsLayout {
        val block = get(id) ?: return this
        val target = block.copy(x = block.x.coerceAtMost(COLUMNS - size.width), size = size)
        if (size.height < block.size.height && size.width == block.size.width) {
            // The card below it follows, so that no gap opens between them.
            val less = block.size.height - size.height
            return ControlsLayout(
                    blocks.map {
                        when {
                            it.id == id -> target
                            it.isFlexible && it.x == block.x && it.y == block.bottom ->
                                it.copy(y = it.y - less)
                            else -> it
                        }
                    }
                )
                .placed(target)
        }
        val others = blocks.filter { it.id != id }
        val wider = size.width - block.size.width
        val aside = others.shifted(block.y until block.bottom, block.right, wider)
        return when {
            aside != null -> ControlsLayout(aside + block).placed(target)
            block.isSlider -> removed(id).placed(target)
            else -> placed(target)
        }
    }

    /** What is next to it moves up to the others, if a card can fill the room. */
    fun removed(id: String): ControlsLayout {
        val block = get(id) ?: return this
        val others = blocks.filter { it.id != id }
        val closer = others.shifted(block.y until block.bottom, block.right, -block.size.width)
        val wider =
            others.map {
                val full = it.copy(size = it.size.copy(width = block.right - it.x))
                val isNext =
                    it.isFlexible && it.right == block.x && it.overlaps(block.copy(x = it.x))
                if (isNext && others.none { o -> o.id != it.id && o.overlaps(full) }) full else it
            }
        return ControlsLayout(closer ?: wider).withoutEmptyRows()
    }

    /**
     * Adds a block in the first gap, which is large enough. A slider goes next to the other one.
     */
    fun added(id: String): ControlsLayout {
        if (get(id) != null) return this
        if (id != BRIGHTNESS && id != VOLUME)
            return ControlsLayout(blocks + blocks.firstGap(id, sizesOf(id).first()))
        val other = get(if (id == VOLUME) BRIGHTNESS else VOLUME)
        return other?.let { inserted(it.copy(id = id, x = it.right)) }
            ?: ControlsLayout(blocks + blocks.firstGap(id, BAR))
    }

    /** With one more block, for which the cards next to it become narrower, or null. */
    private fun inserted(block: ControlBlock): ControlsLayout? {
        if (block.right > COLUMNS) return null
        val aside = blocks.shifted(block.y until block.bottom, block.x, block.size.width)
        if (aside != null && aside.none { it.overlaps(block) })
            return ControlsLayout(aside + block).withoutEmptyRows()
        if (block.right < COLUMNS) return null
        val narrower =
            blocks.map {
                val width = it.size.width - block.size.width
                if (!it.overlaps(block)) it
                else if (!it.isFlexible || it.right != COLUMNS || width !in CARD_WIDTH) return null
                else it.copy(size = it.size.copy(width = width))
            }
        return ControlsLayout(narrower + block).withoutEmptyRows()
    }

    /** Closes the gaps and keeps the order of reading. */
    fun tidy(): ControlsLayout =
        ControlsLayout(
            inOrder().fold(emptyList()) { done, block ->
                val next = done.firstGap(block.id, block.size)
                // A card, which does not end like the tiles, goes on to the edge.
                val full = next.copy(size = next.size.copy(width = COLUMNS - next.x))
                val fits = done.none { it.overlaps(full) }
                done + if (next.isFlexible && next.right % CELL != 0 && fits) full else next
            }
        )

    /**
     * Moves what is right of [from] in these [rows] by some units. The cards at the end of the rows
     * become as much narrower or wider. Null if they cannot, or if something is in the way.
     */
    private fun List<ControlBlock>.shifted(
        rows: IntRange,
        from: Int,
        by: Int,
    ): List<ControlBlock>? {
        if (by == 0) return this
        fun ControlBlock.meets(other: ControlBlock) = y < other.bottom && other.y < bottom
        val aside = filter { it.x >= from && it.y <= rows.last && it.bottom > rows.first }
        if (aside.isEmpty()) return null
        val moved =
            aside.map { block ->
                if (aside.any { it.x >= block.right && it.meets(block) })
                    return@map block.copy(x = block.x + by)
                val width = block.size.width - by
                if (!block.isFlexible || width !in CARD_WIDTH) return null
                block.copy(x = block.x + by, size = block.size.copy(width = width))
            }
        val rest = this - aside.toSet()
        if (moved.any { block -> rest.any { it.overlaps(block) } }) return null
        return rest + moved
    }

    private val ControlBlock.isFlexible
        get() = id == LINKS || id == MEDIA

    private val ControlBlock.isSlider
        get() = id == BRIGHTNESS || id == VOLUME

    /**
     * The same blocks side by side, for a wide and low screen: the large ones in the left half, the
     * tiles in the right one. Tiles go to the left only where that keeps the grid lower.
     */
    fun wide(): ControlsLayout {
        val (large, tiles) = inOrder().partition { it.id in SPECIAL }
        val left =
            large.fold(emptyList<ControlBlock>()) { done, block ->
                done + done.firstGap(block.id, block.size)
            }
        val all =
            tiles.fold(left) { done, tile ->
                val right = done.firstGap(tile.id, tile.size, from = COLUMNS)
                val other = done.firstGap(tile.id, tile.size)
                done + if (other.bottom < right.bottom && other.y >= left.rows()) other else right
            }
        return ControlsLayout(all, 2 * COLUMNS)
    }

    private fun List<ControlBlock>.rows() = maxOfOrNull { it.bottom } ?: 0

    /**
     * Brings the blocks in line with the tiles of the user, which can change in other places too. A
     * tile in [inLinks] is part of the card with the connections, and needs no block while that is
     * there.
     */
    fun withTiles(tiles: List<String>, inLinks: Set<String>): ControlsLayout {
        val hasLinks = get(LINKS) != null
        val kept = blocks.filter { it.id in SPECIAL || it.id in tiles }
        val start = if (kept.size == blocks.size) this else ControlsLayout(kept).withoutEmptyRows()
        return tiles
            .filter { !hasLinks || it !in inLinks }
            .fold(start) { layout, tile -> layout.added(tile) }
    }

    private fun placed(target: ControlBlock): ControlsLayout {
        val done = mutableListOf(target)
        for (block in inOrder()) {
            if (block.id == target.id) continue
            var next = block
            while (done.any { it.overlaps(next) }) next = next.copy(y = next.y + 1)
            done += next
        }
        return ControlsLayout(done).withoutEmptyRows()
    }

    private fun inOrder() = blocks.sortedWith(compareBy({ it.y }, { it.x }))

    private fun withoutEmptyRows(): ControlsLayout {
        val used = (0 until rows).filter { y -> blocks.any { y >= it.y && y < it.bottom } }
        if (used.size == rows) return this
        return ControlsLayout(blocks.map { it.copy(y = used.indexOf(it.y)) })
    }

    private fun List<ControlBlock>.firstGap(
        id: String,
        size: ControlSize,
        from: Int = 0,
    ): ControlBlock {
        var y = 0
        while (true) {
            for (x in from..from + COLUMNS - size.width) {
                val block = ControlBlock(id, x, y, size)
                if (none { it.overlaps(block) }) return block
            }
            y++
        }
    }

    companion object {
        /** A tile in units. */
        const val CELL = 3
        const val COLUMNS = 4 * CELL
        const val BRIGHTNESS = "@brightness"
        const val VOLUME = "@volume"
        const val LINKS = "@links"
        const val MEDIA = "@media"
        val SPECIAL = listOf(BRIGHTNESS, VOLUME, LINKS, MEDIA)

        /** Slim, long, broad and square. No block but a tile is as small as one. */
        private val SLIDER =
            listOf(
                ControlSize(2, 9),
                ControlSize(2, 6),
                ControlSize(2, 12),
                ControlSize(3, 6),
                ControlSize(3, 9),
                ControlSize(6, 6),
                ControlSize(6, 3),
                ControlSize(6, 2),
                ControlSize(12, 2),
                ControlSize(12, 3),
            )
        private val BAR = ControlSize(12, 2)
        private val CARD =
            listOf(
                ControlSize(8, 6),
                ControlSize(6, 6),
                ControlSize(6, 3),
                ControlSize(8, 3),
                ControlSize(12, 3),
                ControlSize(12, 6),
                ControlSize(6, 9),
            )
        private val PLAYER =
            listOf(
                ControlSize(8, 3),
                ControlSize(6, 3),
                ControlSize(12, 3),
                ControlSize(12, 6),
                ControlSize(8, 6),
                ControlSize(6, 6),
                ControlSize(6, 9),
            )
        private val CARD_WIDTH = 2 * CELL..COLUMNS
        private val TILE = listOf(ControlSize(CELL, CELL), ControlSize(2 * CELL, CELL))

        /** The sizes of a block, with that of a new one first. */
        fun sizesOf(id: String): List<ControlSize> =
            when (id) {
                BRIGHTNESS,
                VOLUME -> SLIDER
                LINKS -> CARD
                MEDIA -> PLAYER
                else -> TILE
            }

        /** The slim sliders on the left, and next to them the connections above the player. */
        val START =
            ControlsLayout(
                listOf(
                    ControlBlock(BRIGHTNESS, 0, 0, ControlSize(2, 9)),
                    ControlBlock(VOLUME, 2, 0, ControlSize(2, 9)),
                    ControlBlock(LINKS, 4, 0, ControlSize(8, 6)),
                    ControlBlock(MEDIA, 4, 6, ControlSize(8, 3)),
                )
            )
    }
}
