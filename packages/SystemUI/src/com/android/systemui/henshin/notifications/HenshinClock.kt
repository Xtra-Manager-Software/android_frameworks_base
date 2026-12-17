/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.notifications

import android.text.format.DateFormat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isUnspecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.systemui.henshin.volume.HenshinGlass
import java.text.SimpleDateFormat
import java.util.Date

/**
 * Visually continues the status bar clock down into the shade. The clock moves first, then grows;
 * the day and date follow below it.
 */
@Composable
fun HenshinClock(
    now: Date,
    glass: HenshinGlass,
    statusBarHeight: Int,
    pull: () -> Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val is24 = DateFormat.is24HourFormat(context)
    val (time, date) =
        remember(locale, is24) {
            fun format(skeleton: String) =
                SimpleDateFormat(
                    DateFormat.getBestDateTimePattern(locale, skeleton).replace("a", "").trim(),
                    locale,
                )
            format(if (is24) "Hm" else "hm") to format("EEEEdMMMM")
        }
    // Where the time is when nothing is pulled yet.
    var place by remember { mutableStateOf(Offset.Unspecified) }
    Column(
        modifier
            .clickable(
                interactionSource = null,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics(mergeDescendants = true) {}
    ) {
        // It is large enough for everyone.
        val size = with(LocalDensity.current) { TIME.toSp() }
        // Measure outside the transformed layer so a drag cannot move its own target.
        Box(
            Modifier.onGloballyPositioned {
                place = it.positionInWindow() + Offset(0f, it.size.height / 2f)
            }
        ) {
            Text(
                time.format(now),
                glass.ink,
                size,
                FontWeight.Medium,
                Modifier.graphicsLayer {
                    val part = pull().coerceIn(0f, 1f)
                    alpha = (part / .08f).coerceIn(0f, 1f)
                    if (part == 1f || place.isUnspecified) return@graphicsLayer
                    val small = SMALL.toPx() / TIME.toPx()
                    val scale = small + (1f - small) * clockPhase(part, .4f)
                    transformOrigin = TransformOrigin(0f, .5f)
                    scaleX = scale
                    scaleY = scale
                    translationX = (START.toPx() - place.x) * (1f - part)
                    translationY = (statusBarHeight / 2f - place.y) * (1f - part)
                },
            )
        }
        Text(
            date.format(now),
            glass.soft,
            15.sp,
            FontWeight.Medium,
            Modifier.graphicsLayer {
                val part = clockPhase(pull(), .6f)
                alpha = part
                translationY = -(1f - part) * 28.dp.toPx()
            },
        )
    }
}

/** Keeps a reversed drag on the same path, with no separate animation to catch up. */
private fun clockPhase(pull: Float, start: Float): Float {
    val part = ((pull - start) / (1f - start)).coerceIn(0f, 1f)
    return part * part * (3f - 2f * part)
}

private val TIME = 46.dp
/** The time in the status bar. */
private val SMALL = 14.sp
private val START = 24.5.dp

@Composable
private fun Text(
    text: String,
    color: Color,
    size: TextUnit,
    weight: FontWeight,
    modifier: Modifier,
) =
    BasicText(
        text,
        modifier,
        style =
            MaterialTheme.typography.labelLarge.copy(
                fontSize = size,
                lineHeight = size * 1.2f,
                fontWeight = weight,
                letterSpacing = 0.sp,
            ),
        color = { color },
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
