/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.shade

import com.android.systemui.henshin.controls.HenshinControlsRepository
import com.android.systemui.henshin.controls.HenshinControlsViewModel
import com.android.systemui.henshin.notifications.HenshinNotificationsViewModel
import com.android.systemui.qs.panels.ui.viewmodel.toolbar.ToolbarViewModel
import javax.inject.Inject

/** What the one panel with the notifications and the controls is made of in HenshinOS. */
class HenshinCombined
@Inject
constructor(
    val repository: HenshinControlsRepository,
    val controls: HenshinControlsViewModel.Factory,
    val notifications: HenshinNotificationsViewModel.Factory,
    val toolbar: ToolbarViewModel.Factory,
)
