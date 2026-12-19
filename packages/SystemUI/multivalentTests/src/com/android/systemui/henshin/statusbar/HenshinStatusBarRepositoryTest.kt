/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.statusbar

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SmallTest
import com.android.systemui.SysuiTestCase
import com.android.systemui.kosmos.collectLastValue
import com.android.systemui.kosmos.runTest
import com.android.systemui.kosmos.testScope
import com.android.systemui.kosmos.useUnconfinedTestDispatcher
import com.android.systemui.shared.settings.data.repository.fakeSecureSettingsRepository
import com.android.systemui.testKosmos
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@SmallTest
@RunWith(AndroidJUnit4::class)
class HenshinStatusBarRepositoryTest : SysuiTestCase() {

    private val kosmos = testKosmos().useUnconfinedTestDispatcher()

    @Test
    fun nothingSaved_isTheHenshinStyle() =
        kosmos.runTest {
            val repository = HenshinStatusBarRepository(fakeSecureSettingsRepository)
            val style by collectLastValue(repository.style)

            assertEquals(StatusBarStyle.Henshin, style)
        }

    @Test
    fun aSavedStyle_isRead() =
        kosmos.runTest {
            fakeSecureSettingsRepository.setInt(StatusBarStyle.KEY, StatusBarStyle.Ios.value)
            val repository = HenshinStatusBarRepository(fakeSecureSettingsRepository)
            val style by collectLastValue(repository.style)

            assertEquals(StatusBarStyle.Ios, style)
        }

    @Test
    fun aChangedStyle_follows() =
        kosmos.runTest {
            val repository = HenshinStatusBarRepository(fakeSecureSettingsRepository)
            val style by collectLastValue(repository.style)
            assertEquals(StatusBarStyle.Henshin, style)

            fakeSecureSettingsRepository.setInt(StatusBarStyle.KEY, StatusBarStyle.Oem.value)

            assertEquals(StatusBarStyle.Oem, style)
        }

    @Test
    fun anUnknownNumber_isTheHenshinStyle() =
        kosmos.runTest {
            fakeSecureSettingsRepository.setInt(StatusBarStyle.KEY, 99)
            val repository = HenshinStatusBarRepository(fakeSecureSettingsRepository)
            val style by collectLastValue(repository.style)

            assertEquals(StatusBarStyle.Henshin, style)
        }
}
