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

package com.android.systemui.notifications.ui.composable

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.compose.animation.scene.ContentScope
import com.android.compose.animation.scene.ElementKey
import com.android.compose.animation.scene.UserAction
import com.android.compose.animation.scene.UserActionResult
import com.android.compose.lifecycle.DisposableEffectWithLifecycle
import com.android.compose.lifecycle.LaunchedEffectWithLifecycle
import com.android.internal.jank.InteractionJankMonitor
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.henshin.controls.HenshinControlsRepository
import com.android.systemui.henshin.controls.hasHenshinScrim
import com.android.systemui.henshin.controls.henshinPanelColor
import com.android.systemui.henshin.controls.henshinScrimColor
import com.android.systemui.henshin.controls.rememberPanelGlass
import com.android.systemui.henshin.glass.HENSHIN_MIDDLE
import com.android.systemui.henshin.glass.HenshinCards
import com.android.systemui.henshin.glass.HenshinCardsGlass
import com.android.systemui.henshin.notifications.HENSHIN_DOCK
import com.android.systemui.henshin.notifications.HenshinClock
import com.android.systemui.henshin.magicbar.MagicBarHub
import com.android.systemui.henshin.magicbar.NowBarShadeDeck
import com.android.systemui.henshin.notifications.HenshinDock
import com.android.systemui.henshin.notifications.HenshinEmpty
import com.android.systemui.henshin.notifications.HenshinNotificationsViewModel
import com.android.systemui.henshin.notifications.HenshinPlayer
import com.android.systemui.henshin.shade.pullPlayer
import com.android.systemui.henshin.shade.rememberPanelPull
import com.android.systemui.henshin.volume.HenshinGlass
import com.android.systemui.keyguard.ui.composable.elements.LockscreenElements
import com.android.systemui.lifecycle.rememberViewModel
import com.android.systemui.media.remedia.ui.compose.Media
import com.android.systemui.media.remedia.ui.compose.MediaPresentationStyle
import com.android.systemui.notifications.intelligence.rules.shared.NmContextualDisplayLaunch
import com.android.systemui.notifications.intelligence.rules.ui.viewmodel.NotificationRulesParentViewModel
import com.android.systemui.notifications.ui.viewmodel.NotificationsShadeOverlayActionsViewModel
import com.android.systemui.notifications.ui.viewmodel.NotificationsShadeOverlayContentViewModel
import com.android.systemui.plugins.keyguard.ui.composable.elements.LockscreenElementKeys
import com.android.systemui.qs.ui.composable.isWideHenshin
import com.android.systemui.res.R
import com.android.systemui.scene.session.ui.composable.SaveableSession
import com.android.systemui.scene.shared.model.Overlays
import com.android.systemui.scene.ui.composable.LocalSceneContainerPreloadedResources
import com.android.systemui.scene.ui.composable.Overlay
import com.android.systemui.shade.ui.composable.ChipHighlightModel
import com.android.systemui.shade.ui.composable.OverlayShade
import com.android.systemui.shade.ui.composable.OverlayShadeHeader
import com.android.systemui.shade.ui.viewmodel.ShadeHeaderViewModel
import com.android.systemui.statusbar.notification.stack.ui.view.NotificationScrollView
import dagger.Lazy
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow

