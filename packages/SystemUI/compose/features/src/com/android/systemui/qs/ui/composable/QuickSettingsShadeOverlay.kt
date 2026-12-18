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

package com.android.systemui.qs.ui.composable

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onLayoutRectChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.compose.PlatformSliderDefaults
import com.android.compose.animation.scene.ContentScope
import com.android.compose.animation.scene.ElementKey
import com.android.compose.animation.scene.UserAction
import com.android.compose.animation.scene.UserActionResult
import com.android.compose.animation.scene.content.state.TransitionState
import com.android.compose.gesture.gesturesDisabled
import com.android.compose.lifecycle.DisposableEffectWithLifecycle
import com.android.compose.lifecycle.LaunchedEffectWithLifecycle
import com.android.compose.modifiers.thenIf
import com.android.systemui.brightness.ui.compose.BrightnessSliderContainer
import com.android.systemui.brightness.ui.compose.BrightnessSliderDimensions
import com.android.systemui.brightness.ui.compose.ContainerColors
import com.android.systemui.compose.modifiers.sysuiResTag
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.development.ui.compose.BuildNumber
import com.android.systemui.development.ui.viewmodel.BuildNumberViewModel
import com.android.systemui.henshin.controls.ControlsPanel
import com.android.systemui.henshin.controls.ExpandedBlockContent
import com.android.systemui.henshin.controls.ExpandedBlockController
import com.android.systemui.henshin.controls.ExpandedBlockOverlayHost
import com.android.systemui.henshin.controls.HENSHIN_SIDE
import com.android.systemui.henshin.controls.HENSHIN_TOOLBAR_GAP
import com.android.systemui.henshin.controls.HenshinControls
import com.android.systemui.henshin.controls.HenshinControlsEditor
import com.android.systemui.henshin.controls.HenshinControlsRepository
import com.android.systemui.henshin.controls.HenshinControlsViewModel
import com.android.systemui.henshin.controls.HenshinToolbar
import com.android.systemui.henshin.controls.hasHenshinScrim
import com.android.systemui.henshin.controls.henshinPanelColor
import com.android.systemui.henshin.controls.expandedPaneTitle
import com.android.systemui.henshin.controls.henshinScrimColor
import com.android.systemui.henshin.controls.isExpandedContentAllowed
import com.android.systemui.henshin.controls.rememberExpandedBlockController
import com.android.systemui.henshin.controls.rememberPanelGlass
import com.android.systemui.henshin.shade.rememberPanelPull
import com.android.systemui.henshin.volume.HenshinGlass
import com.android.systemui.lifecycle.rememberViewModel
import com.android.systemui.media.remedia.ui.compose.Media
import com.android.systemui.media.remedia.ui.compose.MediaPresentationStyle
import com.android.systemui.notifications.ui.composable.SnoozableHeadsUpNotificationPlaceholder
import com.android.systemui.qs.composefragment.ui.GridAnchor
import com.android.systemui.qs.flags.QsDetailedView
import com.android.systemui.qs.panels.ui.compose.EditMode
import com.android.systemui.qs.panels.ui.compose.TileDetails
import com.android.systemui.qs.panels.ui.compose.TileGrid
import com.android.systemui.qs.panels.ui.compose.toolbar.Toolbar
import com.android.systemui.qs.panels.ui.viewmodel.toolbar.ToolbarViewModel
import com.android.systemui.qs.tiles.dialog.AudioDetailsViewModel
import com.android.systemui.qs.ui.composable.QuickSettingsShade.systemGestureExclusionInShade
import com.android.systemui.qs.ui.viewmodel.QuickSettingsContainerViewModel
import com.android.systemui.qs.ui.viewmodel.QuickSettingsShadeOverlayActionsViewModel
import com.android.systemui.qs.ui.viewmodel.QuickSettingsShadeOverlayContentViewModel
import com.android.systemui.res.R
import com.android.systemui.scene.shared.model.Overlays
import com.android.systemui.scene.ui.composable.LocalSceneContainerPreloadedResources
import com.android.systemui.scene.ui.composable.Overlay
import com.android.systemui.shade.ui.composable.ChipHighlightModel
import com.android.systemui.shade.ui.composable.OverlayShade
import com.android.systemui.shade.ui.composable.OverlayShadeHeader
import com.android.systemui.shade.ui.composable.QuickSettingsOverlayHeader
import com.android.systemui.shade.ui.composable.QuickSettingsOverlayPrivacyChip
import com.android.systemui.statusbar.notification.stack.shared.model.ShadeScrimBounds
import com.android.systemui.statusbar.notification.stack.shared.model.ShadeScrimShape
import com.android.systemui.statusbar.notification.stack.ui.view.NotificationScrollView
import com.android.systemui.statusbar.notification.stack.ui.viewmodel.NotificationsPlaceholderViewModel
import com.android.systemui.volume.panel.component.volume.slider.ui.viewmodel.AudioStreamSliderViewModel
import com.android.systemui.volume.panel.component.volume.ui.composable.VolumeSlider
import com.android.systemui.volume.panel.component.volume.ui.composable.VolumeSliderDimensions
import dagger.Lazy
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.Flow

