/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.controls

import kotlin.math.abs

/**
 * The width and height of a block in units. The button of a tile has [ControlsLayout.CELL] each,
 * and a small one has its name in one more unit below.
 */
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

    val isTile
        get() = id !in ControlsLayout.SPECIAL

    /** A small tile has its name in the last unit. */
    val hasName
        get() = isTile && size.height > ControlsLayout.CELL

    fun overlaps(other: ControlBlock) =
        x < other.right && other.x < right && y < other.bottom && other.y < bottom
}

/**
 * The free grid of the control center. Blocks never overlap. After a change each of them is as far
 * up as it can be, so that cells stay empty only where nothing is below them. Every change returns
 * a new layout.
 *
 * The units are finer than the tiles, so that a slim slider takes no more room than it shows. The
 * cards next to it take the rest, and all gaps stay the same.
 */
data class ControlsLayout(val blocks: List<ControlBlock>, val columns: Int = COLUMNS) {
    val rows: Int = blocks.maxOfOrNull { it.bottom } ?: 0

    /** The specs of the tiles, from the first to the last. */
    val tiles: List<String>
        get() = inOrder().filter { it.isTile }.map { it.id }

    operator fun get(id: String): ControlBlock? = blocks.firstOrNull { it.id == id }

    /** Puts [id] at a place, for moves without a finger. */
    fun moved(id: String, x: Int, y: Int): ControlsLayout =
        get(id)?.let { dropped(it, x.toFloat(), y.toFloat()) } ?: this

    /**
     * Puts [block] near a place between the cells, also if it was on another page before. A block
     * of the same size there changes places with it. A slider slips in between the others. Anything
     * else makes way downwards, or upwards if the block would come back to its place otherwise.
     */
    fun dropped(block: ControlBlock, x: Float, y: Float): ControlsLayout {
        if (block.isSlider) {
            val rest = removed(block.id)
            val target = rest.snapped(block, x, y)
            return (rest.inserted(target) ?: rest.placed(target)).compacted()
        }
        val old = get(block.id)
        val other =
            blocks
                .filter { it.id != block.id && it.size == block.size }
                .firstOrNull {
                    abs(it.x - x) < block.size.width / 2f && abs(it.y - y) < block.size.height / 2f
                }
        if (old != null && other != null)
            return ControlsLayout(
                    blocks.map {
                        when (it.id) {
                            old.id -> old.copy(x = other.x, y = other.y)
                            other.id -> it.copy(x = old.x, y = old.y)
                            else -> it
                        }
                    }
                )
                .compacted()
        val others = ControlsLayout(blocks.filter { it.id != block.id })
        val target = others.snapped(block, x, y)
        if (target == old) return compacted()
        val next = others.placed(target).compacted()
        if (old == null || next[block.id] != old) return next
        val rest = others.compacted()
        return rest.placed(rest.snapped(block, x, y)).compacted()
    }

    /** The others, as close together as they can be. */
    fun without(id: String): ControlsLayout =
        ControlsLayout(blocks.filter { it.id != id }, columns).compacted()

    /** [block] at the next place, where it leaves no sliver between itself and the others. */
    private fun snapped(block: ControlBlock, x: Float, y: Float): ControlBlock {
        val tops = blocks.flatMap { listOf(it.y, it.bottom) } + 0
        val top =
            tops
                .filter { blocks.hasLineFor(block.copy(y = it)) }
                .ifEmpty { tops }
                .minBy { abs(it - y) }
        val last = COLUMNS - block.size.width
        val beside = blocks.filter { it.y < top + block.size.height && it.bottom > top }
        val places =
            (0..last step CELL) +
                last +
                beside.flatMap { listOf(it.x, it.right, it.x - block.size.width) }
        return block.copy(x = places.filter { it in 0..last }.minBy { abs(it - x) }, y = top)
    }

