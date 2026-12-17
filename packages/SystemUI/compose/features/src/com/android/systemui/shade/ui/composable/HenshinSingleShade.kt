/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.shade.ui.composable

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.android.compose.animation.scene.ContentScope
import com.android.compose.animation.scene.ElementKey
import com.android.compose.gesture.effect.rememberOffsetOverscrollEffect
import com.android.compose.lifecycle.LaunchedEffectWithLifecycle
import com.android.compose.modifiers.thenIf
import com.android.internal.jank.InteractionJankMonitor
import com.android.systemui.common.ui.compose.windowinsets.CutoutLocation
import com.android.systemui.common.ui.compose.windowinsets.LocalDisplayCutout
import com.android.systemui.henshin.controls.ControlsPanel
import com.android.systemui.henshin.controls.HenshinQuickControls
import com.android.systemui.henshin.controls.HenshinToolbar
import com.android.systemui.henshin.controls.henshinScrimColor
import com.android.systemui.henshin.controls.rememberPanelGlass
import com.android.systemui.henshin.glass.HenshinCardsGlass
import com.android.systemui.henshin.notifications.HENSHIN_DOCK
import com.android.systemui.henshin.notifications.HenshinClock
import com.android.systemui.henshin.notifications.HenshinDock
import com.android.systemui.henshin.notifications.HenshinEmpty
import com.android.systemui.henshin.notifications.HenshinPlayer
import com.android.systemui.henshin.shade.PanelPull
import com.android.systemui.henshin.shade.rememberPanelPull
import com.android.systemui.henshin.volume.HenshinGlass
import com.android.systemui.lifecycle.rememberViewModel
import com.android.systemui.notifications.intelligence.rules.ui.viewmodel.NotificationRulesParentViewModel
import com.android.systemui.notifications.ui.composable.NestedScrollingNotificationPanel
import com.android.systemui.qs.panels.ui.viewmodel.toolbar.ToolbarViewModel
import com.android.systemui.qs.shared.ui.QuickSettings
import com.android.systemui.res.R
import com.android.systemui.scene.session.ui.composable.SaveableSession
import com.android.systemui.scene.shared.model.Scenes
import com.android.systemui.shade.ui.viewmodel.ShadeHeaderViewModel
import com.android.systemui.shade.ui.viewmodel.ShadeSceneContentViewModel
import com.android.systemui.statusbar.notification.stack.ui.view.NotificationScrollView
import com.android.systemui.statusbar.notification.stack.ui.viewmodel.NotificationsPlaceholderViewModel

object HenshinShade {
    object Elements {
        val Dock = ElementKey("HenshinShadeDock")
        val Empty = ElementKey("HenshinShadeEmpty")
    }
}

/**
 * The one panel as HenshinOS shows it: the time, a few controls, and the notifications as cards.
 */
