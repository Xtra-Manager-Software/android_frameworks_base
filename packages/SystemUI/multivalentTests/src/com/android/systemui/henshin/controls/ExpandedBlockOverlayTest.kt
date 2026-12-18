/*
 * Copyright (C) 2026 The Android Open Source Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.controls

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.systemui.henshin.volume.HenshinGlass
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ExpandedBlockOverlayTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun outsideTap_closesExpandedContent() {
        var state by mutableStateOf<ExpandedBlockState>(ExpandedBlockState.Open("media"))
        rule.setContent {
            Box(Modifier.fillMaxSize()) {
                ExpandedBlockOverlay(
                    state = state,
                    sourceBounds = Rect(20f, 20f, 80f, 80f),
                    glass = testGlass(),
                    onClose = { state = state.close().closed("media") },
                    content = { androidx.compose.material3.Text("Expanded media") },
                )
            }
        }

        rule.onNodeWithTag("henshin_expanded_content").assertExists()
        rule.onNodeWithTag("henshin_expanded_scrim").performTouchInput {
            click(Offset(1f, 1f))
        }
        assertContentCloses()
    }

    @Test
    fun tapOnEmptyCardArea_doesNotCloseExpandedContent() {
        var state by mutableStateOf<ExpandedBlockState>(ExpandedBlockState.Open("media"))
        rule.setContent {
            ExpandedBlockOverlay(
                state = state,
                sourceBounds = Rect(20f, 20f, 80f, 80f),
                glass = testGlass(),
                onClose = { state = state.close().closed("media") },
                isContentAllowed = true,
                paneTitle = "Media player",
                content = { Box(Modifier.fillMaxSize().testTag("empty_card_area")) },
            )
        }

        rule.onNodeWithTag("empty_card_area").performTouchInput { click(center) }

        rule.onNodeWithTag("henshin_expanded_content").assertExists()
        rule.runOnIdle { assertEquals(ExpandedBlockState.Open("media"), state) }
    }

    @Test
    fun listInsideExpandedCard_remainsScrollable() {
        val scrollState = androidx.compose.foundation.ScrollState(0)
        rule.setContent {
            ExpandedBlockOverlay(
                state = ExpandedBlockState.Open("media"),
                sourceBounds = Rect(20f, 20f, 80f, 80f),
                glass = testGlass(),
                onClose = {},
                isContentAllowed = true,
                paneTitle = "Media player",
                content = {
                    Column(Modifier.fillMaxSize().verticalScroll(scrollState)) {
                        repeat(20) { Box(Modifier.fillMaxWidth().height(64.dp)) }
                    }
                },
            )
        }

        rule.onNodeWithTag("henshin_expanded_content").performTouchInput { swipeUp() }

        rule.runOnIdle { assert(scrollState.value > 0) }
    }

    @Test
    fun cancel_resetsSharedAnimationProgress() {
        val controller = ExpandedBlockController()
        controller.open("media")
        controller.setAnimationProgress(.7f)

        controller.cancel()

        assertEquals(0f, controller.animationProgress, 0f)
    }

    @Test
    fun openingState_rendersContentDuringExpansion() {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            ExpandedBlockOverlay(
                state = ExpandedBlockState.Opening("media"),
                sourceBounds = Rect(20f, 20f, 80f, 80f),
                glass = testGlass(),
                onClose = {},
                content = { androidx.compose.material3.Text("Expanded media") },
            )
        }

        rule.mainClock.advanceTimeBy(100)

        rule.onNodeWithTag("henshin_expanded_content").assertExists()
    }

    @Test
    fun back_closesExpandedContent() {
        var state by mutableStateOf<ExpandedBlockState>(ExpandedBlockState.Open("media"))
        rule.setContent {
            Box(Modifier.fillMaxSize()) {
                ExpandedBlockOverlay(
                    state = state,
                    sourceBounds = Rect(20f, 20f, 80f, 80f),
                    glass = testGlass(),
                    onClose = { state = state.close().closed("media") },
                    isContentAllowed = true,
                    paneTitle = "Media player",
                    content = { androidx.compose.material3.Text("Expanded media") },
                )
            }
        }

        rule.onNodeWithTag("henshin_expanded_content").assertExists()
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        assertContentCloses()
    }

    @Test
    fun sceneCancellation_closesExpandedContent() {
        var state by mutableStateOf<ExpandedBlockState>(ExpandedBlockState.Open("media"))
        rule.setContent {
            Box(Modifier.fillMaxSize()) {
                ExpandedBlockOverlay(
                    state = state,
                    sourceBounds = Rect(20f, 20f, 80f, 80f),
                    glass = testGlass(),
                    onClose = { state = ExpandedBlockState.Closed },
                    isContentAllowed = true,
                    paneTitle = "Media player",
                    content = { androidx.compose.material3.Text("Expanded media") },
                )
            }
        }
        rule.onNodeWithTag("henshin_expanded_content").assertExists()

        rule.runOnIdle { state = ExpandedBlockState.Closed }

        rule.onNodeWithTag("henshin_expanded_content").assertDoesNotExist()
    }

    @Test
    fun sourceRemoved_cancelsExpandedContent() {
        var sourceAvailable by mutableStateOf(true)
        var state by mutableStateOf<ExpandedBlockState>(ExpandedBlockState.Open("media"))
        rule.setContent {
            Box(Modifier.fillMaxSize()) {
                if (sourceAvailable) Box(Modifier.size(48.dp).testTag("source_block"))
                ExpandedBlockOverlay(
                    state = state,
                    sourceBounds = Rect(20f, 20f, 80f, 80f).takeIf { sourceAvailable },
                    glass = testGlass(),
                    onClose = { state = ExpandedBlockState.Closed },
                    content = { androidx.compose.material3.Text("Expanded media") },
                )
            }
        }
        rule.onNodeWithTag("henshin_expanded_content").assertExists()

        rule.runOnIdle { sourceAvailable = false }

        rule.onNodeWithTag("henshin_expanded_content").assertDoesNotExist()
        rule.runOnIdle { org.junit.Assert.assertEquals(ExpandedBlockState.Closed, state) }
    }

    @Test
    fun expandedOverlayOutsideScrollableParent_doesNotCrash() {
        rule.setContent {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                Box(Modifier.height(1_200.dp))
                Box {
                    ExpandedBlockOverlay(
                        state = ExpandedBlockState.Open("media"),
                        sourceBounds = Rect(20f, 20f, 80f, 80f),
                        glass = testGlass(),
                        onClose = {},
                        isContentAllowed = true,
                        paneTitle = "Media player",
                        content = { androidx.compose.material3.Text("Expanded media") },
                    )
                }
            }
        }

        rule.onNodeWithTag("henshin_expanded_content").assertExists()
    }

    private fun assertContentCloses() {
        rule.waitUntil(timeoutMillis = 2_000) {
            rule.onAllNodesWithTag("henshin_expanded_content").fetchSemanticsNodes().isEmpty()
        }
    }

    private fun testGlass() =
        HenshinGlass.of(isNight = true, isBlurred = false, intensity = 50, isSolid = true)
}
