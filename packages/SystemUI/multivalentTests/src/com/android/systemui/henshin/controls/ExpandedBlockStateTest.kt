/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.controls

import org.junit.Assert.assertEquals
import org.junit.Test

class ExpandedBlockStateTest {
    @Test
    fun open_thenOpened_movesTheSameBlockThroughOpeningToOpen() {
        val opening = ExpandedBlockState.Closed.open("media")

        assertEquals(ExpandedBlockState.Opening("media"), opening)
        assertEquals(ExpandedBlockState.Open("media"), opening.opened("media"))
    }

    @Test
    fun openingAgain_doesNotReplaceTheActiveBlock() {
        val opening = ExpandedBlockState.Closed.open("media")

        assertEquals(opening, opening.open("wifi"))
        assertEquals(opening, opening.open("media"))
    }

    @Test
    fun staleOpenCompletion_doesNotOpenAnotherBlock() {
        val opening = ExpandedBlockState.Closed.open("media")

        assertEquals(opening, opening.opened("wifi"))
    }

    @Test
    fun close_thenClosed_returnsToClosedOnlyForTheActiveBlock() {
        val closing = ExpandedBlockState.Closed.open("brightness").opened("brightness").close()

        assertEquals(ExpandedBlockState.Closing("brightness"), closing)
        assertEquals(closing, closing.closed("volume"))
        assertEquals(ExpandedBlockState.Closed, closing.closed("brightness"))
    }

    @Test
    fun cancel_fromAnyTransition_clearsTheActiveBlock() {
        assertEquals(ExpandedBlockState.Closed, ExpandedBlockState.Closed.open("wifi").cancel())
        assertEquals(
            ExpandedBlockState.Closed,
            ExpandedBlockState.Closed.open("wifi").opened("wifi").cancel(),
        )
        assertEquals(ExpandedBlockState.Closed, ExpandedBlockState.Closed.cancel())
    }
}
