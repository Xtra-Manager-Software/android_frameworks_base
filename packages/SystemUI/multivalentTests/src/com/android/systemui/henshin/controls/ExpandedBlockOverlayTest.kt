/*
 * Copyright (C) 2026 The Android Open Source Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.controls

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertDoesNotExist
import androidx.compose.ui.test.assertExists
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.dp
import com.android.systemui.henshin.volume.HenshinGlass
import org.junit.Rule
import org.junit.Test

class ExpandedBlockOverlayTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun outsideTap_closesExpandedContent() {
        var state by mutableStateOf(ExpandedBlockState.Open("media"))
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
        rule.onNodeWithTag("henshin_expanded_scrim").performClick()
        rule.onNodeWithTag("henshin_expanded_content").assertDoesNotExist()
    }

    @Test
    fun back_closesExpandedContent() {
        var state by mutableStateOf(ExpandedBlockState.Open("media"))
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
        rule.onRoot().performKeyInput { pressKey(Key.Back) }
        rule.onNodeWithTag("henshin_expanded_content").assertDoesNotExist()
    }

    @Test
    fun sourceRemoved_cancelsExpandedContent() {
        var sourceAvailable by mutableStateOf(true)
        var state by mutableStateOf(ExpandedBlockState.Open("media"))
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
    }

    private fun testGlass() =
        HenshinGlass.of(isNight = true, isBlurred = false, intensity = 50, isSolid = true)
}