@SysUISingleton
class QuickSettingsShadeOverlay
@Inject
constructor(
    private val actionsViewModelFactory: QuickSettingsShadeOverlayActionsViewModel.Factory,
    private val contentViewModelFactory: QuickSettingsShadeOverlayContentViewModel.Factory,
    private val quickSettingsContainerViewModelFactory: QuickSettingsContainerViewModel.Factory,
    private val notificationStackScrollView: Lazy<NotificationScrollView>,
    private val notificationsPlaceholderViewModelFactory: NotificationsPlaceholderViewModel.Factory,
    private val henshinControls: HenshinControlsRepository,
    private val henshinControlsFactory: HenshinControlsViewModel.Factory,
) : Overlay {

    override val key = Overlays.QuickSettingsShade

    private val actionsViewModel: QuickSettingsShadeOverlayActionsViewModel by lazy {
        actionsViewModelFactory.create()
    }

    override val userActions: Flow<Map<UserAction, UserActionResult>> = actionsViewModel.actions

    override val alwaysCompose: Boolean = false

    override suspend fun activate(): Nothing {
        actionsViewModel.activate()
    }

    @Composable
    override fun ContentScope.Content(modifier: Modifier) {
        val coroutineScope = rememberCoroutineScope()
        val contentViewModel =
            rememberViewModel("QuickSettingsShadeOverlayContent", key = coroutineScope) {
                contentViewModelFactory.create(coroutineScope)
            }
        val useBrightnessMirrorInOverlay = useBrightnessMirrorInOverlay()
        val quickSettingsContainerViewModel =
            rememberViewModel("QuickSettingsShadeOverlayContainer") {
                quickSettingsContainerViewModelFactory.create(
                    supportsBrightnessMirroring = useBrightnessMirrorInOverlay
                )
            }
        val hunPlaceholderViewModel =
            rememberViewModel("QuickSettingsShadeOverlayPlaceholder") {
                notificationsPlaceholderViewModelFactory.create(Overlays.QuickSettingsShade)
            }

        val showBrightnessMirror =
            quickSettingsContainerViewModel.brightnessSliderViewModel.showMirror
        val contentAlphaFromBrightnessMirror by
            animateFloatAsState(if (showBrightnessMirror) 0f else 1f)

        val targetBlurRadiusPx: Float by
            remember(layoutState) {
                derivedStateOf {
                    contentViewModel.calculateTargetBlurRadius(layoutState.transitionState)
                }
            }
        val animatedBlurRadiusPx: Float by
            animateFloatAsState(targetValue = targetBlurRadiusPx, label = "NSOverlay-blurRadius")

        // Set the bounds to null when the QuickSettings overlay disappears.
        DisposableEffectWithLifecycle(Unit) {
            onDispose {
                contentViewModel.onPanelShapeInWindowChanged(null)
                contentViewModel.onShadeOverlayBoundsChanged(null)
            }
        }

        LaunchedEffectWithLifecycle(key1 = Unit) { contentViewModel.detectShadeModeChanges() }

        val isHenshin by henshinControls.isHenshin.collectAsStateWithLifecycle()
        val editMode = quickSettingsContainerViewModel.editModeViewModel
        val isEditing by editMode.isEditing.collectAsStateWithLifecycle()
        val tileDetails = quickSettingsContainerViewModel.detailsViewModel.activeTileDetails
        val pull = rememberPanelPull(key)
        // Here, so that the picture of the screen is there as early as possible.
        val henshinGlass =
            rememberPanelGlass(henshinControls, contentViewModel.isTransparencyEnabled)
        // One model for the blocks and their expanded cards.
        val henshinScope = rememberCoroutineScope()
        val henshinViewModel =
            if (isHenshin) {
                rememberViewModel("QuickSettingsShadeOverlay.henshin", key = henshinScope) {
                    henshinControlsFactory.create(henshinScope, ControlsPanel.SEPARATE)
                }
            } else null
        val expansion = rememberExpandedBlockController()
        // A card does not outlive the panel, its rotation, a move of the panel, the editor or the
        // details of a tile. When the screen turns off the panel closes, so a card never stays
        // open on a device that became locked.
        val orientation = LocalConfiguration.current.orientation
        val isIdle = layoutState.isIdle(contentKey)
        LaunchedEffect(isHenshin, orientation) { expansion.cancel() }
        LaunchedEffect(isIdle, isEditing, tileDetails) {
            if (!isIdle || isEditing || tileDetails != null) expansion.cancel()
        }

        Box(
            modifier =
                modifier
                    .graphicsLayer { alpha = contentAlphaFromBrightnessMirror }
                    .blur(with(LocalDensity.current) { animatedBlurRadiusPx.toDp() })
                    .thenIf(showBrightnessMirror) { Modifier.gesturesDisabled() }
        ) {
            OverlayShade(
                panelElement =
                    if (isHenshin) QuickSettingsShade.Elements.HenshinPanel
                    else QuickSettingsShade.Elements.Panel,
                alignmentOnWideScreens = Alignment.End,
                statusBarHeightPx = contentViewModel.statusBarHeightPx,
                enableTransparency =
                    hasHenshinScrim(henshinControls, contentViewModel.isTransparencyEnabled),
                panelColor =
                    henshinPanelColor(henshinControls, contentViewModel.isTransparencyEnabled),
                scrimColor =
                    henshinScrimColor(henshinControls, contentViewModel.isTransparencyEnabled),
                fillsWidth =
                    isWideHenshin(henshinControls) &&
                        !quickSettingsContainerViewModel.editModeViewModel.isEditing
                            .collectAsStateWithLifecycle()
                            .value,
                onScrimClicked = contentViewModel::onScrimClicked,
                onBackgroundPlaced = { bounds, topCornerRadius, bottomCornerRadius ->
                    contentViewModel.onShadeOverlayBoundsChanged(bounds)
                    contentViewModel.onPanelShapeInWindowChanged(
                        ShadeScrimShape(
                            bounds = ShadeScrimBounds(bounds),
                            topRadius = topCornerRadius.roundToInt(),
                            bottomRadius = bottomCornerRadius.roundToInt(),
                        )
                    )
                },
                header = {
                    if (contentViewModel.showHeader) {
                        val headerViewModel = quickSettingsContainerViewModel.shadeHeaderViewModel
                        OverlayShadeHeader(
                            viewModel = headerViewModel,
                            notificationsHighlight = headerViewModel.inactiveChipHighlight,
                            quickSettingsHighlight =
                                if (isHenshin) ChipHighlightModel.Transparent
                                else ChipHighlightModel.Strong,
                            showClock = !isHenshin,
                            showCarrierInsteadOfDate = isHenshin,
                            startAlpha = { if (isHenshin) (pull() - .3f) / .7f else 1f },
                            modifier = Modifier.element(QuickSettingsShade.Elements.StatusBar),
                        )
                    }
                },
            ) {
                QuickSettingsContainer(
                    contentViewModel = contentViewModel,
                    containerViewModel = quickSettingsContainerViewModel,
                    henshinControls = henshinControls,
                    henshinControlsFactory = henshinControlsFactory,
                    henshinViewModel = henshinViewModel,
                    henshinGlass = henshinGlass,
                    expansion = expansion,
                )
            }
            SnoozableHeadsUpNotificationPlaceholder(
                tag = "QSShadeOverlay",
                stackScrollView = notificationStackScrollView.get(),
                viewModel = hunPlaceholderViewModel,
            )
            if (henshinViewModel != null) {
                ExpandedBlockOverlayHost(
                    expansion,
                    henshinGlass,
                    isContentAllowed = ::isExpandedContentAllowed,
                    paneTitle = { expandedPaneTitle(it) },
                ) {
                    ExpandedBlockContent(it, henshinViewModel, henshinGlass, Modifier.fillMaxSize())
                }
            }
        }
    }
}

