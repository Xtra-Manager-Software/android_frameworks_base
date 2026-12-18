/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.controls

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.android.systemui.brightness.ui.viewmodel.BrightnessSliderViewModel
import com.android.systemui.henshin.shade.PanelPull
import com.android.systemui.henshin.volume.HenshinGlass
import com.android.systemui.qs.panels.ui.compose.TileListener
import com.android.systemui.qs.panels.ui.viewmodel.TileViewModel
import com.android.systemui.res.R

/** The heights of the lines, and the [space] between them. */
private class Heights(val space: Dp, val card: Dp, val bar: Dp)

private val HIGH = Heights(12.dp, 72.dp, 56.dp)
private val LOW = Heights(10.dp, 64.dp, 48.dp)
/** A tile in the [LOW] lines. Otherwise it is as high as it is wide. */
private val LOW_TILE = 56.dp
/** How many tiles are in the line. */
private const val TILES = 5

/** The ids of the expanded cards that the quick controls open. */
private const val QUICK_WIFI = "quick:wifi"
private const val QUICK_BLUETOOTH = "quick:bluetooth"
private const val QUICK_BRIGHTNESS = "quick:${ControlsLayout.BRIGHTNESS}"
private const val QUICK_VOLUME = "quick:${ControlsLayout.VOLUME}"

/** The player beside the notifications of the combined panel, which opens the card of the media. */
internal const val QUICK_MEDIA = "quick:${ControlsLayout.MEDIA}"

/**
 * The most needed controls above the notifications of the one panel: two connections, the first
 * tiles of the user and the brightness.
 *
 * @param pull how far the panel is open
 * @param isLow whether they are beside the notifications, on a phone on its side. There is room for
 *   the volume then, which otherwise only the second pull has.
 */
@Composable
fun HenshinQuickControls(
    viewModel: HenshinControlsViewModel,
    glass: HenshinGlass,
    isListening: () -> Boolean,
    modifier: Modifier = Modifier,
    expansion: ExpandedBlockController,
    pull: () -> Float = { 1f },
    isLow: Boolean = false,
) {
    val heights = if (isLow) LOW else HIGH
    val wifi = viewModel.wifi
    val cellular = viewModel.cellular
    val bluetooth = viewModel.bluetooth
    val tiles = viewModel.firstTiles
    TileListener(listOfNotNull(wifi, cellular, bluetooth) + tiles, isListening)
    val isExpanded = expansion.state != ExpandedBlockState.Closed
    Column(
        verticalArrangement = Arrangement.spacedBy(heights.space),
        modifier =
            modifier.expandedFade(expansion).then(
                // The card is all there is to read while it is open.
                if (isExpanded) Modifier.semantics { hideFromAccessibility() } else Modifier
            ),
    ) {
        Line(pull, 0f) {
            if (wifi != null) LinkCard(wifi, glass, heights.card, expansion, QUICK_WIFI)
            MobileCard(cellular, bluetooth, glass, heights.card, expansion)
        }
        if (tiles.isNotEmpty()) {
            Line(pull, .2f) {
                for (tile in tiles) key(tile.spec) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.weight(1f)) {
                        Box(
                            if (isLow) Modifier.size(LOW_TILE)
                            else Modifier.fillMaxWidth().aspectRatio(1f)
                        ) {
                            TileBlock(
                                tile,
                                ControlSize(ControlsLayout.CELL, ControlsLayout.CELL),
                                glass,
                            )
                        }
                    }
                }
                repeat(TILES - tiles.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        Line(pull, .4f) {
            Box(
                Modifier.weight(1f)
                    .height(heights.bar)
                    .expandedSource(expansion, QUICK_BRIGHTNESS)
            ) {
                BrightnessBlock(
                    viewModel.brightness,
                    ControlSize(ControlsLayout.COLUMNS, 2),
                    glass,
                    onLongPress = { expansion.open(QUICK_BRIGHTNESS) },
                )
            }
            AutoButton(viewModel.brightness, glass, heights.bar)
        }
        if (isLow) {
            Line(pull, .6f) {
                Box(
                    Modifier.weight(1f)
                        .height(heights.bar)
                        .expandedSource(expansion, QUICK_VOLUME)
                ) {
                    VolumeBlock(
                        viewModel.volume,
                        ControlSize(ControlsLayout.COLUMNS, 2),
                        glass,
                        onLongPress = { expansion.open(QUICK_VOLUME) },
                    )
                }
            }
        }
    }
}

/** They come out of the status bar one after the other. */
@Composable
private fun Line(pull: () -> Float, at: Float, content: @Composable RowScope.() -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier.fillMaxWidth().graphicsLayer {
                val part = PanelPull.part(pull(), at)
                alpha = (part * 1.5f).coerceIn(0f, 1f)
                translationY = -(1f - part) * (40.dp.toPx() + 72.dp.toPx() * at)
            },
        content = content,
    )
}

/** A connection. The name and a long press open the card of [blockId]; the icon switches it. */
@Composable
private fun RowScope.LinkCard(
    tile: TileViewModel,
    glass: HenshinGlass,
    height: Dp,
    expansion: ExpandedBlockController,
    blockId: String?,
) {
    val open = blockId?.let { { expansion.open(it) } }
    Box(Modifier.weight(1f).height(height).expandedSource(expansion, blockId)) {
        TileBlock(
            tile,
            ControlSize(2 * ControlsLayout.CELL, ControlsLayout.CELL),
            glass,
            onNameClick = open,
            onLongPress = open,
        )
    }
}

/** The mobile data, or Bluetooth as long as there is no SIM for it. */
@Composable
private fun RowScope.MobileCard(
    cellular: TileViewModel?,
    bluetooth: TileViewModel?,
    glass: HenshinGlass,
    height: Dp,
    expansion: ExpandedBlockController,
) {
    val isOff = cellular?.let { rememberTileState(it).first.isOff } ?: true
    val tile = (if (isOff) bluetooth ?: cellular else cellular) ?: return
    // Only Bluetooth has a card. When the SIM comes back, the card of Bluetooth closes.
    val blockId = QUICK_BLUETOOTH.takeIf { tile === bluetooth }
    key(tile.spec) { LinkCard(tile, glass, height, expansion, blockId) }
}

@Composable
private fun AutoButton(viewModel: BrightnessSliderViewModel, glass: HenshinGlass, size: Dp) {
    val isOn = viewModel.autoMode
    val name = stringResource(R.string.henshin_auto_brightness)
    val ground by animateColorAsState(if (isOn) glass.accent else glass.block, label = "auto")
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier.size(size)
                .block(glass) { ground }
                .clickable(role = Role.Switch, onClick = viewModel::onIconClick)
                .semantics {
                    contentDescription = name
                    toggleableState = ToggleableState(isOn)
                },
    ) {
        Icon(
            painterResource(R.drawable.ic_qs_brightness_auto_on),
            null,
            Modifier.size(26.dp),
            if (isOn) Color.White else glass.ink,
        )
    }
}
