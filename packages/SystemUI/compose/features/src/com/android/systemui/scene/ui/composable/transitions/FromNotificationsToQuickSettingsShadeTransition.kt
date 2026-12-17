/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.scene.ui.composable.transitions

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import com.android.compose.animation.scene.Edge
import com.android.compose.animation.scene.TransitionBuilder
import com.android.systemui.notifications.ui.composable.NotificationsShade
import com.android.systemui.qs.ui.composable.QuickSettingsShade

/**
 * The two panels lie side by side and follow the finger. The notifications themselves are a view of
 * their own, see [com.android.systemui.henshin.shade.PanelSlide].
 */
fun TransitionBuilder.notificationsToQuickSettingsShadeTransition() {
    spec = spring(Spring.DampingRatioNoBouncy, 600f)
    translate(NotificationsShade.Elements.Panel, Edge.Start)
    translate(NotificationsShade.Elements.HenshinPanel, Edge.Start)
    translate(NotificationsShade.Elements.Clock, Edge.Start)
    translate(NotificationsShade.Elements.Dock, Edge.Start)
    translate(NotificationsShade.Elements.Empty, Edge.Start)
    translate(QuickSettingsShade.Elements.Panel, Edge.End)
    translate(QuickSettingsShade.Elements.HenshinPanel, Edge.End)
}