/**
 * Whether the control center of HenshinOS lies over the whole width. A phone on its side is too low
 * for the column, which a larger screen has in its corner.
 */
@Composable
internal fun isWideHenshin(henshinControls: HenshinControlsRepository): Boolean {
    val isHenshin by henshinControls.isHenshin.collectAsStateWithLifecycle()
    return isHenshin &&
        !LocalSceneContainerPreloadedResources.current.isFullWidthShade &&
        LocalConfiguration.current.screenHeightDp < 480
}

/** The blocks of HenshinOS stand more freely on a phone than the tiles of Android. */
@Composable
private fun sidePadding(isHenshin: Boolean): Dp =
    if (isHenshin && LocalSceneContainerPreloadedResources.current.isFullWidthShade) HENSHIN_SIDE
    else QuickSettingsShade.Dimensions.HorizontalPadding

/** The possible states of the `ShadeBody`. */
private sealed interface ShadeBodyState {
    data object Editing : ShadeBodyState

    data object TileDetails : ShadeBodyState

    data object Default : ShadeBodyState
}

@Composable
@ReadOnlyComposable
private fun useBrightnessMirrorInOverlay(): Boolean {
    // The `config_useBrightnessMirrorInOverlay` config is true by default. If false, the Quick
    // Settings shade overlay will remain visible during brightness adjustments.
    return LocalResources.current.getBoolean(R.bool.config_useBrightnessMirrorInOverlay)
}

