/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.controls

import android.media.AudioManager
import androidx.lifecycle.asFlow
import com.android.settingslib.volume.data.repository.AudioSystemRepository
import com.android.settingslib.volume.shared.model.AudioStream
import com.android.settingslib.volume.shared.model.RingerMode
import com.android.systemui.media.dialog.MediaOutputDialogManager
import com.android.systemui.plugins.ActivityStarter
import com.android.systemui.plugins.VolumeDialogController
import com.android.systemui.util.RingerModeTracker
import com.android.systemui.volume.panel.component.volume.slider.ui.viewmodel.AudioStreamSliderViewModel
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * Volume controls whose subscriptions live for the expanded card.
 *
 * [scope] must live as long as the card and be cancelled when the card closes: every
 * [AudioStreamSliderViewModel] created here collects its streams eagerly, so a slider starts
 * collecting the moment it is constructed. The per-stream sliders are therefore created lazily,
 * and a single-volume device never subscribes to them.
 */
class ExpandedVolumeViewModel
@AssistedInject
constructor(
    @Assisted private val scope: CoroutineScope,
    private val sliderFactory: AudioStreamSliderViewModel.Factory,
    private val controller: VolumeDialogController,
    ringerModeTracker: RingerModeTracker,
    audioSystemRepository: AudioSystemRepository,
    private val mediaOutputDialogManager: MediaOutputDialogManager,
    private val activityStarter: ActivityStarter,
) {
    val isSingleVolume = audioSystemRepository.isSingleVolume
    private val hasVibrator = controller.hasVibrator()
    val ring by lazy { slider(AudioManager.STREAM_RING) }
    val notification by lazy { slider(AudioManager.STREAM_NOTIFICATION) }
    val alarm by lazy { slider(AudioManager.STREAM_ALARM) }
    val call by lazy { slider(AudioManager.STREAM_VOICE_CALL) }

    val ringerMode: StateFlow<RingerMode> =
        ringerModeTracker.ringerModeInternal.asFlow()
            .filter { it >= 0 }
            .map(::RingerMode)
            .stateIn(
                scope,
                SharingStarted.WhileSubscribed(5_000),
                RingerMode(
                    ringerModeTracker.ringerModeInternal.value?.takeIf { it >= 0 }
                        ?: controller.getAudioManager().ringerModeInternal
                ),
            )

    /** The system volume controller applies the current ringer and DND policy. */
    fun setRingerMode(mode: RingerMode) {
        if (mode !in availableRingerModes(ringerMode.value)) return
        controller.setRingerMode(mode.value, false)
    }

    fun availableRingerModes(current: RingerMode): List<RingerMode> =
        buildList {
            add(RingerMode(AudioManager.RINGER_MODE_NORMAL))
            if (
                hasVibrator || current.value == AudioManager.RINGER_MODE_VIBRATE
            ) {
                add(RingerMode(AudioManager.RINGER_MODE_VIBRATE))
            }
            add(RingerMode(AudioManager.RINGER_MODE_SILENT))
        }

    fun openAudioOutput() {
        activityStarter.executeRunnableDismissingKeyguard(
            Runnable { mediaOutputDialogManager.createAndShowForSystemRouting() },
            null,
            false,
            false,
            false,
        )
    }

    private fun slider(stream: Int) =
        sliderFactory.create(
            AudioStreamSliderViewModel.FactoryAudioStreamWrapper(AudioStream(stream)),
            scope,
        )

    @AssistedFactory
    interface Factory {
        fun create(scope: CoroutineScope): ExpandedVolumeViewModel
    }
}
