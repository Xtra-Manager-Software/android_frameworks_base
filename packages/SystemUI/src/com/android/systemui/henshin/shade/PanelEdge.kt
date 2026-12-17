/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.shade

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp

/**
 * Lets this fade where a list cuts it off at the top, as the notifications do, see
 * [com.android.systemui.henshin.glass.HenshinFade].
 *
 * @param edge where the list begins, in the pixels of this.
 * @param hidden how many pixels are above that. With none nothing fades and nothing is clipped.
 */
fun Modifier.fadeAtTop(edge: () -> Float = { 0f }, hidden: Density.() -> Float): Modifier =
    graphicsLayer {
            clip = hidden() > 0f
            compositingStrategy =
                if (clip) CompositingStrategy.Offscreen else CompositingStrategy.Auto
        }
        .drawWithContent {
            drawContent()
            val length = 36.dp.toPx()
            val part = (hidden() / length).coerceIn(0f, 1f)
            val top = edge()
            if (part == 0f || top >= size.height) return@drawWithContent
            drawRect(
                Brush.verticalGradient(
                    listOf(Color.Black.copy(alpha = 1f - part), Color.Black),
                    startY = top,
                    endY = top + length,
                ),
                topLeft = Offset(0f, top),
                size = Size(size.width, length),
                blendMode = BlendMode.DstIn,
            )
        }

/**
 * Lets the player come out with the cards below it, which move as far. Both leave the controls or
 * the time above them alone.
 *
 * @param at where the player is in the panel, see [PanelPull.part].
 * @param visible how much is left of it while something else takes its place.
 */
fun Modifier.pullPlayer(pull: () -> Float, at: Float, visible: () -> Float = { 1f }): Modifier =
    fadeAtTop { (1f - pull()) * PanelPull.CARDS.toPx() }
        .graphicsLayer {
            alpha = PanelPull.part(pull(), at).coerceIn(0f, 1f) * visible()
            translationY = (pull() - 1f) * PanelPull.CARDS.toPx()
        }