@Composable
private fun ContentScope.QuickSettingsContainer(
    contentViewModel: QuickSettingsShadeOverlayContentViewModel,
    containerViewModel: QuickSettingsContainerViewModel,
    henshinControls: HenshinControlsRepository,
    henshinControlsFactory: HenshinControlsViewModel.Factory,
    henshinViewModel: HenshinControlsViewModel?,
    henshinGlass: HenshinGlass,
    expansion: ExpandedBlockController,
    modifier: Modifier = Modifier,
) {
    val isEditing by containerViewModel.editModeViewModel.isEditing.collectAsStateWithLifecycle()
    val tileDetails =
        if (QsDetailedView.isEnabled) containerViewModel.detailsViewModel.activeTileDetails
        else null

    val accessibilityTitle =
        when {
            isEditing -> stringResource(R.string.accessibility_desc_quick_settings_edit)
            (QsDetailedView.isEnabled && tileDetails != null) -> tileDetails.title
            else -> stringResource(R.string.accessibility_desc_quick_settings)
        }

    val focusRequester = remember { FocusRequester() }

    var currentHeight by remember { mutableStateOf(0) }

    LaunchedEffectWithLifecycle(focusRequester) {
        // Request focus on the `QuickSettingsContainer` without user interaction so that the user
        // can press the tab key once to enter the Quick Settings area. Without this line, the user
        // has to tab through unrelated views of the higher view hierarchy level.
        focusRequester.requestFocus()
    }

    AnimatedContent(
        modifier =
            Modifier.focusRequester(focusRequester)
                .focusable()
                .onLayoutRectChanged { currentHeight = it.height }
                // A tap between the controls is not one on the scrim, which closes the panel.
                .pointerInput(Unit) { detectTapGestures() }
                .semantics { paneTitle = accessibilityTitle }
                .sysuiResTag("quick_settings_container"),
        targetState =
            when {
                isEditing -> ShadeBodyState.Editing
                tileDetails != null -> ShadeBodyState.TileDetails
                else -> ShadeBodyState.Default
            },
        transitionSpec = { fadeIn(tween(500)) togetherWith fadeOut(tween(500)) },
    ) { state ->
        when (state) {
            ShadeBodyState.Editing -> {
                val isHenshin by henshinControls.isHenshin.collectAsStateWithLifecycle()
                if (isHenshin) {
                    val scope = rememberCoroutineScope()
                    HenshinControlsEditor(
                        rememberViewModel("QuickSettingsContainer.editor", key = scope) {
                            henshinControlsFactory.create(scope, ControlsPanel.SEPARATE)
                        },
                        henshinGlass,
                        side = sidePadding(isHenshin),
                        top =
                            if (LocalSceneContainerPreloadedResources.current.isFullWidthShade)
                                QuickSettingsShade.Dimensions.ShortPadding
                            else QuickSettingsShade.Dimensions.VerticalPadding,
                        modifier.fillMaxWidth(),
                    )
                } else {
                    EditMode(
                        viewModel = containerViewModel.editModeViewModel,
                        modifier =
                            modifier
                                .fillMaxWidth()
                                .padding(
                                    horizontal = QuickSettingsShade.Dimensions.HorizontalPadding,
                                    vertical = QuickSettingsShade.Dimensions.VerticalPadding,
                                ),
                    )
                }
            }

            ShadeBodyState.TileDetails -> {
                TileDetails(
                    modifier = modifier,
                    containerViewModel.detailsViewModel,
                    initialHeight = { currentHeight },
                )
            }

            ShadeBodyState.Default -> {
                QuickSettingsLayout(
                    qsContainerViewModel = containerViewModel,
                    toolbarViewModelFactory = contentViewModel.toolbarViewModelFactory,
                    buildNumberViewModelFactory = contentViewModel.buildNumberViewModelFactory,
                    isTransparencyEnabled = contentViewModel.isTransparencyEnabled,
                    volumeSliderViewModel = contentViewModel.volumeSliderViewModel,
                    audioDetailsViewModelFactory = contentViewModel.audioDetailsViewModelFactory,
                    henshinControls = henshinControls,
                    henshinViewModel = henshinViewModel,
                    henshinGlass = henshinGlass,
                    expansion = expansion,
                    modifier = modifier.sysuiResTag("quick_settings_panel"),
                )
            }
        }
    }
}

