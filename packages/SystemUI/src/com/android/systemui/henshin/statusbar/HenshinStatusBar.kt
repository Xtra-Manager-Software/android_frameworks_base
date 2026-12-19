/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.statusbar

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.android.systemui.clock.ui.composable.Clock
import com.android.systemui.clock.ui.viewmodel.ClockViewModel

/**
 * The row on the end side of the status bar: the status icons and the battery, with the spacing
 * of the [look].
 */
@Composable
fun HenshinEndSideRow(
    look: StatusBarLook,
    modifier: Modifier = Modifier,
    icons: @Composable RowScope.() -> Unit,
    battery: @Composable RowScope.() -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(look.iconSpacingDp.dp),
        modifier = modifier,
    ) {
        icons()
        battery()
    }
}

/** The time, in the style of the [look]. */
@Composable
fun HenshinClock(
    viewModel: ClockViewModel,
    look: StatusBarLook,
    textColor: Color,
    modifier: Modifier = Modifier,
    baseStyle: TextStyle = MaterialTheme.typography.bodyMedium,
) {
    Clock(
        clockViewModel = viewModel,
        textColor = textColor,
        modifier = modifier,
        textStyle = look.clockStyle(baseStyle),
    )
}

/** The pill around the battery, as on iOS. Draws nothing when the [look] has no pill. */
@Composable
fun HenshinBatteryPill(
    look: StatusBarLook,
    tint: Color,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val shape = RoundedCornerShape(percent = 50)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        modifier =
            modifier
                .then(
                    if (look.batteryPill) {
                        Modifier.background(
                            tint.copy(alpha = look.batteryPillAlpha),
                            shape,
                        )
                            .padding(horizontal = 6.dp, vertical = 1.dp)
                    } else {
                        Modifier
                    }
                ),
        content = content,
    )
}