@SysUISingleton
class NotificationsShadeOverlay
@Inject
constructor(
    private val actionsViewModelFactory: NotificationsShadeOverlayActionsViewModel.Factory,
    private val contentViewModelFactory: NotificationsShadeOverlayContentViewModel.Factory,
    private val notificationRulesParentViewModelFactory: NotificationRulesParentViewModel.Factory,
    private val lockscreenElements: LockscreenElements,
    private val shadeSession: SaveableSession,
    private val stackScrollView: Lazy<NotificationScrollView>,
    private val jankMonitor: InteractionJankMonitor,
    private val henshinControls: HenshinControlsRepository,
    private val henshinFactory: HenshinNotificationsViewModel.Factory,
) : Overlay {
    override val key = Overlays.NotificationsShade

    private val actionsViewModel: NotificationsShadeOverlayActionsViewModel by lazy {
        actionsViewModelFactory.create()
    }

    override val userActions: Flow<Map<UserAction, UserActionResult>> = actionsViewModel.actions

    override val alwaysCompose: Boolean = false

    override suspend fun activate(): Nothing {
        actionsViewModel.activate()
    }

    @Composable
    override fun ContentScope.Content(modifier: Modifier) {
        val notificationStackPadding =
            dimensionResource(id = R.dimen.notification_side_paddings_dual)

        val viewModel =
            rememberViewModel("NotificationsShadeOverlay-viewModel") {
                contentViewModelFactory.create()
            }
        val placeholderViewModel =
            rememberViewModel("NotificationsShadeOverlay-notifPlaceholderViewModel") {
                viewModel.notificationsPlaceholderViewModelFactory.create(
                    Overlays.NotificationsShade
                )
            }
        val notificationRulesParentViewModel =
            if (NmContextualDisplayLaunch.isEnabled) {
                rememberViewModel("NotificationsShadeOverlay-notifRulesParentViewModel") {
                    notificationRulesParentViewModelFactory.create()
                }
            } else {
                null
            }

        DisposableEffectWithLifecycle(Unit) {
            onDispose { viewModel.onShadeOverlayBoundsChanged(null) }
        }

        val isFullWidth = LocalSceneContainerPreloadedResources.current.isFullWidthShade

        val targetBlurRadiusPx: Float by
            remember(layoutState) {
                derivedStateOf { viewModel.calculateTargetBlurRadius(layoutState.transitionState) }
            }
        val animatedBlurRadiusPx: Float by
            animateFloatAsState(targetValue = targetBlurRadiusPx, label = "NSOverlay-blurRadius")

        val isHenshin by henshinControls.isHenshin.collectAsStateWithLifecycle()
        val henshinGlass = rememberPanelGlass(henshinControls, viewModel.isTransparencyEnabled)
        if (isHenshin) HenshinCardsGlass(henshinGlass)
        val henshin =
            rememberViewModel("NotificationsShadeOverlay.henshin") { henshinFactory.create() }
        val clockViewModel =
            rememberViewModel("NotificationsShadeOverlay.clock") {
                viewModel.shadeHeaderViewModelFactory.create()
            }
        // The keyboard needs the room while a notification is answered.
        val hasDock = isHenshin && !henshin.isReplying
        // On a phone on its side they are in the middle, the time left and the buttons right.
        val isWide = isWideHenshin(henshinControls)
        DisposableEffect(isWide) {
            HenshinCards.setPlace(HenshinCards.Place.MIDDLE.takeIf { isWide })
            onDispose { HenshinCards.setPlace(null) }
        }
        val pull = rememberPanelPull(key)
        var clockHeight by remember { mutableIntStateOf(0) }
        val bottomPadding =
            if (hasDock && !isWide) {
                HENSHIN_DOCK +
                    WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            } else {
                notificationStackPadding
            }

        OverlayShade(
            panelElement =
                if (isHenshin) NotificationsShade.Elements.HenshinPanel
                else NotificationsShade.Elements.Panel,
            alignmentOnWideScreens = viewModel.alignmentOnWideScreens,
            statusBarHeightPx = viewModel.statusBarHeightPx,
            enableTransparency = hasHenshinScrim(henshinControls, viewModel.isTransparencyEnabled),
            modifier = modifier.blur(with(LocalDensity.current) { animatedBlurRadiusPx.toDp() }),
            panelColor = henshinPanelColor(henshinControls, viewModel.isTransparencyEnabled),
            scrimColor = henshinScrimColor(henshinControls, viewModel.isTransparencyEnabled),
            centeredWidth = HENSHIN_MIDDLE.takeIf { isWide },
            onScrimClicked = viewModel::onScrimClicked,
            onBackgroundPlaced = { bounds, _, _ -> viewModel.onShadeOverlayBoundsChanged(bounds) },
            header = {
                if (viewModel.showHeader) {
                    val headerViewModel =
                        rememberViewModel("NotificationsShadeOverlayHeader") {
                            viewModel.shadeHeaderViewModelFactory.create()
                        }
                    OverlayShadeHeader(
                        viewModel = headerViewModel,
                        notificationsHighlight =
                            if (isHenshin) ChipHighlightModel.Transparent
                            else ChipHighlightModel.Strong,
                        quickSettingsHighlight = headerViewModel.inactiveChipHighlight,
                        showClock = !isFullWidth && !isWide,
                        // The date is beside the large clock.
                        showCarrierInsteadOfDate = isHenshin && (isFullWidth || isWide),
                        // The time leaves this place first.
                        startAlpha = { if (isHenshin) (pull() - .55f) / .45f else 1f },
                        modifier = Modifier.element(NotificationsShade.Elements.StatusBar),
                    )
                }
            },
        ) {
            val focusRequester = remember { FocusRequester() }

            LaunchedEffectWithLifecycle(focusRequester) {
                // Request focus on the content's column without user interaction so that the user
                // can press the tab key once to enter the notification area. Without this line, the
                // user has to tab through unrelated views of the higher view hierarchy level.
                focusRequester.requestFocus()
            }

            val accessibilityTitle = stringResource(R.string.accessibility_desc_notification_shade)

            Column(
                modifier =
                    Modifier.focusRequester(focusRequester).focusable().semantics {
                        paneTitle = accessibilityTitle
                    }
            ) {
                if (isFullWidth && isHenshin) {
                    // The clock itself is above the panel, as it comes out of the status bar.
                    Spacer(Modifier.height(with(LocalDensity.current) { clockHeight.toDp() }))
                } else if (isFullWidth) {
                    Box(
                        Modifier.padding(
                            start = notificationStackPadding,
                            end = notificationStackPadding,
                            bottom = 8.dp,
                        )
                    ) {
                        with(lockscreenElements) {
                            LockscreenElement(
                                LockscreenElementKeys.Clock.Small,
                                Modifier.height(88.dp),
                            )
                        }
                    }
                }

                val stackScrollView = stackScrollView.get()
                ScrollingNotificationPanel(
                    tag = "NotifShadeOverlay",
                    shadeSession = shadeSession,
                    stackScrollView = stackScrollView,
                    viewModel = placeholderViewModel,
                    notificationRulesParentViewModel = notificationRulesParentViewModel,
                    jankMonitor = jankMonitor,
                    shouldPunchHoleBehindScrim = false,
                    isTransparencyEnabled = viewModel.isTransparencyEnabled,
                    stackTopPadding = notificationStackPadding,
                    stackBottomPadding = { bottomPadding },
                    aboveNotifications = { modifier ->
                        val magicState by MagicBarHub.uiState.collectAsState()
                        if (magicState.showNowBarShade) {
                            NowBarShadeDeck(
                                isDark = henshinGlass.isNight,
                                modifier =
                                    modifier
                                        .padding(horizontal = notificationStackPadding)
                                        .pullPlayer(pull, at = .2f),
                            )
                        }
                        if (
                            viewModel.showMedia &&
                                isHenshin &&
                                !magicState.shouldHideHenshinPlayer
                        ) {
                            HenshinPlayer(
                                viewModel.mediaViewModelFactory,
                                henshinGlass,
                                viewModel::onMediaSwipeToDismiss,
                                modifier
                                    .padding(horizontal = notificationStackPadding)
                                    .pullPlayer(pull, at = .2f),
                            )
                        } else if (viewModel.showMedia && !magicState.shouldHideHenshinPlayer) {
                            Element(
                                key = Media.Elements.MediaCarousel,
                                modifier = modifier.padding(horizontal = notificationStackPadding),
                            ) {
                                Media(
                                    viewModelFactory = viewModel.mediaViewModelFactory,
                                    presentationStyle = MediaPresentationStyle.Default,
                                    behavior = viewModel.mediaUiBehavior,
                                    onDismissed = viewModel::onMediaSwipeToDismiss,
                                    location = Media.Location.SHADE,
                                )
                            }
                        }
                    },
                    shouldDrawScrimBackground = false,
                    modifier =
                        Modifier.fillMaxWidth().focusProperties {
                            // The `ScrollingNotificationPanel` is a compose placeholder. Therefore,
                            // focus on the view that actually shows notifications.
                            onEnter = { stackScrollView.asView().requestFocus() }
                        },
                )
            }
        }

        if (isHenshin) {
            HenshinSurroundings(
                henshin,
                clockViewModel,
                henshinGlass,
                hasDock,
                isWide,
                viewModel.statusBarHeightPx,
                pull,
                onClockHeight = { clockHeight = it },
                isAtEnd = !isFullWidth && viewModel.alignmentOnWideScreens == Alignment.End,
            )
        }
    }

    /** What HenshinOS has around the notifications, which themselves lie in a view above this. */
    @Composable
    private fun ContentScope.HenshinSurroundings(
        viewModel: HenshinNotificationsViewModel,
        clock: ShadeHeaderViewModel,
        glass: HenshinGlass,
        hasDock: Boolean,
        isWide: Boolean,
        statusBarHeight: Int,
        pull: () -> Float,
        onClockHeight: (Int) -> Unit,
        isAtEnd: Boolean,
    ) {
        val time =
            @Composable { modifier: Modifier ->
                HenshinClock(
                    clock.time,
                    glass,
                    statusBarHeight,
                    pull,
                    onClick = clock::onClockClicked,
                    modifier.element(NotificationsShade.Elements.Clock),
                )
            }
        val clear = { viewModel.clear(stackScrollView.get()) }
        val empty =
            @Composable { modifier: Modifier ->
                HenshinEmpty(
                    viewModel.emptyText,
                    glass,
                    modifier.element(NotificationsShade.Elements.Empty),
                )
            }
        if (isWide) {
            Row(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                ) {
                    time(Modifier)
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.width(HENSHIN_MIDDLE).fillMaxHeight(),
                ) {
                    if (viewModel.isEmpty) empty(Modifier)
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                ) {
                    if (hasDock) {
                        HenshinDock(
                            viewModel,
                            glass,
                            clear,
                            Modifier.element(NotificationsShade.Elements.Dock),
                            isStacked = true,
                            pull,
                        )
                    }
                }
            }
            return
        }
        val isFullWidth = LocalSceneContainerPreloadedResources.current.isFullWidthShade
        Box(
            contentAlignment = if (isAtEnd) Alignment.TopEnd else Alignment.TopStart,
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(Modifier.fillMaxWidth(if (isFullWidth) 1f else .5f).fillMaxHeight()) {
                if (isFullWidth) {
                    val top = with(LocalDensity.current) { statusBarHeight.toDp() }
                    time(
                        Modifier.padding(top = top)
                            .onSizeChanged { onClockHeight(it.height) }
                            .padding(start = 24.dp, top = 10.dp, bottom = 6.dp)
                    )
                }
                if (viewModel.isEmpty) empty(Modifier.align(Alignment.Center))
                if (hasDock) {
                    HenshinDock(
                        viewModel,
                        glass,
                        clear,
                        Modifier.align(Alignment.BottomCenter)
                            .element(NotificationsShade.Elements.Dock)
                            .navigationBarsPadding(),
                        pull = pull,
                    )
                }
            }
        }
    }
}

object NotificationsShade {
    object Elements {
        val Panel = ElementKey("NotificationsShadeOverlayPanel")
        val HenshinPanel = ElementKey("NotificationsShadeOverlayHenshinPanel")
        val StatusBar = ElementKey("NotificationsShadeOverlayStatusBar")
        val Clock = ElementKey("NotificationsShadeOverlayClock")
        val Dock = ElementKey("NotificationsShadeOverlayDock")
        val Empty = ElementKey("NotificationsShadeOverlayEmpty")
    }
}
