/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.statusbar

import org.junit.Assert.assertEquals
import org.junit.Test

class StatusBarStyleTest {
    @Test
    fun noChoice_isTheHenshinStyle() {
        assertEquals(StatusBarStyle.Henshin, StatusBarStyle.from(0))
    }

    @Test
    fun eachSavedNumber_isItsStyle() {
        assertEquals(StatusBarStyle.Henshin, StatusBarStyle.from(0))
        assertEquals(StatusBarStyle.Ios, StatusBarStyle.from(1))
        assertEquals(StatusBarStyle.Oem, StatusBarStyle.from(2))
    }

    @Test
    fun aNumberFromTheFuture_isTheHenshinStyle() {
        assertEquals(StatusBarStyle.Henshin, StatusBarStyle.from(3))
        assertEquals(StatusBarStyle.Henshin, StatusBarStyle.from(-1))
    }

    @Test
    fun eachStyle_hasItsOwnNumber() {
        assertEquals(0, StatusBarStyle.Henshin.value)
        assertEquals(1, StatusBarStyle.Ios.value)
        assertEquals(2, StatusBarStyle.Oem.value)
    }

    @Test
    fun aStyle_readsBackFromItsNumber() {
        for (style in StatusBarStyle.entries) {
            assertEquals(style, StatusBarStyle.from(style.value))
        }
    }
}
