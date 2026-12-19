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
    /** The default: one side for the time, one for the icons. */
    Henshin(0),
    /** Like iOS 27: the time on the left, thin text and a pill around the battery. */
    Ios(1),
    /** Like the OEM stock of ColorOS 17: bold time, thick icons. */
    Oem(2);

    companion object {
        /** Settings writes it, and SystemUI reads it. */
        const val KEY = "henshin_status_style"

        /** The style of [value], or [Henshin] when it is not one of them. */
        fun from(value: Int): StatusBarStyle =
            entries.firstOrNull { it.value == value } ?: Henshin
    }
}
