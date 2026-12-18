/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.controls

import com.android.systemui.brightness.ui.viewmodel.brightnessSliderViewModelFactory
import com.android.systemui.henshin.glass.HenshinScreenCapture
import com.android.systemui.kosmos.Kosmos
import com.android.systemui.kosmos.applicationCoroutineScope
import com.android.systemui.kosmos.testDispatcher
import com.android.systemui.media.mediaOutputDialogManager
import com.android.systemui.media.remedia.ui.viewmodel.factory.mediaViewModelFactory
import com.android.systemui.plugins.activityStarter
import com.android.systemui.plugins.volumeDialogController
import com.android.systemui.qs.panels.ui.viewmodel.editModeViewModel
import com.android.systemui.qs.pipeline.domain.interactor.currentTilesInteractor
import com.android.systemui.qs.tiles.dialog.InternetDetailsHolder
import com.android.systemui.settings.fakeUserFileManager
import com.android.systemui.shared.settings.data.repository.fakeSecureSettingsRepository
import com.android.systemui.statusbar.notificationShadeWindowController
import com.android.systemui.user.data.repository.userRepository
import com.android.systemui.volume.data.repository.audioSystemRepository
import com.android.systemui.volume.panel.component.volume.slider.ui.viewmodel.audioStreamSliderViewModelFactory
import kotlinx.coroutines.CoroutineScope
import org.mockito.kotlin.mock

val Kosmos.henshinControlsRepository by
    Kosmos.Fixture {
        HenshinControlsRepository(
            applicationCoroutineScope,
            testDispatcher,
            fakeSecureSettingsRepository,
            fakeUserFileManager,
            userRepository,
            HenshinScreenCapture(mock(), testDispatcher),
        )
    }

val Kosmos.henshinControlsViewModelFactory by
    Kosmos.Fixture {
        object : HenshinControlsViewModel.Factory {
            override fun create(scope: CoroutineScope, panel: ControlsPanel) =
                HenshinControlsViewModel(
                    scope,
                    panel,
                    henshinControlsRepository,
                    currentTilesInteractor,
                    brightnessSliderViewModelFactory,
                    audioStreamSliderViewModelFactory,
                    object : ExpandedVolumeViewModel.Factory {
                        override fun create(scope: CoroutineScope) =
                            ExpandedVolumeViewModel(
                                scope,
                                audioStreamSliderViewModelFactory,
                                volumeDialogController,
                                mock(),
                                audioSystemRepository,
                                mediaOutputDialogManager,
                                activityStarter,
                            )
                    },
                    mock<ExpandedBluetoothViewModel.Factory>(),
                    mock<InternetDetailsHolder.Factory>(),
                    mediaViewModelFactory,
                    editModeViewModel,
                    notificationShadeWindowController,
                )
        }
    }
