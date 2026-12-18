/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.controls

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.compose.ui.graphics.painter.rememberDrawablePainter
import com.android.systemui.bluetooth.qsdialog.DeviceItem
import com.android.systemui.henshin.volume.HenshinGlass
import com.android.systemui.res.R

/**
 * The Bluetooth block in the shared expanded card. The view model lives exactly as long as this
 * content, so the devices are only fetched while the card is shown.
 */
@Composable
internal fun ExpandedBluetoothContent(
    factory: ExpandedBluetoothViewModel.Factory,
    glass: HenshinGlass,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val viewModel = remember(factory, scope) { factory.create(scope) }
    ExpandedBluetoothContent(viewModel, glass, modifier)
}

@Composable
internal fun ExpandedBluetoothContent(
    viewModel: ExpandedBluetoothViewModel,
    glass: HenshinGlass,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    BoxWithConstraints(modifier) {
        val cardWidth = maxWidth.coerceAtMost(420.dp)
        val cardHeight = maxHeight.coerceAtMost(520.dp)
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.size(cardWidth, cardHeight).padding(16.dp),
        ) {
            Line(
                stringResource(R.string.quick_settings_bluetooth_label),
                glass.ink,
                20.sp,
                FontWeight.SemiBold,
                Modifier.semantics { heading() },
            )
            SwitchRow(
                label = stringResource(R.string.turn_on_bluetooth),
                isOn = state.isEnabled,
                enabled = state.isAvailable,
                glass = glass,
                onClick = viewModel::onToggle,
            )
            Box(Modifier.weight(1f).fillMaxWidth()) {
                val message =
                    when {
                        !state.isAvailable -> R.string.henshin_bluetooth_unavailable
                        state.isLocked -> R.string.henshin_unlock_devices
                        !state.isEnabled -> R.string.bt_is_off
                        state.devices.isEmpty() ->
                            R.string.quick_settings_bluetooth_detail_empty_text
                        else -> null
                    }
                if (message != null) {
                    CardMessage(stringResource(message), glass)
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(state.devices, key = { it.cachedBluetoothDevice.address }) { item ->
                            DeviceRow(item, glass, viewModel)
                        }
                    }
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                val unlockedOn = !state.isLocked && state.isEnabled
                if (unlockedOn && state.showSeeAll) {
                    CardButton(
                        stringResource(R.string.see_all_bluetooth_devices),
                        glass,
                        Modifier.weight(1f),
                        viewModel::openSeeAll,
                    )
                }
                if (unlockedOn) {
                    CardButton(
                        stringResource(R.string.pair_new_bluetooth_devices),
                        glass,
                        Modifier.weight(1f),
                        viewModel::pairNewDevice,
                    )
                }
                CardButton(
                    stringResource(R.string.henshin_settings),
                    glass,
                    Modifier.weight(1f),
                    viewModel::openSettings,
                )
            }
        }
    }
}

@Composable
private fun DeviceRow(
    item: DeviceItem,
    glass: HenshinGlass,
    viewModel: ExpandedBluetoothViewModel,
) {
    val ground by
        animateColorAsState(if (item.isActive) glass.accent else glass.well, label = "btDevice")
    val ink = if (item.isActive) Color.White else glass.ink
    val soft = if (item.isActive) Color.White.copy(alpha = .8f) else glass.soft
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier =
            Modifier.fillMaxWidth()
                .heightIn(min = 56.dp)
                .block(glass) { ground }
                .clickable(
                    enabled = item.isEnabled,
                    role = Role.Button,
                    onClick = { viewModel.onDeviceClick(item) },
                )
                .semantics { if (!item.isEnabled) disabled() }
                .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
    ) {
        item.iconWithDescription?.let { (drawable, description) ->
            Icon(rememberDrawablePainter(drawable), description, Modifier.size(26.dp), ink)
        }
        Column(Modifier.weight(1f)) {
            Line(item.deviceName, ink, 15.sp, FontWeight.Medium, lines = 2)
            if (item.connectionSummary.isNotEmpty()) {
                Line(item.connectionSummary, soft, 13.sp, lines = 2)
            }
        }
        if (item.actionIconRes != -1) {
            val description =
                if (item.actionIconAccessibilityLabelRes != -1) {
                    stringResource(item.actionIconAccessibilityLabelRes)
                } else {
                    item.actionAccessibilityLabel
                }
            Box(
                contentAlignment = Alignment.Center,
                modifier =
                    Modifier.size(48.dp)
                        .clickable(role = Role.Button) { viewModel.onActionIconClick(item) }
                        .semantics { contentDescription = description },
            ) {
                Icon(painterResource(item.actionIconRes), null, Modifier.size(22.dp), ink)
            }
        }
    }
}

/** A row that switches something on and off, with the look of the other blocks. */
@Composable
internal fun SwitchRow(
    label: String,
    isOn: Boolean,
    enabled: Boolean,
    glass: HenshinGlass,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ground by animateColorAsState(if (isOn) glass.accent else glass.well, label = "switch")
    val ink =
        when {
            isOn -> Color.White
            !enabled -> glass.ink.copy(alpha = .38f)
            else -> glass.ink
        }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .block(glass) { ground }
                .clickable(enabled = enabled, role = Role.Switch, onClick = onClick)
                .semantics {
                    contentDescription = label
                    toggleableState = ToggleableState(isOn)
                    if (!enabled) disabled()
                }
                .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Line(label, ink, 15.sp, FontWeight.Medium, Modifier.weight(1f), lines = 2)
    }
}

/** A short text in place of a list, read out when it changes. */
@Composable
internal fun CardMessage(text: String, glass: HenshinGlass) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.fillMaxSize().semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Line(text, glass.soft, 15.sp, lines = 3, align = TextAlign.Center)
    }
}

/** A button at the bottom of an expanded card. */
@Composable
internal fun CardButton(
    text: String,
    glass: HenshinGlass,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .heightIn(min = 48.dp)
                .block(glass) { glass.well }
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        Line(text, glass.ink, 14.sp, FontWeight.Medium, lines = 2, align = TextAlign.Center)
    }
}
