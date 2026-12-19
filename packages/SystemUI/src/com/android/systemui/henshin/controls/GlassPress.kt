/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.controls

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/**
 * The spring of a press, as the style asks. An elastic one is under-damped, so that it bounces
 * once when the finger is lifted.
 */
@Composable
private fun rememberPressScale(style: GlassStyle, targetScale: Float): Float {
    val damping = if (style.elastic) style.damping * .55f else style.damping
    val scale by
        animateFloatAsState(
            targetValue = targetScale,
            animationSpec = spring(stiffness = style.stiffness, dampingRatio = damping),
            label = "pressScale",
        )
    return scale
}

/** How a block answers a finger: it shrinks, sinks, and lights up, as the style asks. */
@Composable
fun Modifier.glassPress(
    style: GlassStyle,
    interactionSource: InteractionSource,
    shape: Shape,
): Modifier {
    val isPressed by interactionSource.collectIsPressedAsState()
    val appearance = style.pressAppearance(isPressed)
    val scale = rememberPressScale(style, appearance.scale)
    val reusablePath = remember { Path() }
    val sink by
        animateFloatAsState(
            targetValue = appearance.depth,
            animationSpec = spring(stiffness = style.stiffness, dampingRatio = style.damping),
            label = "pressDepth",
        )
    return this.graphicsLayer {
            scaleX = scale
            scaleY = scale
            translationY = sink.dp.toPx()
        }
        .drawWithContent {
            drawContent()
            if (!appearance.highlight) return@drawWithContent
            val outline = shape.createOutline(size, layoutDirection, this)
            val path =
                when (outline) {
                    is Outline.Rounded ->
                        reusablePath.apply {
                            rewind()
                            addRoundRect(outline.roundRect)
                        }
                    is Outline.Generic -> outline.path
                    is Outline.Rectangle ->
                        reusablePath.apply {
                            rewind()
                            addRect(outline.rect)
                        }
                }
            clipPath(path) { drawRect(Color.White.copy(alpha = .10f)) }
        }
}
