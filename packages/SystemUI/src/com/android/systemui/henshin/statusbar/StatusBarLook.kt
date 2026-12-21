/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.statusbar

/**
 * The measures of the status bar of a [StatusBarStyle]: the text of the time, the space between
 * icons, and the shape around the battery. Kept free of Android, so that it can be tested on the
 * host.
 */
data class StatusBarLook(
    /** The weight of the time, as Compose's [androidx.compose.ui.text.font.FontWeight] numbers. */
    val clockWeight: Int = 500,
    /** The size of the time, in sp. */
    val clockSizeSp: Float = 14f,
    /** The space between the letters of the time, in em. */
    val clockLetterSpacingEm: Float = 0f,
    /** The space between the icons on the end side, in dp. */
    val iconSpacingDp: Float = 6f,
    /** Whether the battery has a pill behind it, as on iOS. */
    val batteryPill: Boolean = false,
    /** How much of the pill is drawn, 1 being all of it. */
    val batteryPillAlpha: Float = .16f,
    /** The weight of the percent next to the battery. */
    val batteryPercentWeight: Int = 500,
    /** Whether the percent is drawn inside the battery icon, as on iOS. */
    val batteryPercentInside: Boolean = false,
    /** Whether the HenshinOS signature drawables and Liquid Capsule battery are active. */
    val henshinSignature: Boolean = false,
    /** Whether the clock keeps the stock Android typography instead of overriding it. */
    val useSystemClockDefaults: Boolean = false,
) {
    companion object {
        /** HenshinOS signature: fluid rounded icons and tipless Liquid Capsule battery. */
        val Henshin =
            StatusBarLook(
                clockWeight = 500,
                clockSizeSp = 15f,
                clockLetterSpacingEm = -.01f,
                iconSpacingDp = 5f,
                batteryPill = false,
                batteryPillAlpha = 0f,
                batteryPercentWeight = 600,
                batteryPercentInside = false,
                henshinSignature = true,
            )

        /** Like iOS 27: a semibold time, tight icons and a solid capsule battery. */
        val Ios =
            StatusBarLook(
                clockWeight = 600,
                clockSizeSp = 15f,
                clockLetterSpacingEm = -.01f,
                iconSpacingDp = 3f,
                batteryPill = false,
                batteryPillAlpha = 0f,
                batteryPercentWeight = 600,
                batteryPercentInside = true,
            )

        /** Stock Android 17 defaults (displayed as "Android" in Settings). */
        val Oem =
            StatusBarLook(
                clockWeight = 400,
                clockSizeSp = 14f,
                clockLetterSpacingEm = 0f,
                iconSpacingDp = 6f,
                batteryPill = false,
                batteryPillAlpha = 0f,
                batteryPercentWeight = 400,
                batteryPercentInside = false,
                useSystemClockDefaults = true,
            )

        /** The look of [style]. */
        fun of(style: StatusBarStyle): StatusBarLook =
            when (style) {
                StatusBarStyle.Henshin -> Henshin
                StatusBarStyle.Ios -> Ios
                StatusBarStyle.Oem -> Oem
            }
    }
}