/** Column containing Brightness and QS tiles. */
@Composable
private fun ContentScope.QuickSettingsLayout(
    qsContainerViewModel: QuickSettingsContainerViewModel,
    toolbarViewModelFactory: ToolbarViewModel.Factory,
    buildNumberViewModelFactory: BuildNumberViewModel.Factory,
    isTransparencyEnabled: Boolean,
    volumeSliderViewModel: AudioStreamSliderViewModel?,
    audioDetailsViewModelFactory: AudioDetailsViewModel.Factory,
    henshinControls: HenshinControlsRepository,
    henshinViewModel: HenshinControlsViewModel?,
    henshinGlass: HenshinGlass,
    expansion: ExpandedBlockController,
    modifier: Modifier = Modifier,
) {
    val isHenshin by henshinControls.isHenshin.collectAsStateWithLifecycle()
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.padding(horizontal = sidePadding(isHenshin)),
    ) {
        if (LocalSceneContainerPreloadedResources.current.isFullWidthShade) {
            QuickSettingsOverlayPrivacyChip(qsContainerViewModel.shadeHeaderViewModel)
            VerticalSeparator(QuickSettingsShade.Dimensions.ShortPadding)
            // The carrier of HenshinOS is in the line above, instead of the time and the date.
            if (!isHenshin) {
                QuickSettingsOverlayHeader(
                    viewModel = qsContainerViewModel.shadeHeaderViewModel,
                    modifier = Modifier.element(QuickSettingsShade.Elements.Header),
                )

                VerticalSeparator(QuickSettingsShade.Dimensions.ShortPadding)
            }
        } else {
            VerticalSeparator(QuickSettingsShade.Dimensions.VerticalPadding)
            QuickSettingsOverlayPrivacyChip(
                qsContainerViewModel.shadeHeaderViewModel,
                modifier = Modifier.padding(bottom = QuickSettingsShade.Dimensions.ShortPadding),
            )
        }

        val toolbarViewModel =
            rememberViewModel("QuickSettingsLayout") { toolbarViewModelFactory.create() }

        val pull = rememberPanelPull(Overlays.QuickSettingsShade)
        val toolbarModifier =
            Modifier.fillMaxWidth()
                .requiredHeight(QuickSettingsShade.Dimensions.ToolbarHeight)
                .sysuiResTag("quick_settings_toolbar")
        if (isHenshin) {
            HenshinToolbar(
                toolbarViewModel,
                henshinGlass,
                isFullyVisible = { layoutState.isIdle(contentKey) },
                toolbarModifier.graphicsLayer {
                    val part = pull()
                    alpha = (part * 1.4f - .2f).coerceIn(0f, 1f)
                    translationY = -(1f - part) * 32.dp.toPx()
                },
            )
        } else {
            Toolbar(
                modifier = toolbarModifier,
                viewModel = toolbarViewModel,
                isFullyVisible = { layoutState.isIdle(contentKey) },
            )
        }

        VerticalSeparator(
            if (isHenshin) HENSHIN_TOOLBAR_GAP
            else QuickSettingsShade.Dimensions.ToolbarBottomPadding
        )

        if (isHenshin && henshinViewModel != null) {
            HenshinControls(
                henshinViewModel,
                henshinGlass,
                side = sidePadding(isHenshin),
                isListening = { true },
                isWide = isWideHenshin(henshinControls),
                pull = pull,
                expansion = expansion,
            )
            return@Column
        }

        Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
            Media(
                viewModelFactory = qsContainerViewModel.mediaViewModelFactory,
                presentationStyle = MediaPresentationStyle.Compact,
                behavior = QuickSettingsContainerViewModel.mediaUiBehavior,
                onDismissed = qsContainerViewModel::onMediaSwipeToDismiss,
                modifier = Modifier,
                location = Media.Location.QS,
            )

            if (qsContainerViewModel.showMedia) {
                VerticalSeparator(QuickSettingsShade.Dimensions.VerticalPadding)
            }

            if (qsContainerViewModel.isBrightnessSliderVisible) {
                Box(
                    Modifier.systemGestureExclusionInShade(
                        enabled = { layoutState.transitionState is TransitionState.Idle }
                    )
                ) {
                    BrightnessSliderContainer(
                        viewModel = qsContainerViewModel.brightnessSliderViewModel,
                        containerColors =
                            ContainerColors(
                                idleColor = Color.Transparent,
                                mirrorColor =
                                    OverlayShade.Colors.panelBackground(isTransparencyEnabled),
                            ),
                        modifier = Modifier.fillMaxWidth(),
                        dimensions = QuickSettingsShade.Dimensions.brightnessSliderDimensions,
                    )
                }
            }

            if (volumeSliderViewModel != null) {
                val volumeSliderState by volumeSliderViewModel.slider.collectAsStateWithLifecycle()

                VerticalSeparator(QuickSettingsShade.Dimensions.VolumeSliderExtraPadding)
                Box(
                    Modifier.systemGestureExclusionInShade(
                        enabled = { layoutState.transitionState is TransitionState.Idle }
                    )
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        VolumeSlider(
                            modifier = Modifier.weight(1f),
                            showLabel = false,
                            state = volumeSliderState,
                            onValueChange = { newValue: Float ->
                                volumeSliderViewModel.onValueChanged(volumeSliderState, newValue)
                            },
                            onValueChangeFinished = {
                                volumeSliderViewModel.onValueChangeFinished()
                            },
                            onIconTapped = { volumeSliderViewModel.toggleMuted(volumeSliderState) },
                            sliderColors = PlatformSliderDefaults.defaultPlatformSliderColors(),
                            hapticsViewModelFactory =
                                volumeSliderViewModel.getSliderHapticsViewModelFactory(),
                            dimensions = QuickSettingsShade.Dimensions.VolumeSliderDimensions,
                        )
                        Spacer(Modifier.width(8.dp))
                        IconButton(
                            modifier =
                                Modifier.size(
                                    QuickSettingsShade.Dimensions.VolumeSliderDimensions.trackHeight
                                ),
                            colors =
                                IconButtonDefaults.iconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                            onClick = {
                                qsContainerViewModel.detailsViewModel.onVolumeSettingsButtonClicked(
                                    audioDetailsViewModelFactory.create()
                                )
                            },
                        ) {
                            Icon(
                                painterResource(R.drawable.ic_more_vert),
                                // TODO(b/378513663): Update the placeholder content description
                                contentDescription = "Volume settings",
                            )
                        }
                    }
                }
            }

            VerticalSeparator(QuickSettingsShade.Dimensions.VerticalPadding)

            GridAnchor()
            TileGrid(
                viewModel = qsContainerViewModel.tileGridViewModel,
                modifier = Modifier.fillMaxWidth(),
                enableRevealEffect = TileRevealFlag.isEnabled,
            )

            val buildNumberViewModel =
                rememberViewModel("QuickSettingsShadeOverlay.BuildNumber") {
                    buildNumberViewModelFactory.create()
                }

            if (buildNumberViewModel.buildNumber != null) {
                VerticalSeparator(QuickSettingsShade.Dimensions.ShortPadding)
                BuildNumber(
                    viewModel = buildNumberViewModel,
                    modifier =
                        Modifier.align(Alignment.Start)
                            .padding(start = QuickSettingsShade.Dimensions.HorizontalPadding),
                )
            }

            VerticalSeparator(QuickSettingsShade.Dimensions.VerticalPadding)
        }
    }
}

