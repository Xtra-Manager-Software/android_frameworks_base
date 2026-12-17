/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.notifications

import android.text.format.DateFormat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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

/** The time above the notifications, with the day beside it or [isStacked] below it. */
@Composable
fun HenshinClock(
    now: Date,
    glass: HenshinGlass,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isStacked: Boolean = false,
) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val is24 = DateFormat.is24HourFormat(context)
    val (time, day, date) =
        remember(locale, is24) {
            fun format(skeleton: String) =
                SimpleDateFormat(
                    DateFormat.getBestDateTimePattern(locale, skeleton).replace("a", "").trim(),
                    locale,
                )
            Triple(format(if (is24) "Hm" else "hm"), format("EEEE"), format("dMMMM"))
        }
    val area =
        modifier
            .clickable(
                interactionSource = null,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics(mergeDescendants = true) {}
            .padding(vertical = 6.dp)
    // It is large enough for everyone, and must leave room for the day.
    val size = with(LocalDensity.current) { 58.dp.toSp() }
    val large = @Composable { Text(time.format(now), glass.ink, size, FontWeight.Medium) }
    val small =
        @Composable {
            Text(day.format(now), glass.ink, 16.sp, FontWeight.SemiBold)
            Text(date.format(now), glass.soft, 14.sp, FontWeight.Medium)
        }
    if (isStacked) {
        Column(area) {
            large()
            small()
        }
    } else {
        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = area,
        ) {
            large()
            Column { small() }
        }
    }
}

@Composable
private fun Text(text: String, color: Color, size: TextUnit, weight: FontWeight) =
    BasicText(
        text,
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
