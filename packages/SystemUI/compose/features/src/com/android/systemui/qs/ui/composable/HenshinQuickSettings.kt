/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.qs.ui.composable

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.android.compose.animation.scene.ContentScope
import com.android.compose.lifecycle.LaunchedEffectWithLifecycle
import com.android.compose.modifiers.thenIf
import com.android.systemui.compose.modifiers.sysuiResTag
import com.android.systemui.henshin.controls.ControlsPanel
import com.android.systemui.henshin.controls.ExpandedBlockContent
import com.android.systemui.henshin.controls.ExpandedBlockController
import com.android.systemui.henshin.controls.ExpandedBlockOverlayHost
import com.android.systemui.henshin.controls.HenshinControls
import com.android.systemui.henshin.controls.HenshinControlsEditor
import com.android.systemui.henshin.controls.HenshinControlsViewModel
import com.android.systemui.henshin.controls.expandedPaneTitle
import com.android.systemui.henshin.controls.henshinScrimColor
import com.android.systemui.henshin.controls.isExpandedContentAllowed
import com.android.systemui.henshin.controls.rememberExpandedBlockController
import com.android.systemui.henshin.controls.rememberPanelGlass
import com.android.systemui.henshin.glass.HENSHIN_MIDDLE
import com.android.systemui.henshin.shade.fadeAtTop
import com.android.systemui.henshin.shade.rememberPanelPull
import com.android.systemui.henshin.volume.HenshinGlass
import com.android.systemui.lifecycle.rememberViewModel
import com.android.systemui.qs.shared.ui.QuickSettings
import com.android.systemui.qs.ui.viewmodel.QuickSettingsSceneContentViewModel
import com.android.systemui.scene.shared.model.Scenes
import com.android.systemui.shade.ui.composable.HenshinShadeHeader
import com.android.systemui.shade.ui.composable.Shade
import com.android.systemui.shade.ui.composable.WideShade
import com.android.systemui.shade.ui.composable.isWideCombined
import com.android.systemui.shade.ui.viewmodel.ShadeHeaderViewModel

/** The blocks begin below the time. */
private val SIDE = 24.dp

/** All controls of the one panel, in a list without pages. */
@Composable
internal fun ContentScope.HenshinQuickSettings(
    viewModel: QuickSettingsSceneContentViewModel,
    headerViewModel: ShadeHeaderViewModel,
    modifier: Modifier = Modifier,
) {
    val henshin = viewModel.henshin
    val isBlurred = viewModel.isTransparencyEnabled
    val isOpen = isAlwaysComposedContentVisible()
    val isIdle = layoutState.isIdle(Scenes.QuickSettings)
    val glass = rememberPanelGlass(henshin.repository, isBlurred, isOpen)
    val expansion = rememberExpandedBlockController()
    // A card does not outlive the panel, its rotation or a move of the panel.
    val orientation = LocalConfiguration.current.orientation
    LaunchedEffect(orientation) { expansion.cancel() }
    LaunchedEffect(isOpen, isIdle) { if (!isOpen || !isIdle) expansion.cancel() }
    val scope = rememberCoroutineScope()
    val controls =
        rememberViewModel("HenshinQuickSettings.controls", key = scope) {
            henshin.controls.create(scope, ControlsPanel.COMBINED)
        }
    Box(modifier.fillMaxSize()) {
        Spacer(
            Modifier.element(Shade.Elements.BackgroundScrim)
                .fillMaxSize()
                .background(henshinScrimColor(henshin.repository, isBlurred))
        )
        AnimatedContent(
            viewModel.qsContainerViewModel.isEditing && isOpen,
            transitionSpec = { fadeIn(tween(300)) togetherWith fadeOut(tween(300)) },
            label = "editing",
        ) { isEditing ->
            if (isEditing) {
                val statusBar =
                    with(LocalDensity.current) { headerViewModel.statusBarHeightPx.toDp() }
                Box(contentAlignment = Alignment.TopCenter, modifier = Modifier.fillMaxSize()) {
                    HenshinControlsEditor(
                        controls,
                        glass,
                        side = SIDE,
                        top = statusBar,
                        Modifier.fillMaxHeight()
                            .then(
                                if (isWideCombined()) Modifier.width(HENSHIN_MIDDLE)
                                else Modifier.fillMaxWidth()
                            ),
                        isList = true,
                    )
                }
            } else {
                List(viewModel, headerViewModel, controls, glass, isOpen, expansion)
            }
        }
        if (isOpen) {
            ExpandedBlockOverlayHost(
                expansion,
                glass,
                isContentAllowed = ::isExpandedContentAllowed,
                paneTitle = { expandedPaneTitle(it) },
            ) { id ->
                ExpandedBlockContent(id, controls, glass, Modifier.fillMaxSize())
            }
        }
    }
}

@Composable
private fun ContentScope.List(
    viewModel: QuickSettingsSceneContentViewModel,
    headerViewModel: ShadeHeaderViewModel,
    controls: HenshinControlsViewModel,
    glass: HenshinGlass,
    isOpen: Boolean,
    expansion: ExpandedBlockController,
) {
    val pull = rememberPanelPull(Scenes.QuickSettings)
    val toolbar =
        rememberViewModel("HenshinQuickSettings.toolbar") { viewModel.henshin.toolbar.create() }
    val scrollState = rememberScrollState()
    // While the scene comes, the finger moves that and not the list.
    val isScrollable =
        layoutState.isIdle(Scenes.QuickSettings) ||
            layoutState.isTransitioning(from = Scenes.QuickSettings)
    LaunchedEffectWithLifecycle(isScrollable) { if (!isScrollable) scrollState.scrollTo(0) }
    val isWide = isWideCombined()
    val blocks =
        @Composable { modifier: Modifier ->
            Box(
                contentAlignment = Alignment.TopCenter,
                modifier =
                    modifier
                        .element(QuickSettings.Elements.QuickSettingsContent)
                        .fadeAtTop { scrollState.value.toFloat() }
                        .thenIf(isScrollable) { Modifier.disableSwipesWhenScrolling() }
                        // Also as long as it cannot be scrolled, or the blocks would be in pages.
                        .verticalScroll(scrollState, enabled = isScrollable)
                        .sysuiResTag("expanded_qs_scroll_view"),
            ) {
                HenshinControls(
                    controls,
                    glass,
                    SIDE,
                    isListening = { isOpen },
                    Modifier.padding(horizontal = SIDE).padding(top = if (isWide) 16.dp else 0.dp),
                    pull = pull,
                    expansion = expansion,
                    // The large blocks are left.
                    hasOnlyTiles = isWide,
                )
            }
        }
    if (isWide) {
        WideShade(
            headerViewModel,
            toolbar,
            glass,
            pull,
            controls,
            isListening = { isOpen },
            expansion = expansion,
            hasEdit = true,
        ) {
            blocks(Modifier.fillMaxSize())
        }
        return
    }
    Column(Modifier.fillMaxSize()) {
        HenshinShadeHeader(
            headerViewModel,
            toolbar,
            glass,
            pull,
            hasEdit = true,
            Modifier.element(Shade.Elements.ShadeHeader),
        )
        blocks(Modifier.weight(1f).fillMaxWidth())
    }
}
