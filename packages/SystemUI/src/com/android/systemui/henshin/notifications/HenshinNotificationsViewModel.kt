/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.notifications

import com.android.internal.logging.MetricsLogger
import com.android.internal.logging.nano.MetricsProto.MetricsEvent
import com.android.systemui.animation.Expandable
import com.android.systemui.lifecycle.HydratedActivatable
import com.android.systemui.media.controls.domain.pipeline.interactor.MediaCarouselInteractor
import com.android.systemui.plugins.ActivityStarter
import com.android.systemui.statusbar.domain.interactor.RemoteInputInteractor
import com.android.systemui.statusbar.notification.NotificationActivityStarter.SettingsIntent
import com.android.systemui.statusbar.notification.domain.interactor.ActiveNotificationsInteractor
import com.android.systemui.statusbar.notification.emptyshade.ui.viewmodel.EmptyShadeViewModel
import com.android.systemui.statusbar.notification.stack.NotificationStackScrollLayout
import com.android.systemui.statusbar.notification.stack.ui.view.NotificationScrollView
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.combine

/** What is around the notifications of HenshinOS: the buttons below them, and the empty panel. */
class HenshinNotificationsViewModel
@AssistedInject
constructor(
    notifications: ActiveNotificationsInteractor,
    media: MediaCarouselInteractor,
    remoteInput: RemoteInputInteractor,
    emptyShade: EmptyShadeViewModel.Factory,
    private val activityStarter: ActivityStarter,
    private val metrics: MetricsLogger,
) : HydratedActivatable() {
    val canClear: Boolean by
        notifications.hasClearableNotifications.hydratedStateOf(initialValue = false)

    private val hasLasting: Boolean by
        notifications.hasNonClearableSilentNotifications.hydratedStateOf(initialValue = false)

    val isReplying: Boolean by remoteInput.isRemoteInputActive.hydratedStateOf(initialValue = false)

    val isEmpty: Boolean by
        combine(notifications.areAnyNotificationsPresent, media.hasActiveMedia) { any, hasMedia ->
                !any && !hasMedia
            }
            .hydratedStateOf(initialValue = false)

    /** Also says if a mode or the lock screen hides them. */
    val emptyText: String by emptyShade.create().plainText.hydratedStateOf(initialValue = "")

    fun clear(stack: NotificationScrollView) {
        metrics.action(MetricsEvent.ACTION_DISMISS_ALL_NOTES)
        (stack.asView() as? NotificationStackScrollLayout)?.clearAllNotifications(!hasLasting)
    }

    fun openHistory(button: Expandable) = open(SettingsIntent.forNotificationHistory(), button)

    fun openSettings(button: Expandable) = open(SettingsIntent.forNotificationSettings(), button)

    private fun open(target: SettingsIntent, button: Expandable) =
        activityStarter.postStartActivityDismissingKeyguard(
            target.targetIntent,
            0,
            button.activityTransitionController(),
        )

    @AssistedFactory
    interface Factory {
        fun create(): HenshinNotificationsViewModel
    }
}
