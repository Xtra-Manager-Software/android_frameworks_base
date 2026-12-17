/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.volume

import android.graphics.Insets
import android.graphics.Rect as PixelRect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.min

/** A line at the edge, the capsule with its two buttons, or the panel with every sound. */
enum class HenshinVolumeMode {
    Thin,
    Capsule,
    Panel,
}

@Stable
class HenshinVolumeState(isOnLeft: Boolean) {
    var mode by mutableStateOf(HenshinVolumeMode.Capsule)
    var isOnLeft by mutableStateOf(isOnLeft)
    var insets: Insets by mutableStateOf(Insets.NONE)

    /** From 0, outside the screen, to 1. */
    var shown by mutableFloatStateOf(0f)

    /** How far a finger moved the capsule away from its side in pixels. */
    var slide by mutableFloatStateOf(0f)
    var isTouched by mutableStateOf(false)

    /** Goes up with everything the user does here. */
    var uses by mutableIntStateOf(0)

    /** Touches elsewhere belong to the app below. Read while the window is laid out. */
    var touchable: List<PixelRect> = emptyList()
}

/** Where things lie at rest, in pixels. */
class HenshinVolumeLayout(
    density: Density,
    val width: Int,
    height: Int,
    private val insets: Insets,
    sounds: Int,
    hasRinger: Boolean,
    hasActions: Boolean,
) {
    private val top = insets.top
    private val room = height - insets.top - insets.bottom

    val button = with(density) { 48.dp.toPx() }
    val gap = with(density) { 10.dp.toPx() }
    private val margin = with(density) { 12.dp.toPx() }
    private val capsuleWidth = with(density) { 62.dp.toPx() }
    private val capsuleHeight =
        min(with(density) { 208.dp.toPx() }, room - 2 * (button + gap + margin))
    private val thinWidth = with(density) { 6.dp.toPx() }
    private val thinMargin = with(density) { 6.dp.toPx() }

    val panelWidth =
        min(
            with(density) { (32 + sounds * 60 - 8).dp.toPx() }
                .coerceAtLeast(with(density) { 300.dp.toPx() }),
            width - insets.left - insets.right - 2 * margin,
        )
    private val panelRest =
        with(density) {
            var rest = PAD.toPx() * 2 + LABEL_GAP.toPx() + LABEL.toPx()
            if (hasRinger) rest += (RINGER_GAP + RINGER).toPx()
            if (hasActions) rest += (ACTION_GAP + ACTION).toPx()
            rest
        }
    val panelTrack =
        min(with(density) { 196.dp.toPx() }, room - 2 * margin - panelRest)
            .coerceAtLeast(with(density) { 64.dp.toPx() })
    val panelHeight = panelRest + panelTrack

    fun width(mode: HenshinVolumeMode) =
        when (mode) {
            HenshinVolumeMode.Thin -> thinWidth
            HenshinVolumeMode.Capsule -> capsuleWidth
            HenshinVolumeMode.Panel -> panelWidth
        }

    fun height(mode: HenshinVolumeMode) =
        when (mode) {
            HenshinVolumeMode.Thin -> capsuleHeight * .72f
            HenshinVolumeMode.Capsule -> capsuleHeight
            HenshinVolumeMode.Panel -> panelHeight
        }

    fun margin(mode: HenshinVolumeMode) = if (mode == HenshinVolumeMode.Thin) thinMargin else margin

    /** The middle of the glass. It is a little above that of the screen, near the keys. */
    fun middle(mode: HenshinVolumeMode): Float {
        val half =
            if (mode == HenshinVolumeMode.Panel) panelHeight / 2
            else capsuleHeight / 2 + gap + button
        val first = top + margin + half
        return (top + room * .42f).coerceIn(first, maxOf(first, top + room - margin - half))
    }

    /** The way from one side to the other. */
    val travel = width - insets.left - insets.right - 2 * margin - capsuleWidth

    fun glass(mode: HenshinVolumeMode, onLeft: Boolean) =
        glass(width(mode), height(mode), margin(mode), middle(mode), onLeft)

    fun glass(width: Float, height: Float, margin: Float, middle: Float, onLeft: Boolean): Rect {
        val x = if (onLeft) insets.left + margin else this.width - insets.right - margin - width
        return Rect(x, middle - height / 2, x + width, middle + height / 2)
    }

    fun ringer(onLeft: Boolean): Rect {
        val capsule = glass(HenshinVolumeMode.Capsule, onLeft)
        return square(capsule.center.x, capsule.top - gap - button / 2)
    }

    fun more(onLeft: Boolean): Rect {
        val capsule = glass(HenshinVolumeMode.Capsule, onLeft)
        return square(capsule.center.x, capsule.bottom + gap + button / 2)
    }

    private fun square(x: Float, y: Float) =
        Rect(x - button / 2, y - button / 2, x + button / 2, y + button / 2)

    /** The places, where the volume and not the app below gets the touches. */
    fun touchable(mode: HenshinVolumeMode, onLeft: Boolean, hasRinger: Boolean): List<PixelRect> {
        val glass = glass(mode, onLeft)
        val all = mutableListOf(if (mode == HenshinVolumeMode.Panel) glass else grab(glass))
        if (mode == HenshinVolumeMode.Capsule) {
            all += more(onLeft)
            if (hasRinger) all += ringer(onLeft)
        }
        return all.map {
            PixelRect(it.left.toInt(), it.top.toInt(), it.right.toInt(), it.bottom.toInt())
        }
    }

    /** A finger may miss the glass a little to the sides. */
    fun grab(glass: Rect) = Rect(glass.left - margin, glass.top, glass.right + margin, glass.bottom)

    companion object {
        val PAD = 16.dp
        val LABEL_GAP = 8.dp
        val LABEL = 17.sp
        val RINGER_GAP = 14.dp
        val RINGER = 46.dp
        val ACTION_GAP = 10.dp
        val ACTION = 44.dp
    }
}