@Composable
private fun VerticalSeparator(height: Dp) {
    Spacer(Modifier.height(height = height))
}

object QuickSettingsShade {
    object Elements {
        val StatusBar = ElementKey("QuickSettingsShadeOverlayStatusBar")
        val Panel = ElementKey("QuickSettingsShadeOverlayPanel")
        val HenshinPanel = ElementKey("QuickSettingsShadeOverlayHenshinPanel")
        val Header = ElementKey("QuickSettingsShadeOverlayHeader")
    }

    object Dimensions {
        val brightnessSliderDimensions: BrightnessSliderDimensions
            @Composable
            @ReadOnlyComposable
            get() =
                BrightnessSliderDimensions(
                    DpSize(sliderIconSize, sliderIconSize),
                    brightnessThumbHeight,
                    brightnessThumbWidth,
                    brightnessTrackHeight,
                    brightnessVerticalPadding,
                    brightnessRoundedCorner,
                    brightnessFrameWidth,
                    brightnessFrameHeight,
                )

        val HorizontalPadding: Dp
            @Composable
            @ReadOnlyComposable
            get() = dimensionResource(id = R.dimen.overlay_qs_layout_horizontal_padding)

        val VerticalPadding: Dp
            @Composable
            @ReadOnlyComposable
            get() = dimensionResource(id = R.dimen.overlay_qs_layout_vertical_padding)

