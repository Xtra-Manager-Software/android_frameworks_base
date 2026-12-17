/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.volume

import android.content.Context
import android.database.ContentObserver
import android.media.AudioAttributes
import android.media.AudioManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.os.VibrationEffect
import android.provider.Settings
import com.android.internal.logging.UiEventLogger
import com.android.settingslib.volume.shared.model.RingerMode
import com.android.systemui.dagger.qualifiers.Application
import com.android.systemui.dagger.qualifiers.Background
import com.android.systemui.haptics.slider.compose.ui.SliderHapticsViewModel
import com.android.systemui.statusbar.VibratorHelper
import com.android.systemui.volume.Events
import com.android.systemui.volume.VolumeDialogControllerImpl
import com.android.systemui.volume.dialog.captions.ui.viewmodel.VolumeDialogCaptionsButtonViewModel
import com.android.systemui.volume.dialog.dagger.scope.VolumeDialog
import com.android.systemui.volume.dialog.dagger.scope.VolumeDialogScope
import com.android.systemui.volume.dialog.domain.interactor.VolumeDialogCallbacksInteractor
import com.android.systemui.volume.dialog.domain.interactor.VolumeDialogStateInteractor
import com.android.systemui.volume.dialog.domain.model.VolumeDialogEventModel
import com.android.systemui.volume.dialog.ringer.domain.VolumeDialogRingerInteractor
import com.android.systemui.volume.dialog.ringer.shared.model.VolumeDialogRingerModel
import com.android.systemui.volume.dialog.settings.domain.VolumeDialogSettingsButtonInteractor
import com.android.systemui.volume.dialog.shared.VolumeDialogLogger
import com.android.systemui.volume.dialog.shared.model.VolumeDialogStateModel
import com.android.systemui.volume.dialog.sliders.dagger.VolumeDialogSliderComponent
import com.android.systemui.volume.dialog.sliders.domain.model.VolumeDialogSliderType
import com.android.systemui.volume.dialog.sliders.ui.viewmodel.VolumeDialogSliderViewModel
import com.android.systemui.volume.dialog.ui.VolumeDialogUiEvent
import com.android.systemui.volume.dialog.ui.viewmodel.VolumeDialogViewModel
import com.android.systemui.window.domain.interactor.WindowRootViewBlurInteractor
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import lineageos.providers.LineageSettings

