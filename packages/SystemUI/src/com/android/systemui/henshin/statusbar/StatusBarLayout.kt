/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.statusbar

/** Where the time sits. */
enum class ClockSide {
    Start,
    Center,
}

/** Where the battery sits on the end side. */
enum class BatteryPlace {
    /** After the status icons, as the bar has always been. */
    End,
    /** After the icons, outside them, as on iOS. */
    Outside,
}

/**
 * Where the parts of the status bar sit for a [StatusBarStyle], and how far they are from the
 * edges. Kept free of Android, so that it can be tested on the host.
 */
data class StatusBarLayout(
    val clockSide: ClockSide = ClockSide.Start,
    val batteryPlace: BatteryPlace = BatteryPlace.End,
    /** The space from each edge of the screen to the content, in dp. */
    val sideInsetDp: Float = 4f,
) {
    companion object {
        /** Where the time and the battery sit for [style]. */
        fun of(style: StatusBarStyle): StatusBarLayout =
            when (style) {
                StatusBarStyle.Henshin -> StatusBarLayout()
                StatusBarStyle.Ios ->
                    StatusBarLayout(
                        clockSide = ClockSide.Start,
                        batteryPlace = BatteryPlace.Outside,
                        sideInsetDp = 6f,
                    )
                StatusBarStyle.Oem ->
                    StatusBarLayout(
                        clockSide = ClockSide.Start,
                        batteryPlace = BatteryPlace.End,
                        sideInsetDp = 4f,
                    )
            }
    }
}