        val VolumeSliderDimensions: VolumeSliderDimensions
            @Composable
            @ReadOnlyComposable
            get() =
                VolumeSliderDimensions(
                    sliderIconSize,
                    volumeThumbHeight,
                    volumeThumbWidth,
                    volumeTrackHeight,
                    volumeVerticalPadding,
                )

        val ToolbarBottomPadding: Dp
            @Composable
            @ReadOnlyComposable
            get() = dimensionResource(id = R.dimen.toolbar_bottom_padding)

        val VolumeSliderExtraPadding: Dp
            @Composable
            @ReadOnlyComposable
            get() = dimensionResource(id = R.dimen.overlay_qs_layout_volume_extra_padding)

        val ToolbarHeight: Dp
            @Composable
            @ReadOnlyComposable
            get() = dimensionResource(id = R.dimen.overlay_qs_layout_toolbar_height)

        // This is used around the header and toolbar
        val ShortPadding = 8.dp

        private val brightnessThumbHeight: Dp
            @Composable
            @ReadOnlyComposable
            get() = dimensionResource(id = R.dimen.overlay_qs_layout_brightness_thumb_height)

        private val brightnessThumbWidth: Dp
            @Composable
            @ReadOnlyComposable
            get() = dimensionResource(id = R.dimen.overlay_qs_layout_brightness_thumb_width)

