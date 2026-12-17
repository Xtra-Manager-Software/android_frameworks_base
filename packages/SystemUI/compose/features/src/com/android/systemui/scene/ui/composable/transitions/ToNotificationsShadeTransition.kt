/*
 * Copyright (C) 2024 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.systemui.scene.ui.composable.transitions

import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import com.android.compose.animation.scene.TransitionBuilder
import com.android.compose.animation.scene.reveal.ContainerRevealHaptics
import com.android.compose.animation.scene.reveal.verticalContainerReveal
import com.android.mechanics.behavior.VerticalExpandContainerSpec
import com.android.systemui.henshin.glass.HenshinCards
import com.android.systemui.henshin.shade.PanelPull
import com.android.systemui.notifications.ui.composable.Notifications
import com.android.systemui.notifications.ui.composable.NotificationsShade
import com.android.systemui.plugins.keyguard.ui.composable.elements.LockscreenElementKeys
import com.android.systemui.qs.ui.composable.QuickSettingsShade
import com.android.systemui.scene.shared.model.Overlays
import com.android.systemui.shade.ui.composable.OverlayShade
import kotlin.time.Duration.Companion.milliseconds

fun TransitionBuilder.toNotificationsShadeTransition(
    durationScale: Double = 1.0,
    enableSharedElements: Boolean,
    shadeExpansionMotion: VerticalExpandContainerSpec,
    revealHaptics: ContainerRevealHaptics,
) {
    if (HenshinCards.isOn) {
        henshinPanelTransition()
        fractionRange(start = .12f, end = .7f) { fade(Notifications.Elements.StackPlaceholder) }
        return
    }
    spec = tween(durationMillis = (DefaultDuration * durationScale).inWholeMilliseconds.toInt())

    // Ensure the shared elements aren't clipped by the shade outline during the transition from
    // lockscreen.
    sharedElement(
        LockscreenElementKeys.Clock.Small,
        enabled = enableSharedElements,
        elevateInContent = Overlays.NotificationsShade,
    )
    sharedElement(
        LockscreenElementKeys.MediaCarousel,
        enabled = enableSharedElements,
        elevateInContent = Overlays.NotificationsShade,
    )
    sharedElement(Notifications.Elements.StackPlaceholder, enabled = enableSharedElements)
    sharedElement(
        Notifications.Elements.HeadsUpNotificationPlaceholder,
        enabled = enableSharedElements,
    )

    verticalContainerReveal(NotificationsShade.Elements.Panel, shadeExpansionMotion, revealHaptics)

    fractionRange(start = .16f, end = 0.8f) { fade(NotificationsShade.Elements.StatusBar) }
    fractionRange(start = .33f, end = 0.8f) { fade(Notifications.Elements.StackPlaceholder) }
    fractionRange(end = .5f) { fade(OverlayShade.Elements.Scrim) }
}

/** Only what cannot move by itself. See [PanelPull] for the rest. */
internal fun TransitionBuilder.henshinPanelTransition() {
    spec = spring(dampingRatio = .84f, stiffness = 300f)
    distance = PanelPull.DISTANCE
    sharedElement(LockscreenElementKeys.Clock.Small, enabled = false)
    sharedElement(LockscreenElementKeys.MediaCarousel, enabled = false)
    fractionRange(end = .75f) { fade(OverlayShade.Elements.Scrim) }
    fractionRange(end = .35f) {
        fade(NotificationsShade.Elements.HenshinPanel)
        fade(QuickSettingsShade.Elements.HenshinPanel)
        fade(NotificationsShade.Elements.StatusBar)
        fade(QuickSettingsShade.Elements.StatusBar)
    }
    fractionRange(start = .4f) { fade(NotificationsShade.Elements.Empty) }
}

private val DefaultDuration = 300.milliseconds
