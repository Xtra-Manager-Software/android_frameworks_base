/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.controls

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.android.compose.animation.Expandable
import com.android.compose.animation.rememberExpandableController
import com.android.systemui.common.ui.compose.Icon
import com.android.systemui.compose.modifiers.sysuiResTag
import com.android.systemui.henshin.volume.HenshinGlass
import com.android.systemui.lifecycle.rememberViewModel
import com.android.systemui.qs.footer.ui.viewmodel.FooterActionsButtonViewModel
import com.android.systemui.qs.panels.ui.compose.toolbar.EditModeButton
import com.android.systemui.qs.panels.ui.compose.toolbar.SecurityInfo
import com.android.systemui.qs.panels.ui.compose.toolbar.ToolbarTextFeedback
import com.android.systemui.qs.panels.ui.viewmodel.toolbar.ToolbarViewModel

internal val BUTTON = 42.dp

/** Between the line of buttons and the blocks. */
val HENSHIN_TOOLBAR_GAP = 14.dp

/**
 * The line above the blocks: the pencil on the left, the power menu and Settings on the right. The
 * pencil is with them if something else is on the left, see [isEditAtEnd].
 */
@Composable
fun HenshinToolbar(
    viewModel: ToolbarViewModel,
    glass: HenshinGlass,
    isFullyVisible: () -> Boolean,
    modifier: Modifier = Modifier,
    hasEdit: Boolean = true,
    isEditAtEnd: Boolean = false,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier,
    ) {
        val edit =
            rememberViewModel("HenshinToolbar") {
                viewModel.editModeButtonViewModelFactory.create()
            }
        val pencil =
            @Composable {
                if (hasEdit && edit.isEditButtonVisible) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(BUTTON).block(glass),
                    ) {
                        EditModeButton(edit, isVisible = isFullyVisible())
                    }
                }
            }
        if (!isEditAtEnd) pencil()
        ToolbarButton(
            viewModel.userSwitcherViewModel,
            glass,
            "multi_user_switch",
            color = Color.Unspecified,
        )
        SecurityInfo(viewModel.securityInfoViewModel, showCollapsed = true)
        ToolbarTextFeedback(
            viewModel.textFeedbackContentViewModelFactory,
            Modifier.weight(1f).align(Alignment.CenterVertically),
        )
        if (isEditAtEnd) pencil()
        ToolbarButton(viewModel.powerButtonViewModel, glass, "pm_lite")
        ToolbarButton(viewModel.settingsButtonViewModel, glass, "settings_button_container")
    }
}

@Composable
private fun ToolbarButton(
    model: FooterActionsButtonViewModel?,
    glass: HenshinGlass,
    tag: String,
    color: Color = glass.ink,
) {
    if (model == null) return
    // A click of its own would make it 48 dp large, which is seen around the glass.
    Expandable(
        controller = rememberExpandableController(color = { glass.block }, shape = glass.shape),
        modifier = Modifier.size(BUTTON).block(glass).sysuiResTag(tag),
        useModifierBasedImplementation = true,
        defaultMinSize = false,
    ) { source ->
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier.fillMaxSize().clickable(role = Role.Button) { model.onClick(source) },
        ) {
            CompositionLocalProvider(LocalContentColor provides color) {
                Icon(model.icon, Modifier.size(22.dp), color)
            }
        }
    }
}