@Composable
internal fun ContentScope.HenshinSingleShade(
    tag: String,
    notificationStackScrollView: NotificationScrollView,
    viewModel: ShadeSceneContentViewModel,
    headerViewModel: ShadeHeaderViewModel,
    notificationsPlaceholderViewModel: NotificationsPlaceholderViewModel,
    notificationRulesParentViewModel: NotificationRulesParentViewModel?,
    jankMonitor: InteractionJankMonitor,
    shadeSession: SaveableSession,
    onEmptySpaceClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    LaunchedEffectWithLifecycle(Unit) { viewModel.detectShadeModeChanges() }

    val henshin = viewModel.henshin
    val isBlurred = viewModel.isTransparencyEnabled
    // This scene is composed all the time, also while something else is on the screen.
    val isOpen = isAlwaysComposedContentVisible()
    val glass = rememberPanelGlass(henshin.repository, isBlurred, isOpen)
    if (isOpen) HenshinCardsGlass(glass)
    val pull = rememberPanelPull(Scenes.Shade)

    val scope = rememberCoroutineScope()
    val controls =
        rememberViewModel("HenshinSingleShade.controls", key = scope) {
            henshin.controls.create(scope, ControlsPanel.COMBINED)
        }
    val notifications =
        rememberViewModel("HenshinSingleShade.notifications") { henshin.notifications.create() }
    val toolbar = rememberViewModel("HenshinSingleShade.toolbar") { henshin.toolbar.create() }

    val scrollState =
        shadeSession.rememberSaveableSession(
            saver = ScrollState.Saver,
            key = "HenshinNestedScrollState",
        ) {
            ScrollState(initial = 0)
        }
    val scrollingContentOverscrollEffect = rememberOffsetOverscrollEffect()
    val shortContentOverscrollEffect = rememberOffsetOverscrollEffect()
    val side = dimensionResource(R.dimen.notification_side_paddings_single)
    val systemBars = WindowInsets.systemBars.asPaddingValues()
    val cutoutLocation = LocalDisplayCutout.current().location
    val cutoutInsets = WindowInsets.displayCutout
    // The keyboard needs the room while a notification is answered.
    val hasDock = !notifications.isReplying

    Box(modifier) {
        Spacer(
            Modifier.element(Shade.Elements.BackgroundScrim)
                .fillMaxSize()
                .background(henshinScrimColor(henshin.repository, isBlurred))
        )
        SingleShadeNestedScrollLayout(
            modifier =
                Modifier.thenIf(onEmptySpaceClick != null) {
                    Modifier.clickable(interactionSource = null, indication = null) {
                        onEmptySpaceClick?.invoke()
                    }
                },
            shadeSession = shadeSession,
            viewModel = notificationsPlaceholderViewModel,
            contentScrollState = scrollState,
            scrollingContentOverscrollEffect = scrollingContentOverscrollEffect,
            shortContentOverscrollEffect = shortContentOverscrollEffect,
            jankMonitor = jankMonitor,
            statusBarHeader = {
                HenshinShadeHeader(
                    headerViewModel,
                    toolbar,
                    glass,
                    pull,
                    hasEdit = false,
                    Modifier.element(Shade.Elements.ShadeHeader),
                )
            },
            mediaAndQqsHeader = {
                Box(Modifier.element(QuickSettings.Elements.QuickQuickSettingsAndMedia)) {
                    if (viewModel.isQsEnabled) {
                        HenshinQuickControls(
                            controls,
                            glass,
                            isListening = { isOpen },
                            Modifier.padding(horizontal = side),
                            pull,
                        )
                    }
                }
            },
            scrollableScrim = { onContentHeightChanged, isScrimAtRest ->
                Box {
                    NestedScrollingNotificationPanel(
                        tag = "$tag.Henshin",
                        shadeSession = shadeSession,
                        stackScrollView = notificationStackScrollView,
                        viewModel = notificationsPlaceholderViewModel,
                        notificationRulesParentViewModel = notificationRulesParentViewModel,
                        shouldPunchHoleBehindScrim = false,
                        shouldDrawScrimBackground = false,
                        shouldContentFillMaxSize = true,
                        shouldScrimBackgroundFillMaxHeight = true,
                        isTransparencyEnabled = isBlurred,
                        stackTopPadding = side,
                        stackBottomPadding = {
                            systemBars.calculateBottomPadding() +
                                if (hasDock) HENSHIN_DOCK else 0.dp
                        },
                        contentScrollState = scrollState,
                        scrollingContentOverscrollEffect = scrollingContentOverscrollEffect,
                        shortContentOverscrollEffect = shortContentOverscrollEffect,
                        onEmptySpaceClick = onEmptySpaceClick,
                        aboveNotifications = { modifier ->
                            if (isOpen && viewModel.isQsEnabled && viewModel.showMedia) {
                                HenshinPlayer(
                                    viewModel.mediaViewModelFactory,
                                    glass,
                                    viewModel::onMediaSwipeToDismiss,
                                    modifier.padding(horizontal = side).graphicsLayer {
                                        val part = PanelPull.part(pull(), .5f)
                                        alpha = part.coerceIn(0f, 1f)
                                        translationY = -(1f - part) * 64.dp.toPx()
                                    },
                                )
                            }
                        },
                        onStackHeightChanged = onContentHeightChanged,
                        allowSwipeToExpandChildren = isScrimAtRest,
                    )
                    if (notifications.isEmpty) {
                        HenshinEmpty(
                            notifications.emptyText,
                            glass,
                            Modifier.align(Alignment.Center)
                                .element(HenshinShade.Elements.Empty)
                                .graphicsLayer { alpha = ((pull() - .4f) / .6f).coerceIn(0f, 1f) },
                        )
                    }
                }
            },
            cutoutInsetsProvider = {
                cutoutInsets.takeIf { cutoutLocation != CutoutLocation.CENTER }
            },
            isHeaderScrolled = true,
        )
        AnimatedVisibility(
            hasDock,
            Modifier.align(Alignment.BottomCenter),
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            HenshinDock(
                notifications,
                glass,
                onClear = { notifications.clear(notificationStackScrollView) },
                Modifier.element(HenshinShade.Elements.Dock).navigationBarsPadding(),
                pull = pull,
            )
        }
        Spacer(
            Modifier.align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(systemBars.calculateBottomPadding())
                // Intercepts touches, prevents the scrollable container behind from scrolling.
                .clickable(interactionSource = null, indication = null) { /* do nothing */ }
                .semantics { hideFromAccessibility() }
        )
    }
}

/** The status bar, and below it the large time with the buttons of the panel. */
@Composable
internal fun ContentScope.HenshinShadeHeader(
    viewModel: ShadeHeaderViewModel,
    toolbar: ToolbarViewModel,
    glass: HenshinGlass,
    pull: () -> Float,
    hasEdit: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        OverlayShadeHeader(
            viewModel = viewModel,
            notificationsHighlight = ChipHighlightModel.Transparent,
            quickSettingsHighlight = ChipHighlightModel.Transparent,
            showClock = false,
            showCarrierInsteadOfDate = true,
            // The time leaves this place first.
            startAlpha = { (pull() - .55f) / .45f },
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier.fillMaxWidth()
                    .padding(
                        start = 24.dp,
                        end = dimensionResource(R.dimen.notification_side_paddings_single),
                        top = 10.dp,
                        bottom = 14.dp,
                    ),
        ) {
            HenshinClock(
                viewModel.time,
                glass,
                viewModel.statusBarHeightPx,
                pull,
                onClick = viewModel::onClockClicked,
            )
            HenshinToolbar(
                toolbar,
                glass,
                isFullyVisible = { layoutState.isIdle(contentKey) },
                Modifier.weight(1f).graphicsLayer {
                    val part = pull()
                    alpha = (part * 1.4f - .2f).coerceIn(0f, 1f)
                    translationY = -(1f - part) * 32.dp.toPx()
                },
                hasEdit,
            )
        }
    }
}