        private val brightnessTrackHeight: Dp
            @Composable
            @ReadOnlyComposable
            get() = dimensionResource(id = R.dimen.overlay_qs_layout_brightness_track_height)

        private val brightnessVerticalPadding: Dp
            @Composable
            @ReadOnlyComposable
            get() = dimensionResource(id = R.dimen.overlay_qs_layout_brightness_vertical_padding)

        private val brightnessRoundedCorner: Dp
            @Composable
            @ReadOnlyComposable
            get() = dimensionResource(id = R.dimen.overlay_qs_layout_brightness_rounded_corner)

        private val brightnessFrameWidth: Dp
            @Composable
            @ReadOnlyComposable
            get() = dimensionResource(id = R.dimen.overlay_qs_layout_brightness_frame_width)

        private val brightnessFrameHeight: Dp
            @Composable
            @ReadOnlyComposable
            get() = dimensionResource(id = R.dimen.overlay_qs_layout_brightness_frame_height)

        private val sliderIconSize: Dp
            @Composable
            @ReadOnlyComposable
            get() = dimensionResource(id = R.dimen.overlay_qs_layout_brightness_icon_size)

        private val volumeVerticalPadding: Dp
            @Composable
            @ReadOnlyComposable
            get() = dimensionResource(id = R.dimen.overlay_qs_layout_volume_vertical_padding)

        private val volumeThumbHeight: Dp
            @Composable
            @ReadOnlyComposable
            get() = dimensionResource(id = R.dimen.overlay_qs_layout_volume_thumb_height)

        private val volumeThumbWidth: Dp
            @Composable
            @ReadOnlyComposable
            get() = dimensionResource(id = R.dimen.overlay_qs_layout_volume_thumb_width)

        private val volumeTrackHeight: Dp
            @Composable
            @ReadOnlyComposable
            get() = dimensionResource(id = R.dimen.overlay_qs_layout_volume_track_height)
    }

    /**
     * Applies system gesture exclusion to a component adding [Dimensions.Padding] to left and
     * right.
     */
    @Composable
    fun Modifier.systemGestureExclusionInShade(enabled: () -> Boolean): Modifier {
        val density = LocalDensity.current
        val padding = Dimensions.HorizontalPadding
        return thenIf(enabled()) {
            Modifier.systemGestureExclusion { layoutCoordinates ->
                val sidePadding = with(density) { padding.toPx() }
                Rect(
                    offset = Offset(x = -sidePadding, y = 0f),
                    size =
                        Size(
                            width = layoutCoordinates.size.width.toFloat() + 2 * sidePadding,
                            height = layoutCoordinates.size.height.toFloat(),
                        ),
                )
            }
        }
    }
}
