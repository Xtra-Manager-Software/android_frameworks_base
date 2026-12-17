/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.notifications

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationStackTest {
    private val stack = NotificationStack(header = 50, gap = 10, edge = 8)

    @Test
    fun closed_showsTheEdgesOfAtMostTwoCards() {
        assertEquals(100, stack.closedHeight(front = 100, count = 1))
        assertEquals(108, stack.closedHeight(front = 100, count = 2))
        assertEquals(116, stack.closedHeight(front = 100, count = 3))
        assertEquals(116, stack.closedHeight(front = 100, count = 9))
    }

    @Test
    fun open_putsEveryCardBelowTheHeader() {
        val heights = intArrayOf(100, 60, 80)
        assertArrayEquals(intArrayOf(50, 160, 230), stack.tops(heights, opened = 1f))
        assertEquals(310, stack.openHeight(heights))
    }

    @Test
    fun closed_keepsTheCardsBehindTheFirst() {
        val heights = intArrayOf(100, 60, 80, 70)
        assertArrayEquals(intArrayOf(0, 8, 16, 16), stack.tops(heights, opened = 0f))
    }

    @Test
    fun halfOpen_isHalfway() {
        val heights = intArrayOf(100, 60)
        assertArrayEquals(intArrayOf(25, 84), stack.tops(heights, opened = .5f))
    }

    @Test
    fun opened_followsTheHeight() {
        assertEquals(0f, stack.opened(height = 100, closed = 108, open = 308), 0f)
        assertEquals(.5f, stack.opened(height = 208, closed = 108, open = 308), 0f)
        assertEquals(1f, stack.opened(height = 400, closed = 108, open = 308), 0f)
    }

    @Test
    fun opened_isOpenIfThereIsNothingToOpen() {
        assertEquals(1f, stack.opened(height = 100, closed = 100, open = 100), 0f)
    }
}