/** What the volume of HenshinOS shows, and what it changes. */
@VolumeDialogScope
class HenshinVolumeViewModel
@Inject
constructor(
    @Application private val context: Context,
    @VolumeDialog private val scope: CoroutineScope,
    @Background private val background: CoroutineDispatcher,
    stateInteractor: VolumeDialogStateInteractor,
    callbacksInteractor: VolumeDialogCallbacksInteractor,
    private val ringerInteractor: VolumeDialogRingerInteractor,
    private val sliders: VolumeDialogSliderComponent.Factory,
    private val dialog: VolumeDialogViewModel,
    private val captions: VolumeDialogCaptionsButtonViewModel,
    private val settings: VolumeDialogSettingsButtonInteractor,
    private val vibrator: VibratorHelper,
    private val logger: VolumeDialogLogger,
    private val uiEventLogger: UiEventLogger,
    val haptics: SliderHapticsViewModel.Factory,
    blurInteractor: WindowRootViewBlurInteractor,
) {
    private val resolver = context.contentResolver
    private val models = mutableMapOf<VolumeDialogSliderType, VolumeDialogSliderViewModel>()
    private val state = stateInteractor.volumeDialogState.filter { it.streamModels.isNotEmpty() }

    /** The sound, which the volume keys change now. It stays the same while the volume leaves. */
    val active: StateFlow<VolumeDialogSliderType?> =
        state
            .runningFold(null as VolumeDialogSliderType?) { last, now ->
                now.type(now.activeStream) ?: last ?: now.type(AudioManager.STREAM_MUSIC)
            }
            .stateIn(scope, SharingStarted.Eagerly, null)

    /** Every sound, which can be changed, for the panel behind the dots. */
    val all: StateFlow<List<VolumeDialogSliderType>> =
        state
            .map { now ->
                val streams = STREAMS.toMutableList()
                if (now.shouldShowA11ySlider) streams += AudioManager.STREAM_ACCESSIBILITY
                streams += now.streamModels.values.filter { it.isDynamic }.map { it.stream }
                streams += now.activeStream
                streams.distinct().mapNotNull { now.type(it) }
            }
            .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val ringer: StateFlow<VolumeDialogRingerModel?> =
        ringerInteractor.ringerModel.stateIn(scope, SharingStarted.Eagerly, null)

    /** A volume key was pressed, also when the sound is already at its end. */
    val keys: Flow<Unit> =
        callbacksInteractor.event
            .filterIsInstance(VolumeDialogEventModel.VolumeChangedFromKey::class)
            .map {}

    val isBlurSupported: StateFlow<Boolean> = blurInteractor.isBlurCurrentlySupported
    val areCaptionsVisible: StateFlow<Boolean> = captions.isVisible
    val areCaptionsOn: StateFlow<Boolean> = captions.isEnable
    val areSettingsVisible: StateFlow<Boolean> = settings.isVisible

    val isOnLeft: StateFlow<Boolean> =
        setting(LineageSettings.Secure.getUriFor(LineageSettings.Secure.VOLUME_PANEL_ON_LEFT)) {
            LineageSettings.Secure.getIntForUser(
                resolver,
                LineageSettings.Secure.VOLUME_PANEL_ON_LEFT,
                0,
                UserHandle.USER_CURRENT,
            ) != 0
        }

    /** From 0, very clear, to 100, almost opaque. Settings writes it. */
    val glassIntensity: StateFlow<Int> =
        setting(Settings.Secure.getUriFor(GLASS_INTENSITY)) {
            Settings.Secure.getIntForUser(
                    resolver,
                    GLASS_INTENSITY,
                    HenshinGlass.DEFAULT_INTENSITY,
                    UserHandle.USER_CURRENT,
                )
                .coerceIn(0, 100)
        }

    /** Whether the panels are solid and not of glass. Settings writes it. */
    val isSolid: StateFlow<Boolean> =
        setting(Settings.Secure.getUriFor(HenshinGlass.MATERIAL)) {
            Settings.Secure.getIntForUser(
                resolver,
                HenshinGlass.MATERIAL,
                0,
                UserHandle.USER_CURRENT,
            ) == HenshinGlass.SOLID
        }

    fun slider(type: VolumeDialogSliderType): VolumeDialogSliderViewModel =
        models.getOrPut(type) { sliders.create(type).sliderViewModel() }

    fun setOnLeft(onLeft: Boolean) {
        scope.launch(background) {
            LineageSettings.Secure.putIntForUser(
                resolver,
                LineageSettings.Secure.VOLUME_PANEL_ON_LEFT,
                if (onLeft) 1 else 0,
                UserHandle.USER_CURRENT,
            )
        }
    }

    /** Ring, vibrate, mute, and ring again. */
    fun nextRingerMode() {
        val model = ringer.value ?: return
        val modes = RINGER_MODES.map(::RingerMode).filter { it in model.availableModes }
        if (modes.isEmpty()) return
        setRingerMode(modes[(modes.indexOf(model.currentRingerMode) + 1) % modes.size])
    }

    fun setRingerMode(mode: RingerMode) {
        keepOpen()
        if (mode == ringer.value?.currentRingerMode) return
        Events.writeEvent(Events.EVENT_RINGER_TOGGLE, mode.value)
        logger.onRingerModeChanged(mode)
        when (mode.value) {
            AudioManager.RINGER_MODE_NORMAL -> {
                uiEventLogger.log(VolumeDialogUiEvent.RINGER_MODE_NORMAL)
                ringerInteractor.scheduleTouchFeedback()
            }
            AudioManager.RINGER_MODE_VIBRATE -> {
                uiEventLogger.log(VolumeDialogUiEvent.RINGER_MODE_VIBRATE)
                vibrate(VibrationEffect.EFFECT_DOUBLE_CLICK)
            }
            else -> {
                uiEventLogger.log(VolumeDialogUiEvent.RINGER_MODE_SILENT)
                vibrate(VibrationEffect.EFFECT_CLICK)
            }
        }
        ringerInteractor.setRingerMode(mode)
    }

    fun tick() = vibrate(VibrationEffect.EFFECT_TICK)

    fun toggleCaptions() {
        keepOpen()
        captions.onButtonClicked()
    }

    /** The sound panel of Android, where the audio device is chosen. */
    fun openSettings() {
        settings.onButtonClicked()
        uiEventLogger.log(VolumeDialogUiEvent.VOLUME_DIALOG_SETTINGS_CLICK)
    }

    fun keepOpen() = dialog.resetDialogTimeout()

    private fun vibrate(effect: Int) = vibrator.vibrate(VibrationEffect.get(effect), SONIFICATION)

    private fun VolumeDialogStateModel.type(stream: Int): VolumeDialogSliderType? =
        when {
            stream !in streamModels -> null
            stream == VolumeDialogControllerImpl.DYNAMIC_STREAM_BROADCAST ->
                VolumeDialogSliderType.AudioSharingStream(stream)
            stream >= VolumeDialogControllerImpl.DYNAMIC_STREAM_REMOTE_START_INDEX ->
                VolumeDialogSliderType.RemoteMediaStream(stream)
            else -> VolumeDialogSliderType.Stream(stream)
        }

    private fun <T> setting(uri: Uri, read: () -> T): StateFlow<T> =
        callbackFlow {
                val observer =
                    object : ContentObserver(Handler(Looper.getMainLooper())) {
                        override fun onChange(selfChange: Boolean) {
                            trySend(read())
                        }
                    }
                resolver.registerContentObserver(uri, false, observer, UserHandle.USER_ALL)
                awaitClose { resolver.unregisterContentObserver(observer) }
            }
            .stateIn(scope, SharingStarted.Eagerly, read())

    private companion object {
        const val GLASS_INTENSITY = "henshin_glass_intensity"
        val STREAMS =
            listOf(
                AudioManager.STREAM_MUSIC,
                AudioManager.STREAM_RING,
                AudioManager.STREAM_NOTIFICATION,
                AudioManager.STREAM_ALARM,
                AudioManager.STREAM_VOICE_CALL,
            )
        val RINGER_MODES =
            listOf(
                AudioManager.RINGER_MODE_NORMAL,
                AudioManager.RINGER_MODE_VIBRATE,
                AudioManager.RINGER_MODE_SILENT,
            )
        val SONIFICATION: AudioAttributes =
            AudioAttributes.Builder()
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .build()
    }
}
