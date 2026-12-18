/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.controls

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.android.systemui.henshin.volume.HenshinGlass
import com.android.systemui.qs.panels.ui.compose.TileListener
import com.android.systemui.res.R

/** What an expanded card shows. */
enum class ExpandedBlockKind {
    MEDIA,
    BRIGHTNESS,
    VOLUME,
    WIFI,
    BLUETOOTH,
}

/**
 * The kind of card that the block [blockId] opens, or null when it opens none.
 *
 * The ids are `grid:<block>`, `grid:links:<tile spec>` and `quick:<block>`.
 */
fun expandedBlockKind(blockId: String): ExpandedBlockKind? =
    when (blockId.substringAfter(':').removePrefix("links:")) {
        ControlsLayout.MEDIA -> ExpandedBlockKind.MEDIA
        ControlsLayout.BRIGHTNESS -> ExpandedBlockKind.BRIGHTNESS
        ControlsLayout.VOLUME -> ExpandedBlockKind.VOLUME
        "wifi",
        "internet" -> ExpandedBlockKind.WIFI
        "bt",
        "bluetooth" -> ExpandedBlockKind.BLUETOOTH
        else -> null
    }

/**
 * Whether the card of [blockId] may show over the lock screen. Every card may: the Wi-Fi and the
 * Bluetooth cards look for nothing and show no name while the device is locked.
 */
fun isExpandedContentAllowed(blockId: String): Boolean = expandedBlockKind(blockId) != null

/** The title that accessibility services read for the card of [blockId]. */
@Composable
fun expandedPaneTitle(blockId: String): String =
    when (expandedBlockKind(blockId)) {
        ExpandedBlockKind.MEDIA -> stringResource(R.string.henshin_block_media)
        ExpandedBlockKind.BRIGHTNESS -> stringResource(R.string.henshin_block_brightness)
        ExpandedBlockKind.VOLUME -> stringResource(R.string.henshin_block_volume)
        ExpandedBlockKind.WIFI -> stringResource(R.string.quick_settings_wifi_label)
        ExpandedBlockKind.BLUETOOTH -> stringResource(R.string.quick_settings_bluetooth_label)
        null -> stringResource(R.string.henshin_block_links)
    }

/**
 * The content of the expanded card of [blockId], for the slot of [ExpandedBlockOverlayHost].
 *
 * Everything a card subscribes to lives as long as this content: the overlay leaves the
 * composition when the card is closed, which cancels the scopes made here.
 */
@Composable
fun ExpandedBlockContent(
    blockId: String,
    viewModel: HenshinControlsViewModel,
    glass: HenshinGlass,
    modifier: Modifier = Modifier,
) {
    when (expandedBlockKind(blockId)) {
        ExpandedBlockKind.MEDIA -> ExpandedMediaContent(viewModel.mediaFactory, glass, modifier)
        ExpandedBlockKind.BRIGHTNESS -> {
            DisposableEffect(viewModel) {
                viewModel.setBrightnessExpanded(true)
                onDispose { viewModel.setBrightnessExpanded(false) }
            }
            val darkTheme = viewModel.darkTheme
            val nightLight = viewModel.nightLight
            TileListener(listOfNotNull(darkTheme, nightLight)) { true }
            ExpandedBrightnessContent(viewModel.brightness, darkTheme, nightLight, glass, modifier)
        }
        ExpandedBlockKind.VOLUME -> {
            val scope = rememberCoroutineScope()
            val volume =
                remember(viewModel, scope) { viewModel.expandedVolumeFactory.create(scope) }
            ExpandedVolumeContent(viewModel.volume, volume, glass, modifier)
        }
        ExpandedBlockKind.WIFI ->
            ExpandedWifiContent(viewModel.expandedWifiFactory, glass, modifier)
        ExpandedBlockKind.BLUETOOTH ->
            ExpandedBluetoothContent(viewModel.expandedBluetoothFactory, glass, modifier)
        null -> Unit
    }
}