    /**
     * Every block goes up until it meets another one. Tiles in one line stay in line, except those
     * which have room in a line above.
     */
    fun compacted(): ControlsLayout {
        val done = mutableListOf<ControlBlock>()
        for (line in inOrder().groupBy { it.y }.values) {
            val (tiles, large) = line.partition { it.isTile }
            if (tiles.isNotEmpty()) {
                var mates = tiles.raised(done, done)
                for (id in tiles.map { it.id }) {
                    val tile = mates.first { it.id == id }
                    val rest = mates - tile
                    val higher = listOf(tile).raised(done, done + rest).single()
                    val beside = if (higher == tile) tile.besideLine(done) else null
                    // A small tile in a line of wide ones is higher, so that the rest goes down.
                    mates =
                        if (beside == null || rest.isEmpty()) rest + higher
                        else rest.raised(done + beside, done + beside) + beside
                }
                done += mates
            }
            for (block in large) done += listOf(block).raised(done, done)
        }
        return ControlsLayout(done, columns).withoutEmptyRows()
    }

    /**
     * Together as far up as nothing of [others] is in the way, and in line with those in [lines].
     * If they cannot stay either, they go down.
     */
    private fun List<ControlBlock>.raised(
        others: List<ControlBlock>,
        lines: List<ControlBlock>,
    ): List<ControlBlock> {
        fun at(y: Int) = map { it.copy(y = y) }
        fun isFree(y: Int) = at(y).none { new -> others.any { it.overlaps(new) } }
        fun isInLine(y: Int) = at(y).all { lines.hasLineFor(it) }
        val now = first().y
        val best =
            (now downTo 0).takeWhile(::isFree).lastOrNull(::isInLine)
                ?: generateSequence(now + 1) { it + 1 }.first { isFree(it) && isInLine(it) }
        return at(best)
    }

