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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import com.android.systemui.brightness.ui.viewmodel.BrightnessSliderViewModel
import com.android.systemui.henshin.shade.PanelPull
import com.android.systemui.henshin.volume.HenshinGlass
import com.android.systemui.qs.panels.ui.compose.TileListener
import com.android.systemui.qs.panels.ui.viewmodel.TileViewModel
import com.android.systemui.res.R

private val SPACE = 12.dp
private val CARD = 72.dp
private val BAR = 56.dp
/** How many tiles are in the line. */
private const val TILES = 5

/**
 * The most needed controls above the notifications of the one panel: two connections, the first
 * tiles of the user and the brightness.
 *
 * @param pull how far the panel is open
 */
@Composable
fun HenshinQuickControls(
    viewModel: HenshinControlsViewModel,
    glass: HenshinGlass,
    isListening: () -> Boolean,
    modifier: Modifier = Modifier,
    pull: () -> Float = { 1f },
) {
    val wifi = viewModel.wifi
    val cellular = viewModel.cellular
    val bluetooth = viewModel.bluetooth
    val tiles = viewModel.firstTiles
    TileListener(listOfNotNull(wifi, cellular, bluetooth) + tiles, isListening)
    Column(verticalArrangement = Arrangement.spacedBy(SPACE), modifier = modifier) {
        Line(pull, 0f) {
            if (wifi != null) LinkCard(wifi, glass)
            MobileCard(cellular, bluetooth, glass)
        }
        if (tiles.isNotEmpty()) {
            Line(pull, .2f) {
                for (tile in tiles) key(tile.spec) {
                    Box(Modifier.weight(1f).aspectRatio(1f)) {
                        TileBlock(
                            tile,
                            ControlSize(ControlsLayout.CELL, ControlsLayout.CELL),
                            glass,
                        )
                    }
                }
                repeat(TILES - tiles.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        Line(pull, .4f) {
            Box(Modifier.weight(1f).height(BAR)) {
                BrightnessBlock(viewModel.brightness, ControlSize(ControlsLayout.COLUMNS, 2), glass)
            }
            AutoButton(viewModel.brightness, glass)
        }
    }
}

/** They come out of the status bar one after the other. */
@Composable
private fun Line(pull: () -> Float, at: Float, content: @Composable RowScope.() -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(SPACE),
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

@Composable
private fun RowScope.LinkCard(tile: TileViewModel, glass: HenshinGlass) {
    Box(Modifier.weight(1f).height(CARD)) {
        TileBlock(tile, ControlSize(2 * ControlsLayout.CELL, ControlsLayout.CELL), glass)
    }
}

/** The mobile data, or Bluetooth as long as there is no SIM for it. */
@Composable
private fun RowScope.MobileCard(
    cellular: TileViewModel?,
    bluetooth: TileViewModel?,
    glass: HenshinGlass,
) {
    val isOff = cellular?.let { rememberTileState(it).first.isOff } ?: true
    val tile = (if (isOff) bluetooth ?: cellular else cellular) ?: return
    key(tile.spec) { LinkCard(tile, glass) }
}

@Composable
private fun AutoButton(viewModel: BrightnessSliderViewModel, glass: HenshinGlass) {
    val isOn = viewModel.autoMode
    val name = stringResource(R.string.henshin_auto_brightness)
    val ground by animateColorAsState(if (isOn) glass.accent else glass.block, label = "auto")
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier.size(BAR)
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
