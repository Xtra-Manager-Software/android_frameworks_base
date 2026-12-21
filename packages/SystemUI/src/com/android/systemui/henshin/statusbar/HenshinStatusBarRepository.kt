/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.statusbar

import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.dagger.qualifiers.Application
import com.android.systemui.shared.settings.data.repository.SecureSettingsRepository
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn

/** The style and layout tuning of the status bar, shared across SystemUI. */
@SysUISingleton
class HenshinStatusBarRepository
@Inject
constructor(@Application scope: CoroutineScope, settings: SecureSettingsRepository) {

    /** The chosen style, [StatusBarStyle.Henshin] when nothing is saved. */
    val style: StateFlow<StatusBarStyle> =
        settings
            .intSetting(StatusBarStyle.KEY, StatusBarStyle.Henshin.value)
            .map { StatusBarStyle.from(it) }
            .distinctUntilChanged()
            .stateIn(scope, SharingStarted.Eagerly, StatusBarStyle.Henshin)

    private val coloredNotifsFlow: Flow<Boolean> =
        settings.intSetting(StatusBarTuning.KEY_COLORED_NOTIF, 0).map { it != 0 }

    private val dualBarFlow: Flow<Boolean> =
        settings.intSetting(StatusBarTuning.KEY_DUAL_BAR, 0).map { it != 0 }

    private val row2HeightFlow: Flow<Int> =
        settings.intSetting(
            StatusBarTuning.KEY_DUAL_ROW2_HEIGHT_DP,
            StatusBarTuning.DEFAULT_DUAL_ROW2_HEIGHT_DP,
        )

    private val heightOffsetFlow: Flow<Int> =
        settings.intSetting(StatusBarTuning.KEY_HEIGHT_OFFSET_DP, 0)

    private val sidePaddingFlow: Flow<Int> =
        settings.intSetting(
            StatusBarTuning.KEY_SIDE_PADDING_DP,
            StatusBarTuning.USE_STYLE_SIDE_PADDING,
        )

    private val topOffsetFlow: Flow<Int> =
        settings.intSetting(StatusBarTuning.KEY_TOP_OFFSET_DP, 0)

    private val systemSpacingFlow: Flow<Int> =
        settings.intSetting(StatusBarTuning.KEY_SYSTEM_ICON_SPACING_DP, 0)

    private val notifSpacingFlow: Flow<Int> =
        settings.intSetting(StatusBarTuning.KEY_NOTIF_ICON_SPACING_DP, 0)

    private val unifiedClusterFlow: Flow<UnifiedClusterMode> =
        settings
            .intSetting(StatusBarTuning.KEY_UNIFIED_CLUSTER, UnifiedClusterMode.Off.value)
            .map { UnifiedClusterMode.from(it) }

    /** Combined live tuning settings, published eagerly to [HenshinStatusBarTuningState]. */
    val tuning: StateFlow<StatusBarTuning> =
        combine(
                combine(coloredNotifsFlow, dualBarFlow, row2HeightFlow, heightOffsetFlow) {
                    colored,
                    dual,
                    row2,
                    heightOffset ->
                    Quad(colored, dual, row2, heightOffset)
                },
                combine(sidePaddingFlow, topOffsetFlow, systemSpacingFlow, notifSpacingFlow) {
                    side,
                    top,
                    sysSpacing,
                    notifSpacing ->
                    Quad(side, top, sysSpacing, notifSpacing)
                },
                unifiedClusterFlow,
            ) { first, second, clusterMode ->
                StatusBarTuning(
                        coloredNotifIcons = first.a,
                        dualStatusBar = first.b,
                        dualRow2HeightDp = first.c,
                        heightOffsetDp = first.d,
                        sidePaddingDp = second.a,
                        topPaddingOffsetDp = second.b,
                        systemIconSpacingDp = second.c,
                        notifIconSpacingDp = second.d,
                        unifiedClusterMode = clusterMode,
                    )
                    .clamped()
            }
            .distinctUntilChanged()
            .onEach { HenshinStatusBarTuningState.update(it) }
            .stateIn(scope, SharingStarted.Eagerly, StatusBarTuning.Default)

    val coloredNotifIcons: Flow<Boolean> =
        tuning.map { it.coloredNotifIcons }.distinctUntilChanged()

    val notifIconSpacingDp: Flow<Int> =
        tuning.map { it.notifIconSpacingDp }.distinctUntilChanged()

    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
}
