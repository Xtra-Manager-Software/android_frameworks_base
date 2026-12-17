/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.controls

/** The width and height of a block in cells. */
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
 */
data class ControlsLayout(val blocks: List<ControlBlock>, val columns: Int = COLUMNS) {
    val rows: Int = blocks.maxOfOrNull { it.bottom } ?: 0

    operator fun get(id: String): ControlBlock? = blocks.firstOrNull { it.id == id }

    /** Puts [id] at a cell. Whatever is there makes way downwards, and so does what is below it. */
    fun moved(id: String, x: Int, y: Int): ControlsLayout {
        val block = get(id) ?: return this
        return placed(
            block.copy(x = x.coerceIn(0, COLUMNS - block.size.width), y = y.coerceIn(0, rows))
        )
    }

    fun resized(id: String, size: ControlSize): ControlsLayout {
        val block = get(id) ?: return this
        return placed(block.copy(x = block.x.coerceAtMost(COLUMNS - size.width), size = size))
    }

    fun removed(id: String) = ControlsLayout(blocks.filter { it.id != id }).withoutEmptyRows()

    /** Adds a block in the first gap, which is large enough. */
    fun added(id: String, size: ControlSize = sizesOf(id).first()): ControlsLayout =
        if (get(id) != null) this else ControlsLayout(blocks + blocks.firstGap(id, size))

    /** Closes the gaps and keeps the order of reading. */
    fun tidy(): ControlsLayout =
        ControlsLayout(
            inOrder().fold(emptyList()) { done, block ->
                done + done.firstGap(block.id, block.size)
            }
        )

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
        const val COLUMNS = 4
        const val BRIGHTNESS = "@brightness"
        const val VOLUME = "@volume"
        const val LINKS = "@links"
        const val MEDIA = "@media"
        val SPECIAL = listOf(BRIGHTNESS, VOLUME, LINKS, MEDIA)

        private val SLIDER =
            listOf(ControlSize(1, 2), ControlSize(1, 3), ControlSize(2, 1), ControlSize(4, 1))
        private val CARD = listOf(ControlSize(2, 2), ControlSize(4, 1))
        private val PLAYER = listOf(ControlSize(4, 1), ControlSize(2, 2), ControlSize(4, 2))
        private val TILE = listOf(ControlSize(1, 1), ControlSize(2, 1))

        /** The sizes of a block, with that of a new one first. */
        fun sizesOf(id: String): List<ControlSize> =
            when (id) {
                BRIGHTNESS,
                VOLUME -> SLIDER
                LINKS -> CARD
                MEDIA -> PLAYER
                else -> TILE
            }

        /** The sliders on the left, the connections on the right, and the player below them. */
        val START =
            ControlsLayout(
                listOf(
                    ControlBlock(BRIGHTNESS, 0, 0, ControlSize(1, 2)),
                    ControlBlock(VOLUME, 1, 0, ControlSize(1, 2)),
                    ControlBlock(LINKS, 2, 0, ControlSize(2, 2)),
                    ControlBlock(MEDIA, 0, 2, ControlSize(4, 1)),
                )
            )
    }
}
