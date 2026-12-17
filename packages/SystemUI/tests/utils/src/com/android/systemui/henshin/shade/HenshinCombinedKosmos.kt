/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.shade

import com.android.systemui.henshin.controls.henshinControlsRepository
import com.android.systemui.henshin.controls.henshinControlsViewModelFactory
import com.android.systemui.henshin.notifications.HenshinNotificationsViewModel
import com.android.systemui.kosmos.Kosmos
import com.android.systemui.qs.panels.ui.viewmodel.toolbar.toolbarViewModelFactory
import org.mockito.kotlin.mock

val Kosmos.henshinCombined by
    Kosmos.Fixture {
        HenshinCombined(
            henshinControlsRepository,
            henshinControlsViewModelFactory,
            mock<HenshinNotificationsViewModel.Factory>(),
            toolbarViewModelFactory,
        )
    }
