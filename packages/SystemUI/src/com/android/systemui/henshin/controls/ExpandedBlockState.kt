/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.controls

/** The single block, if any, that is being expanded by the Henshin overlay. */
sealed interface ExpandedBlockState {
    data object Closed : ExpandedBlockState

    data class Opening(val blockId: String) : ExpandedBlockState

    data class Open(val blockId: String) : ExpandedBlockState

    data class Closing(val blockId: String) : ExpandedBlockState

    /** Requests one block; additional requests are ignored until that transition is cancelled. */
    fun open(blockId: String): ExpandedBlockState =
        when (this) {
            Closed -> Opening(blockId)
            is Opening,
            is Open,
            is Closing -> this
        }

    /** Completes only the matching opening transition. */
    fun opened(blockId: String): ExpandedBlockState =
        if (this is Opening && this.blockId == blockId) Open(blockId) else this

    /** Begins closing the currently visible block. */
    fun close(): ExpandedBlockState =
        when (this) {
            Closed -> Closed
            is Opening -> Closing(blockId)
            is Open -> Closing(blockId)
            is Closing -> this
        }

    /** Completes only the matching closing transition. */
    fun closed(blockId: String): ExpandedBlockState =
        if (this is Closing && this.blockId == blockId) Closed else this

    /** Cancels any in-flight transition when the scene, display, or lock state changes. */
    fun cancel(): ExpandedBlockState = Closed
}
