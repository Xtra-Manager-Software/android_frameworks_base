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
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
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
import com.android.systemui.common.ui.compose.windowinsets.DisplayCutout
import com.android.systemui.common.ui.compose.windowinsets.LocalDisplayCutout
import com.android.systemui.henshin.controls.ControlsPanel
import com.android.systemui.henshin.controls.ExpandedBlockContent
import com.android.systemui.henshin.controls.ExpandedBlockController
import com.android.systemui.henshin.controls.ExpandedBlockOverlayHost
import com.android.systemui.henshin.controls.ExpandedBlockState
import com.android.systemui.henshin.controls.expandedFade
import com.android.systemui.henshin.controls.HenshinControlsViewModel
import com.android.systemui.henshin.controls.HenshinQuickControls
import com.android.systemui.henshin.controls.HenshinToolbar
import com.android.systemui.henshin.controls.expandedPaneTitle
import com.android.systemui.henshin.controls.henshinScrimColor
import com.android.systemui.henshin.controls.isExpandedContentAllowed
import com.android.systemui.henshin.controls.rememberExpandedBlockController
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
import com.android.systemui.henshin.notifications.HenshinPlayer
import com.android.systemui.henshin.shade.pullPlayer
import com.android.systemui.henshin.shade.rememberPanelPull
import com.android.systemui.henshin.shade.rememberPlayerAlpha
import com.android.systemui.henshin.volume.HenshinGlass
import com.android.systemui.lifecycle.rememberViewModel
import com.android.systemui.notifications.intelligence.rules.ui.viewmodel.NotificationRulesParentViewModel
import com.android.systemui.notifications.ui.composable.NestedScrollingNotificationPanel
import com.android.systemui.notifications.ui.composable.ScrollingNotificationPanel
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
        val Title = ElementKey("HenshinShadeTitle")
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
    val isIdle = layoutState.isIdle(contentKey)
    val glass = rememberPanelGlass(henshin.repository, isBlurred, isOpen)
    val expansion = rememberExpandedBlockController()
    // A card does not outlive the panel, its rotation or a move of the panel. When the screen
    // turns off the panel closes, so a card never stays open on a device that became locked.
    val orientation = LocalConfiguration.current.orientation
    LaunchedEffect(orientation) { expansion.cancel() }
    LaunchedEffect(isOpen, isIdle) { if (!isOpen || !isIdle) expansion.cancel() }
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

    val playerAlpha = rememberPlayerAlpha()
    // What stays beside the notifications goes away with them while a block is open over them.
    val isExpanded = expansion.state != ExpandedBlockState.Closed
    val magicBarState by MagicBarHub.uiState.collectAsState()
    val player =
        @Composable { modifier: Modifier ->
            if (isOpen && magicBarState.showNowBarShade) {
                NowBarShadeDeck(
                    isDark = glass.isNight,
                    modifier =
                        modifier
                            .padding(horizontal = side)
                            .pullPlayer(pull, at = .5f, playerAlpha)
                            .expandedFade(expansion, floor = 0f),
                )
            }
            if (
                isOpen &&
                    viewModel.isQsEnabled &&
                    viewModel.showMedia &&
                    !magicBarState.shouldHideHenshinPlayer
            ) {
                HenshinPlayer(
                    viewModel.mediaViewModelFactory,
                    glass,
                    viewModel::onMediaSwipeToDismiss,
                    modifier.padding(horizontal = side)
                        .then(
                            if (isExpanded) Modifier.semantics { hideFromAccessibility() }
                            else Modifier
                        )
                        .pullPlayer(pull, at = .5f, playerAlpha)
                        .expandedFade(expansion, floor = 0f),
                    expansion = expansion,
                )
            }
        }
    val empty =
        @Composable { modifier: Modifier ->
            HenshinEmpty(
                notifications.emptyText,
                glass,
                modifier
                    .element(HenshinShade.Elements.Empty)
                    .graphicsLayer { alpha = ((pull() - .4f) / .6f).coerceIn(0f, 1f) }
                    .expandedFade(expansion, floor = 0f),
            )
        }
    val dock =
        @Composable { modifier: Modifier ->
            AnimatedVisibility(hasDock, modifier, enter = fadeIn(), exit = fadeOut()) {
                HenshinDock(
                    notifications,
                    glass,
                    onClear = { notifications.clear(notificationStackScrollView) },
                    Modifier.element(HenshinShade.Elements.Dock)
                        .expandedFade(expansion, floor = 0f)
                        .then(
                            if (isExpanded) Modifier.semantics { hideFromAccessibility() }
                            else Modifier
                        )
                        .navigationBarsPadding(),
                    pull = pull,
                )
            }
        }

    // Android may put the cards elsewhere again as soon as something else is on the screen.
    val isWide = isWideCombined()
    DisposableEffect(isWide, isOpen) {
        if (isWide && isOpen) HenshinCards.setPlace(HenshinCards.Place.END)
        onDispose { HenshinCards.setPlace(null) }
    }

    Box(modifier) {
        Spacer(
            Modifier.element(Shade.Elements.BackgroundScrim)
                .fillMaxSize()
                .background(henshinScrimColor(henshin.repository, isBlurred))
        )
        if (isWide) {
            WideShade(
                headerViewModel,
                toolbar,
                glass,
                pull,
                controls.takeIf { viewModel.isQsEnabled },
                isListening = { isOpen },
                expansion = expansion,
                modifier =
                    Modifier.thenIf(onEmptySpaceClick != null) {
                        Modifier.clickable(interactionSource = null, indication = null) {
                            onEmptySpaceClick?.invoke()
                        }
                    },
            ) {
                ScrollingNotificationPanel(
                    tag = "$tag.HenshinWide",
                    shadeSession = shadeSession,
                    stackScrollView = notificationStackScrollView,
                    viewModel = notificationsPlaceholderViewModel,
                    notificationRulesParentViewModel = notificationRulesParentViewModel,
                    jankMonitor = jankMonitor,
                    shouldPunchHoleBehindScrim = false,
                    isTransparencyEnabled = isBlurred,
                    stackTopPadding = side,
                    stackBottomPadding = {
                        systemBars.calculateBottomPadding() + if (hasDock) HENSHIN_DOCK else 0.dp
                    },
                    aboveNotifications = player,
                    shouldFillMaxHeight = true,
                    shouldDrawScrimBackground = false,
                    contentScrollState = scrollState,
                    onEmptySpaceClick = onEmptySpaceClick,
                )
                if (notifications.isEmpty) empty(Modifier.align(Alignment.Center))
                dock(Modifier.align(Alignment.BottomCenter))
            }
        } else {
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
                                expansion = expansion,
                                pull = pull,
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
                            aboveNotifications = player,
                            onStackHeightChanged = onContentHeightChanged,
                            allowSwipeToExpandChildren = isScrimAtRest,
                        )
                        if (notifications.isEmpty) empty(Modifier.align(Alignment.Center))
                    }
                },
                cutoutInsetsProvider = {
                    cutoutInsets.takeIf { cutoutLocation != CutoutLocation.CENTER }
                },
                isHeaderScrolled = true,
            )
            dock(Modifier.align(Alignment.BottomCenter))
        }
        Spacer(
            Modifier.align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(systemBars.calculateBottomPadding())
                // Intercepts touches, prevents the scrollable container behind from scrolling.
                .clickable(interactionSource = null, indication = null) { /* do nothing */ }
                .semantics { hideFromAccessibility() }
        )
        if (isOpen && viewModel.isQsEnabled) {
            ExpandedBlockOverlayHost(
                expansion,
                glass,
                isContentAllowed = ::isExpandedContentAllowed,
                paneTitle = { expandedPaneTitle(it) },
            ) {
                ExpandedBlockContent(it, controls, glass, Modifier.fillMaxSize())
            }
        }
    }
}

