/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.volume

import android.os.SystemClock
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.systemui.common.shared.model.Icon
import com.android.systemui.haptics.slider.SliderHapticFeedbackFilter
import com.android.systemui.haptics.slider.compose.ui.SliderHapticsViewModel
import com.android.systemui.lifecycle.rememberViewModel
import com.android.systemui.volume.dialog.sliders.domain.model.VolumeDialogSliderType
import com.android.systemui.volume.dialog.sliders.ui.viewmodel.VolumeDialogSliderViewModel
import com.android.systemui.volume.haptics.ui.VolumeHapticsConfigsProvider
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sign
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What a track shows. */
@Immutable
data class HenshinLevel(
    val value: Float,
    val range: ClosedFloatingPointRange<Float>,
    val isDisabled: Boolean,
    val label: String,
    val icon: Icon?,
)

/** What a track changes. */
interface HenshinLevelTarget {
    fun onStart() {}

    fun onChange(value: Float)

    /** The finger left the track at [value]. */
    fun onFinish(value: Float) {}
}

/** The level of a sound or of the screen, as it is drawn and dragged. */
@Stable
class HenshinTrack(
    private val changes: HenshinLevelTarget,
    private val scope: CoroutineScope,
    private val maxStretch: Float,
) {
    val interactions = MutableInteractionSource()
    var haptics: SliderHapticsViewModel? = null

    var model by mutableStateOf<HenshinLevel?>(null)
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
    private var releasedAt = 0L

    val target: Float
        get() {
            val model = model ?: return 0f
            val range = model.range.endInclusive - model.range.start
            return if (range <= 0f) 0f
            else ((model.value - model.range.start) / range).coerceIn(0f, 1f)
        }

    suspend fun follow() {
        if (isHeld || model == null) return
        if (level < 0f) {
            level = target
            return
        }
        // The new value comes back a little later than it was set.
        if (SystemClock.uptimeMillis() - releasedAt < SETTLE_MS) delay(SETTLE_MS)
        animate(level, target, animationSpec = LEVEL) { value, _ ->
            level = value.coerceIn(0f, 1f)
            haptics?.onValueChange(toValue(level))
        }
    }

    fun hold() {
        if (isDisabled) return
        bounce?.cancel()
        isHeld = true
        start = level.coerceAtLeast(0f)
        changes.onStart()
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
        releasedAt = SystemClock.uptimeMillis()
        changes.onFinish(toValue(level))
        haptics?.onValueChangeEnded()
        press?.let { interactions.tryEmit(DragInteraction.Stop(it)) }
        press = null
        if (stretch != 0f) bounce = scope.launch { settle() }
    }

    /** One tap on the track or one step of an accessibility service. */
    fun moveTo(value: Float) {
        if (!isDisabled) change(toValue(value.coerceIn(0f, 1f)))
    }

    fun moveToValue(value: Float) {
        val range = model?.range ?: return
        if (!isDisabled) change(value.coerceIn(range))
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
        val changed = toValue(value)
        haptics?.onValueChange(changed)
        changes.onChange(changed)
    }

    private fun change(value: Float) {
        changes.onStart()
        changes.onChange(value)
        changes.onFinish(value)
    }

    private fun toValue(value: Float): Float {
        val range = model?.range ?: return 0f
        return range.start + value * (range.endInclusive - range.start)
    }

    private companion object {
        const val SETTLE_MS = 250L
        val LEVEL = spring<Float>(Spring.DampingRatioNoBouncy, Spring.StiffnessMedium, .001f)
        val PUSH = spring<Float>(Spring.DampingRatioNoBouncy, 2400f, .5f)
        val BOUNCE = spring<Float>(.42f, 420f, .2f)
    }
}

@Composable
fun rememberHenshinTrack(
    key: Any,
    level: HenshinLevel?,
    target: HenshinLevelTarget,
    hapticsFactory: SliderHapticsViewModel.Factory,
    maxStretch: Float,
): HenshinTrack {
    val scope = rememberCoroutineScope()
    val track = remember(key, maxStretch) { HenshinTrack(target, scope, maxStretch) }
    track.model = level
    val range = level?.range
    if (range != null) {
        track.haptics =
            rememberViewModel(traceName = "HenshinTrack#haptics", key = track to range) {
                val configs =
                    VolumeHapticsConfigsProvider.continuousConfigs(SliderHapticFeedbackFilter())
                hapticsFactory.create(
                    track.interactions,
                    range,
                    Orientation.Vertical,
                    configs.hapticFeedbackConfig,
                    configs.sliderTrackerConfig,
                )
            }
    }
    LaunchedEffect(track, track.target, track.isHeld, level == null) { track.follow() }
    return track
}

/** The track of one sound in the volume dialog. */
@Composable
fun rememberHenshinTrack(
    viewModel: HenshinVolumeViewModel,
    type: VolumeDialogSliderType,
    maxStretch: Float,
): HenshinTrack {
    val slider = viewModel.slider(type)
    val state by slider.state.collectAsStateWithLifecycle(null)
    val target = remember(slider) { VolumeLevelTarget(slider) }
    return rememberHenshinTrack(
        target,
        state?.let { HenshinLevel(it.value, it.valueRange, it.isDisabled, it.label, it.icon) },
        target,
        viewModel.haptics,
        maxStretch,
    )
}

private class VolumeLevelTarget(private val slider: VolumeDialogSliderViewModel) :
    HenshinLevelTarget {
    override fun onStart() = slider.onSliderDragStarted()

    override fun onChange(value: Float) = slider.setStreamVolume(value, true)

    override fun onFinish(value: Float) {
        slider.onSliderDragFinished()
        slider.onSliderChangeFinished(value)
    }
}
