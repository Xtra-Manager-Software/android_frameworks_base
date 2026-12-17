/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.notifications

import kotlin.math.roundToInt

/**
 * Where the notifications of one app are, in pixels. Closed they lie on top of each other, with the
 * newest in front. Open each is a card below the [header].
 *
 * @param gap the space between two open cards
 * @param edge how much of a card is seen below the one in front of it
 */
class NotificationStack(private val header: Int, private val gap: Int, private val edge: Int) {
    /** The height of a closed stack of [count] cards, whose first one is as high as [front]. */
    fun closedHeight(front: Int, count: Int): Int = front + edge * edges(count)

    fun openHeight(heights: IntArray): Int =
        header + heights.sum() + gap * (heights.size - 1).coerceAtLeast(0)

    /** The top of every card, if the stack is open by this part. */
    fun tops(heights: IntArray, opened: Float): IntArray {
        var top = header
        return IntArray(heights.size) { index ->
            val closed = edge * index.coerceAtMost(EDGES)
            val place = closed + (top - closed) * opened
            top += heights[index] + gap
            place.roundToInt()
        }
    }

    /** By which part a stack with this [height] is open. */
    fun opened(height: Int, closed: Int, open: Int): Float =
        if (open <= closed) 1f else ((height - closed) / (open - closed).toFloat()).coerceIn(0f, 1f)

    companion object {
        private const val EDGES = 2

        /** How many cards are seen behind the first of [count]. */
        @JvmStatic fun edges(count: Int): Int = (count - 1).coerceIn(0, EDGES)
    }
}