    /** In the line of tiles right above, if there is room in it. */
    private fun ControlBlock.besideLine(done: List<ControlBlock>): ControlBlock? =
        (y - 1 downTo 0)
            .map { copy(y = it) }
            .takeWhile { new -> done.none { it.overlaps(new) } }
            .firstOrNull { new ->
                new.bottom in y..<y + CELL && done.any { it.isTile && it.y == new.y }
            }
            ?.takeIf { done.hasLineFor(it) }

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
                .compacted()
        }
        val others = blocks.filter { it.id != id }
        val wider = size.width - block.size.width
        val aside = others.shifted(block.y until block.bottom, block.right, wider)
        val next =
            when {
                aside != null -> ControlsLayout(aside + block).placed(target)
                block.isSlider -> removed(id).placed(target)
                else -> placed(target)
            }
        return next.compacted()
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
        return ControlsLayout(closer ?: wider).compacted()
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

    /** The places with room for a button, in line with the blocks beside them. */
    val empties: List<Pair<Int, Int>>
        get() {
            val tops = blocks.map { it.y }.toSet()
            fun isEmpty(x: Int, y: Int): Boolean {
                val place = ControlBlock("", x, y, ControlSize(CELL, CELL))
                return place.bottom <= rows && blocks.none { it.overlaps(place) }
            }
            return (0 until columns step CELL).flatMap { x ->
                val found = mutableListOf<Pair<Int, Int>>()
                var y = 0
                while (y < rows) {
                    if (isEmpty(x, y)) {
                        y = (y..y + CELL).firstOrNull { it in tops && isEmpty(x, it) } ?: y
                        found += x to y
                        y += CELL
                    }
                    y++
                }
                found
            }
        }

    /** Whether a tile is either in one line with another tile, or wholly above or below it. */
    private fun List<ControlBlock>.hasLineFor(block: ControlBlock) =
        !block.isTile ||
            none {
                it.isTile &&
                    it.id != block.id &&
                    it.y != block.y &&
                    it.y < block.bottom &&
                    block.y < it.bottom
            }

    private val ControlBlock.isFlexible
        get() = id == LINKS || id == MEDIA

    private val ControlBlock.isSlider
        get() = id == BRIGHTNESS || id == VOLUME

    private val ControlBlock.isStanding
        get() = isSlider && size.height > size.width

    /** Without the large blocks, where those are seen already. */
    fun onlyTiles(): ControlsLayout =
        ControlsLayout(blocks.filter { it.id !in SPECIAL }, columns).tidy()

    /**
     * The same blocks side by side, for a wide and low screen: the large ones in the [left] units,
     * the tiles without their names right of them. Tiles go to the left only where that keeps the
     * grid lower.
     */
    fun wide(left: Int = COLUMNS): ControlsLayout {
        val (large, tiles) = inOrder().partition { it.id in SPECIAL }
        val free =
            large.fold(emptyList<ControlBlock>()) { done, block ->
                // A slider that stands is slim and as long as three tiles, so that it has room.
                val size = if (block.isStanding) SLIM else block.size
                done + done.firstGap(block.id, size, width = left)
            }
        val placed = if (free.rows() > SLIM.height) large.inThreeLines(left) ?: free else free
        val all =
            tiles.fold(placed.filled(left)) { done, tile ->
                val size = tile.size.copy(height = CELL)
                val right = done.firstGap(tile.id, size, from = left)
                val other = done.firstGap(tile.id, size, width = left)
                done + if (other.bottom < right.bottom && other.y >= placed.rows()) other else right
            }
        return ControlsLayout(all, left + COLUMNS)
    }

    /**
     * The sliders that stand on the side where the user has them, and the cards above each other in
     * the rest. Null if something else is there.
     */
    private fun List<ControlBlock>.inThreeLines(width: Int): List<ControlBlock>? {
        val (sliders, cards) = partition { it.isStanding }
        if (sliders.isEmpty() || cards.isEmpty() || !cards.all { it.isFlexible }) return null
        val isLeft = sliders.minOf { it.x } <= cards.minOf { it.x }
        val rest = width - sliders.size * SLIM.width
        val standing =
            sliders.mapIndexed { i, it ->
                it.copy(x = i * SLIM.width + if (isLeft) 0 else rest, y = 0, size = SLIM)
            }
        var y = 0
        return standing +
            cards.map {
                val height =
                    if (cards.size == 1) SLIM.height else if (it.id == LINKS) 2 * CELL else CELL
                val x = if (isLeft) width - rest else 0
                it.copy(x = x, y = y, size = ControlSize(rest, height)).also { y += height }
            }
    }

    /** The cards take the room, which is free right of them and below them. */
    private fun List<ControlBlock>.filled(width: Int): List<ControlBlock> {
        val height = rows()
        return indices.fold(this) { done, i ->
            val card = done[i]
            if (!card.isFlexible) return@fold done
            fun grown(size: ControlSize) =
                card.copy(size = size).takeIf { new ->
                    done.none { it.id != card.id && it.overlaps(new) }
                }
            val next =
                done.filter { it.x >= card.right && it.y < card.bottom && card.y < it.bottom }
            val right = next.minOfOrNull { it.x } ?: width
            val broad = grown(card.size.copy(width = right - card.x)) ?: card
            val full = broad.copy(size = broad.size.copy(height = height - card.y))
            val isFree = done.none { it.id != card.id && it.overlaps(full) }
            done.map { if (it.id == card.id) (if (isFree) full else broad) else it }
        }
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
        val lines = inOrder().filter { it.id != target.id }.groupBy { it.y }
        for ((y, line) in lines) {
            fun pushed(block: ControlBlock): Int {
                var next = block
                while (done.any { it.overlaps(next) }) next = next.copy(y = next.y + 1)
                return next.y - y
            }
            // The whole line of tiles gives way for a part of a line, so that it stays one.
            val least =
                if (y == target.y) 0
                else
                    line.filter { it.isTile }.map(::pushed).filter { it in 1..CELL }.maxOrNull()
                        ?: 0
            for (block in line.sortedBy(::pushed)) {
                var next = if (block.isTile) block.copy(y = y + least) else block
                while (
                    done.any { it.overlaps(next) } || (next.y != y && !done.hasLineFor(next))
                ) next = next.copy(y = next.y + 1)
                done += next
            }
        }
        return ControlsLayout(done).withoutEmptyRows()
    }

    /**
     * Makes room for the names, which the tiles did not have below them before. Blocks next to such
     * lines of tiles become as much longer, and end with the buttons.
     */
    fun withNames(): ControlsLayout {
        val old = ControlSize(CELL, CELL)
        val ends = blocks.filter { it.isTile && it.size == old }.map { it.bottom }.toSet()
        if (ends.isEmpty()) return this
        fun new(y: Int) = y + ends.count { it <= y }
        return ControlsLayout(
                blocks.map { block ->
                    val y = new(block.y)
                    val last = if (block.bottom in ends) 1 else 0
                    val most = new(block.bottom) - y - last
                    val height =
                        when {
                            block.isTile -> if (block.size == old) CELL + 1 else block.size.height
                            block.size.height == most -> most
                            else ->
                                sizesOf(block.id)
                                    .map { it.height }
                                    .filter { it in block.size.height..most }
                                    .maxOrNull() ?: block.size.height
                        }
                    block.copy(y = y, size = block.size.copy(height = height))
                }
            )
            .withoutEmptyRows()
    }

    private fun inOrder() = blocks.sortedWith(compareBy({ it.y }, { it.x }))

    private fun withoutEmptyRows(): ControlsLayout {
        val used = (0 until rows).filter { y -> blocks.any { y >= it.y && y < it.bottom } }
        if (used.size == rows) return this
        return copy(blocks = blocks.map { it.copy(y = used.indexOf(it.y)) })
    }

    private fun List<ControlBlock>.firstGap(
        id: String,
        size: ControlSize,
        from: Int = 0,
        width: Int = COLUMNS,
    ): ControlBlock {
        var y = 0
        while (true) {
            if (hasLineFor(ControlBlock(id, from, y, size))) {
                for (x in from..from + width - size.width) {
                    val block = ControlBlock(id, x, y, size)
                    if (none { it.overlaps(block) }) return block
                }
            }
            y++
        }
    }

    companion object {
        /** The button of a tile in units. */
        const val CELL = 3
        const val COLUMNS = 4 * CELL
        const val BRIGHTNESS = "@brightness"
        const val VOLUME = "@volume"
        const val LINKS = "@links"
        const val MEDIA = "@media"
        val SPECIAL = listOf(BRIGHTNESS, VOLUME, LINKS, MEDIA)

        /**
         * Slim, long, broad and square. No block but a tile is as small as one. Those of 7 and 11
         * units end with the buttons of two and three lines of tiles.
         */
        private val SLIDER =
            listOf(
                ControlSize(2, 9),
                ControlSize(2, 7),
                ControlSize(2, 11),
                ControlSize(3, 7),
                ControlSize(3, 9),
                ControlSize(3, 11),
                ControlSize(6, 7),
                ControlSize(6, 3),
                ControlSize(6, 2),
                ControlSize(12, 2),
                ControlSize(12, 3),
            )
        private val BAR = ControlSize(12, 2)
        private val SLIM = ControlSize(2, 3 * CELL)
        private val CARD =
            listOf(
                ControlSize(8, 6),
                ControlSize(6, 6),
                ControlSize(6, 7),
                ControlSize(6, 3),
                ControlSize(8, 3),
                ControlSize(12, 3),
                ControlSize(12, 6),
                ControlSize(6, 9),
                ControlSize(6, 11),
            )
        private val PLAYER =
            listOf(
                ControlSize(8, 3),
                ControlSize(6, 3),
                ControlSize(12, 3),
                ControlSize(12, 6),
                ControlSize(8, 6),
                ControlSize(6, 6),
                ControlSize(6, 7),
                ControlSize(6, 9),
                ControlSize(6, 11),
            )
        private val CARD_WIDTH = 2 * CELL..COLUMNS
        private val TILE = listOf(ControlSize(CELL, CELL + 1), ControlSize(2 * CELL, CELL))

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

        /** For a list, which is as wide as the notifications. */
        val LIST =
            ControlsLayout(
                listOf(
                    ControlBlock(LINKS, 0, 0, ControlSize(6, 6)),
                    ControlBlock(MEDIA, 6, 0, ControlSize(6, 6)),
                    ControlBlock(BRIGHTNESS, 0, 6, ControlSize(12, 2)),
                    ControlBlock(VOLUME, 0, 8, ControlSize(12, 2)),
                )
            )
    }
}
