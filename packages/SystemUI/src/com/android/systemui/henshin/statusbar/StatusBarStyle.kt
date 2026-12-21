/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.statusbar

/**
 * How the status bar of HenshinOS looks. Settings writes the [value] under [KEY], and the status
 * bar reads it. Anything unknown is [Henshin], so that a value from a newer build never breaks
 * the bar.
 */
enum class StatusBarStyle(val value: Int) {
    /** HenshinOS signature style: rounded pebble-wedge signal with tucked label and Liquid Capsule battery. */
    Henshin(0),
    /** Like iOS: solid capsule battery with internal percent and rounded ascending bars. */
    Ios(1),
    /** Stock Android 17 appearance and default icon/clock placement. */
    Oem(2);

    companion object {
        /** Settings writes it, and SystemUI reads it. */
        const val KEY = "henshin_status_style"

        /** The style of [value], or [Henshin] when it is not one of them. */
        fun from(value: Int): StatusBarStyle =
            entries.firstOrNull { it.value == value } ?: Henshin
    }
}
