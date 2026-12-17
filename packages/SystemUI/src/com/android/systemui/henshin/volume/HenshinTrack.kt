/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.volume

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.systemui.haptics.slider.SliderHapticFeedbackFilter
import com.android.systemui.haptics.slider.compose.ui.SliderHapticsViewModel
import com.android.systemui.lifecycle.rememberViewModel
import com.android.systemui.volume.dialog.sliders.domain.model.VolumeDialogSliderType
import com.android.systemui.volume.dialog.sliders.ui.viewmodel.VolumeDialogSliderStateModel
import com.android.systemui.volume.dialog.sliders.ui.viewmodel.VolumeDialogSliderViewModel
import com.android.systemui.volume.haptics.ui.VolumeHapticsConfigsProvider
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sign
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** The level of one sound, as it is drawn and dragged. */
@Stable
class HenshinTrack(
    private val viewModel: VolumeDialogSliderViewModel,
    private val scope: CoroutineScope,
    private val maxStretch: Float,
) {
    val interactions = MutableInteractionSource()
    var haptics: SliderHapticsViewModel? = null

    var model by mutableStateOf<VolumeDialogSliderStateModel?>(null)
    /** From 0 to 1. */
    var level by mutableFloatStateOf(-1f)
        private set

    /** How far the glass is pulled over its end in pixels: up is positive. */
    var stretch by mutableFloatStateOf(0f)
        private set

    var isHeld by mutableStateOf(false)
        private set

    val isDisabled
        get() = model?.isDisabled != false

    private var start = 0f
    private var press: DragInteraction.Start? = null
    private var bounce: Job? = null

    val target: Float
        get() {
            val model = model ?: return 0f
            val range = model.valueRange.endInclusive - model.valueRange.start
            return if (range <= 0f) 0f
            else ((model.value - model.valueRange.start) / range).coerceIn(0f, 1f)
        }

    suspend fun follow() {
        if (isHeld || model == null) return
        if (level < 0f) {
            level = target
            return
        }
        animate(level, target, animationSpec = LEVEL) { value, _ ->
            level = value.coerceIn(0f, 1f)
            haptics?.onValueChange(toVolume(level))
        }
    }

    fun hold() {
        if (isDisabled) return
        bounce?.cancel()
        isHeld = true
        start = level.coerceAtLeast(0f)
        viewModel.onSliderDragStarted()
        press = DragInteraction.Start().also { interactions.tryEmit(it) }
    }

    /** [part] is the way of the finger upwards in heights of the track. */
    fun drag(part: Float) {
        if (!isHeld) return
        val wanted = start + part
        val over = wanted - wanted.coerceIn(0f, 1f)
        stretch = sign(over) * maxStretch * (1f - exp(-abs(over) * 2.4f))
        set(wanted.coerceIn(0f, 1f))
    }

    fun release() {
        if (!isHeld) return
        isHeld = false
        viewModel.onSliderDragFinished()
        viewModel.onSliderChangeFinished(toVolume(level))
        haptics?.onValueChangeEnded()
        press?.let { interactions.tryEmit(DragInteraction.Stop(it)) }
        press = null
        if (stretch != 0f) bounce = scope.launch { settle() }
    }

    /** One tap on the track or one step of an accessibility service. */
    fun moveTo(value: Float) {
        if (!isDisabled) viewModel.setStreamVolume(toVolume(value.coerceIn(0f, 1f)), true)
    }

    fun moveToVolume(volume: Float) {
        val range = model?.valueRange ?: return
        if (!isDisabled) viewModel.setStreamVolume(volume.coerceIn(range), true)
    }

    /** A volume key, which cannot go any further. */
    suspend fun bump() {
        val end = target
        if (isHeld || end > 0f && end < 1f) return
        animate(stretch, (if (end >= 1f) .55f else -.55f) * maxStretch, animationSpec = PUSH) {
            value,
            _ ->
            stretch = value
        }
        settle()
    }

    private suspend fun settle() =
        animate(stretch, 0f, animationSpec = BOUNCE) { value, _ -> stretch = value }

    private fun set(value: Float) {
        if (value == level) return
        level = value
        val volume = toVolume(value)
        haptics?.onValueChange(volume)
        viewModel.setStreamVolume(volume, true)
    }

    private fun toVolume(value: Float): Float {
        val range = model?.valueRange ?: return 0f
        return range.start + value * (range.endInclusive - range.start)
    }

    private companion object {
        val LEVEL = spring<Float>(Spring.DampingRatioNoBouncy, Spring.StiffnessMedium, .001f)
        val PUSH = spring<Float>(Spring.DampingRatioNoBouncy, 2400f, .5f)
        val BOUNCE = spring<Float>(.42f, 420f, .2f)
    }
}

@Composable
fun rememberHenshinTrack(
    viewModel: HenshinVolumeViewModel,
    type: VolumeDialogSliderType,
    maxStretch: Float,
): HenshinTrack {
    val scope = rememberCoroutineScope()
    val track =
        remember(viewModel, type, maxStretch) {
            HenshinTrack(viewModel.slider(type), scope, maxStretch)
        }
    val model by viewModel.slider(type).state.collectAsStateWithLifecycle(null)
    track.model = model
    val range = model?.valueRange
    if (range != null) {
        track.haptics =
            rememberViewModel(traceName = "HenshinTrack#haptics", key = track to range) {
                val configs =
                    VolumeHapticsConfigsProvider.continuousConfigs(SliderHapticFeedbackFilter())
                viewModel.haptics.create(
                    track.interactions,
                    range,
                    Orientation.Vertical,
                    configs.hapticFeedbackConfig,
                    configs.sliderTrackerConfig,
                )
            }
    }
    LaunchedEffect(track, track.target, track.isHeld, model == null) { track.follow() }
    return track
}