/**
 * Whether the one panel has two sides, as a phone on its side is too low for all below each other.
 */
@Composable
internal fun isWideCombined(): Boolean =
    with(LocalConfiguration.current) { screenHeightDp < 480 && screenWidthDp >= 640 }

/**
 * The time and the few [controls] beside a column of [HENSHIN_MIDDLE], where HenshinCards has it.
 * Only that column is another one after the second pull.
 */
@Composable
internal fun ContentScope.WideShade(
    viewModel: ShadeHeaderViewModel,
    toolbar: ToolbarViewModel,
    glass: HenshinGlass,
    pull: () -> Float,
    controls: HenshinControlsViewModel?,
    isListening: () -> Boolean,
    expansion: ExpandedBlockController,
    modifier: Modifier = Modifier,
    hasEdit: Boolean = false,
    column: @Composable BoxScope.() -> Unit,
) {
    val sides = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    Row(modifier.fillMaxSize().windowInsetsPadding(sides.only(WindowInsetsSides.Horizontal))) {
        Column(
            Modifier.weight(1f)
                .fillMaxHeight()
                .disableSwipesWhenScrolling()
                .verticalScroll(rememberScrollState())
        ) {
            Title(
                viewModel,
                toolbar,
                glass,
                pull,
                hasEdit,
                Modifier.element(HenshinShade.Elements.Title),
            )
            if (controls != null) {
                HenshinQuickControls(
                    controls,
                    glass,
                    isListening,
                    Modifier.element(QuickSettings.Elements.QuickQuickSettingsAndMedia)
                        .padding(
                            horizontal =
                                dimensionResource(R.dimen.notification_side_paddings_single)
                        ),
                    expansion = expansion,
                    pull = pull,
                    isLow = true,
                )
            }
        }
        Column(Modifier.width(HENSHIN_MIDDLE).fillMaxHeight()) {
            // It is only above this side, so that the time has the height of the screen. The
            // cutout is beside both.
            CompositionLocalProvider(LocalDisplayCutout provides { DisplayCutout() }) {
                StatusBar(viewModel, pull, Modifier.element(Shade.Elements.ShadeHeader))
            }
            Box(Modifier.weight(1f).fillMaxWidth(), content = column)
        }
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
        StatusBar(viewModel, pull)
        Title(viewModel, toolbar, glass, pull, hasEdit)
    }
}

@Composable
private fun ContentScope.StatusBar(
    viewModel: ShadeHeaderViewModel,
    pull: () -> Float,
    modifier: Modifier = Modifier,
) {
    OverlayShadeHeader(
        viewModel = viewModel,
        notificationsHighlight = ChipHighlightModel.Transparent,
        quickSettingsHighlight = ChipHighlightModel.Transparent,
        showClock = false,
        showCarrierInsteadOfDate = true,
        // The time leaves this place first.
        startAlpha = { (pull() - .55f) / .45f },
        modifier = modifier,
    )
}

@Composable
private fun ContentScope.Title(
    viewModel: ShadeHeaderViewModel,
    toolbar: ToolbarViewModel,
    glass: HenshinGlass,
    pull: () -> Float,
    hasEdit: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .fillMaxWidth()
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
            isEditAtEnd = true,
        )
    }
}
