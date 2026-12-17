/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.shade

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import com.android.compose.animation.scene.ContentKey
import com.android.compose.animation.scene.ContentScope
import com.android.compose.animation.scene.FixedDistance
import com.android.compose.animation.scene.ObservableTransitionState
import com.android.compose.animation.scene.content.state.TransitionState
import com.android.systemui.scene.shared.model.Overlays
import com.android.systemui.scene.shared.model.Scenes
import com.android.systemui.utils.coroutines.flow.flatMapLatestConflated
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * The way down of a panel. Its parts are not uncovered like a blind, but come out of the status bar
 * with the finger: the upper ones first, and the lower ones the farther.
 */
object PanelPull {
    /** The way of the finger, after which a panel is open. */
    val DISTANCE = FixedDistance(300.dp)

    /** How far the first card comes, if it is not that close to the top anyway. */
    val CARDS = 72.dp

    /** [CARDS] in pixels. */
    @JvmStatic
    fun cardsWay(context: Context): Float = CARDS.value * context.resources.displayMetrics.density

    /** How far the notifications are open, or 1 while they move in another way. */
    fun notifications(state: Flow<ObservableTransitionState>): Flow<Float> =
        state
            .flatMapLatestConflated {
                when {
                    it !is ObservableTransitionState.Transition -> flowOf(1f)
                    PanelSlide.isSliding(it) -> flowOf(1f)
                    it.toContent == Overlays.NotificationsShade -> it.progress
                    it.fromContent == Overlays.NotificationsShade ->
                        it.progress.map { progress -> 1f - progress }
                    it.isTransitioning(Scenes.Gone, Scenes.Shade) -> it.progress
                    it.isTransitioning(Scenes.Shade, Scenes.Gone) ->
                        it.progress.map { progress -> 1f - progress }
                    else -> flowOf(1f)
                }
            }
            .distinctUntilChanged()

    /** How much is to be seen of the notifications, while all controls of the one panel come. */
    fun notificationsAlpha(state: Flow<ObservableTransitionState>): Flow<Float> =
        state
            .flatMapLatestConflated {
                when {
                    it !is ObservableTransitionState.Transition -> flowOf(1f)
                    it.isTransitioning(Scenes.Shade, Scenes.QuickSettings) ->
                        it.progress.map { progress -> 1f - progress / AWAY }
                    it.isTransitioning(Scenes.QuickSettings, Scenes.Shade) ->
                        it.progress.map { progress -> 1f - (1f - progress) / AWAY }
                    else -> flowOf(1f)
                }
            }
            .map { it.coerceIn(0f, 1f) }
            .distinctUntilChanged()

    /** The part of the second pull, after which nothing is left of the first. */
    const val AWAY = .45f

    /** The part of the pull, in which something [at] this part of the panel comes out. */
    fun part(pull: Float, at: Float): Float {
        if (pull >= 1f) return pull
        val start = .30f * at.coerceIn(0f, 1f)
        return ((pull - start) / (1f - start)).coerceAtLeast(0f)
    }
}

/** How far the panel [content] is open. To be read while drawing. */
@Composable
fun ContentScope.rememberPanelPull(content: ContentKey): () -> Float =
    remember(layoutState, content) {
        {
            val state = layoutState.transitionState
            val isPull =
                state is TransitionState.Transition &&
                    state.isTransitioningFromOrTo(content) &&
                    !state.isTransitioningBetween(
                        Overlays.NotificationsShade,
                        Overlays.QuickSettingsShade,
                    ) &&
                    !state.isTransitioningBetween(Scenes.Shade, Scenes.QuickSettings)
            if (isPull) (state as TransitionState.Transition).progressTo(content) else 1f
        }
    }

/** How much is to be seen of the player before the second pull, see [PanelPull.AWAY]. */
@Composable
fun ContentScope.rememberPlayerAlpha(): () -> Float =
    remember(layoutState) {
        {
            val state = layoutState.transitionState
            val isSecond =
                state is TransitionState.Transition &&
                    state.isTransitioningBetween(Scenes.Shade, Scenes.QuickSettings)
            val away =
                if (isSecond) {
                    (state as TransitionState.Transition).progressTo(Scenes.QuickSettings)
                } else {
                    0f
                }
            (1f - away / PanelPull.AWAY).coerceIn(0f, 1f)
        }
    }
