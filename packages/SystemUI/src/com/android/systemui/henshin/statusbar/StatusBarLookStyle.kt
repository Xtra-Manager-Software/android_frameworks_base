/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.statusbar

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** The [StatusBarLook] as Compose sees it. */

/** The style of the time. */
fun StatusBarLook.clockStyle(base: TextStyle): TextStyle =
    base.copy(
        fontWeight = FontWeight(clockWeight),
        fontSize = clockSizeSp.sp,
        letterSpacing = clockLetterSpacingEm.em,
    )

/** The style of the percent next to the battery. */
fun StatusBarLook.percentStyle(base: TextStyle): TextStyle =
    base.copy(fontWeight = FontWeight(batteryPercentWeight))
