/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.shade

import com.android.compose.animation.scene.ObservableTransitionState
import com.android.systemui.scene.shared.model.Overlays
import com.android.systemui.utils.coroutines.flow.flatMapLatestConflated
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/** The way sideways between the notifications and the quick settings. */
object PanelSlide {
    fun isSliding(state: ObservableTransitionState): Boolean =
        state.isTransitioningBetween(Overlays.NotificationsShade, Overlays.QuickSettingsShade)

    /** How much of the notifications has left the screen, from 0 to 1. */
    fun notificationsAway(state: Flow<ObservableTransitionState>): Flow<Float> =
        state
            .flatMapLatestConflated {
                when {
                    it !is ObservableTransitionState.Transition || !isSliding(it) -> flowOf(0f)
                    it.toContent == Overlays.QuickSettingsShade -> it.progress
                    else -> it.progress.map { progress -> 1f - progress }
                }
            }
            .distinctUntilChanged()
}
