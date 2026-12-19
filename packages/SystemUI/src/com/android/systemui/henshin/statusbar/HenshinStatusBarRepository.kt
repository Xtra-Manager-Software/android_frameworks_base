/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.statusbar

import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.shared.settings.data.repository.SecureSettingsRepository
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import com.android.systemui.dagger.qualifiers.Application

/** The style of the status bar, which Settings writes and the status bar reads. */
@SysUISingleton
class HenshinStatusBarRepository
@Inject
constructor(@Application scope: CoroutineScope, settings: SecureSettingsRepository) {

    /** The chosen style, [StatusBarStyle.Henshin] when nothing is saved. */
    val style: StateFlow<StatusBarStyle> =
        settings.intSetting(StatusBarStyle.KEY, StatusBarStyle.Henshin.value).map {
            StatusBarStyle.from(it)
        }
            .distinctUntilChanged()
            .stateIn(scope, SharingStarted.Eagerly, StatusBarStyle.Henshin)
}
