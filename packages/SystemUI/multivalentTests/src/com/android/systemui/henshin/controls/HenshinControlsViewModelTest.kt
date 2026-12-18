/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.controls

import android.content.pm.UserInfo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SmallTest
import com.android.systemui.SysuiTestCase
import com.android.systemui.kosmos.Kosmos
import com.android.systemui.kosmos.runCurrent
import com.android.systemui.kosmos.runTest
import com.android.systemui.kosmos.testScope
import com.android.systemui.kosmos.useUnconfinedTestDispatcher
import com.android.systemui.lifecycle.activateIn
import com.android.systemui.plugins.qs.QSTile
import com.android.systemui.qs.FakeQSFactory
import com.android.systemui.qs.FakeQSTile
import com.android.systemui.qs.pipeline.data.repository.tileSpecRepository
import com.android.systemui.qs.pipeline.domain.interactor.currentTilesInteractor
import com.android.systemui.qs.pipeline.shared.TileSpec
import com.android.systemui.qs.qsTileFactory
import com.android.systemui.qs.tiles.base.ui.model.newQSTileFactory
import com.android.systemui.settings.fakeUserTracker
import com.android.systemui.testKosmos
import kotlinx.coroutines.cancelAndJoin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock

@SmallTest
@RunWith(AndroidJUnit4::class)
class HenshinControlsViewModelTest : SysuiTestCase() {

    private val created = mutableMapOf<String, MutableList<FakeQSTile>>()

    private val kosmos =
        testKosmos().useUnconfinedTestDispatcher().apply {
            fakeUserTracker.set(listOf(USER_INFO), 0)
            newQSTileFactory = mock()
            qsTileFactory = FakeQSFactory(::createFakeTile)
        }

    private val Kosmos.underTest by
        Kosmos.Fixture {
            henshinControlsViewModelFactory.create(testScope, ControlsPanel.SEPARATE)
        }

    private fun createFakeTile(spec: String): QSTile? {
        val tiles = created.getOrPut(spec) { mutableListOf() }
        val tile = FakeQSTile(USER_INFO.id, available = true)
        tile.state.label = "$spec-${tiles.size}"
        tiles += tile
        return tile
    }

    @Test
    fun brightnessClosed_withoutDarkOrNight_createsNoBrightnessTiles() =
        kosmos.runTest {
            val vm = underTest
            vm.activateIn(testScope)
            runCurrent()

            assertNull(vm.darkTheme)
            assertNull(vm.nightLight)
            assertNull(created["dark"])
            assertNull(created["night"])
        }

    @Test
    fun brightnessExpanded_createsDarkThemeAndNightLight() =
        kosmos.runTest {
            val vm = underTest
            vm.activateIn(testScope)
            runCurrent()

            vm.setBrightnessExpanded(true)
            runCurrent()

            assertNotNull(vm.darkTheme)
            assertNotNull(vm.nightLight)
            assertEquals("dark", vm.darkTheme?.spec?.spec)
            assertEquals("night", vm.nightLight?.spec?.spec)
            assertEquals(1, created["dark"]?.size)
            assertEquals(1, created["night"]?.size)
        }

    @Test
    fun brightnessCollapsed_destroysBrightnessTilesAndClearsThem() =
        kosmos.runTest {
            val vm = underTest
            vm.activateIn(testScope)
            runCurrent()
            vm.setBrightnessExpanded(true)
            runCurrent()
            val darkTile = checkNotNull(created["dark"]).single()
            val nightTile = checkNotNull(created["night"]).single()
            assertFalse(darkTile.isDestroyed())
            assertFalse(nightTile.isDestroyed())

            vm.setBrightnessExpanded(false)
            runCurrent()

            assertNull(vm.darkTheme)
            assertNull(vm.nightLight)
            assertTrue(darkTile.isDestroyed())
            assertTrue(nightTile.isDestroyed())
        }

    @Test
    fun userDarkTile_isUsedWithoutExtraTile_orQsChanges() =
        kosmos.runTest {
            val interactor = currentTilesInteractor
            val specs = listOf(TileSpec.create("dark"), TileSpec.create("torch"))
            tileSpecRepository.setTiles(USER_INFO.id, specs)
            runCurrent()
            val vm = underTest
            vm.activateIn(testScope)
            runCurrent()

            val userTile =
                interactor.currentTiles.value.first { it.spec.spec == "dark" }.tile
            val before = interactor.currentTiles.value.map { it.spec }
            assertEquals(1, created["dark"]?.size)

            vm.setBrightnessExpanded(true)
            runCurrent()

            assertNotNull(vm.darkTheme)
            assertSame(userTile.state, vm.darkTheme?.currentState)
            assertEquals(1, created["dark"]?.size)
            assertNotNull(vm.nightLight)
            assertEquals(1, created["night"]?.size)
            assertEquals(before, interactor.currentTiles.value.map { it.spec })
            assertEquals(specs, interactor.currentTilesSpecs)
        }

    @Test
    fun deactivation_resetsBrightnessAndClearsExtraTiles() =
        kosmos.runTest {
            val vm = underTest
            val firstJob = vm.activateIn(testScope)
            runCurrent()
            vm.setBrightnessExpanded(true)
            runCurrent()
            assertNotNull(vm.darkTheme)
            assertNotNull(vm.tile("wifi"))
            val darkTile = checkNotNull(created["dark"]).single()

            firstJob.cancelAndJoin()
            runCurrent()

            assertNull(vm.darkTheme)
            assertNull(vm.nightLight)
            assertNull(vm.tile("wifi"))
            assertTrue(darkTile.isDestroyed())

            val secondJob = vm.activateIn(testScope)
            runCurrent()

            assertNull(vm.darkTheme)
            assertNull(vm.nightLight)
            assertEquals(1, created["dark"]?.size)
            secondJob.cancelAndJoin()
        }

    @Test
    fun expandedVolumeFactory_isAvailableFromKosmos() =
        kosmos.runTest {
            val vm = underTest

            assertNotNull(vm.expandedVolumeFactory)
        }

    private companion object {
        private const val USER_ID = 0
        private val USER_INFO = UserInfo().apply { id = USER_ID }
    }
}
