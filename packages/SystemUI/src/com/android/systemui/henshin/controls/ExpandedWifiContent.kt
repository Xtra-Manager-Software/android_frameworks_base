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
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.compose.ui.graphics.painter.rememberDrawablePainter
import com.android.systemui.henshin.volume.HenshinGlass
import com.android.systemui.qs.tiles.dialog.HenshinWifiNetwork
import com.android.systemui.qs.tiles.dialog.InternetDetailsHolder
import com.android.systemui.res.R

/**
 * The Wi-Fi block in the shared expanded card. The holder lives exactly as long as this content,
 * so networks are only looked for while the card is shown and the screen is unlocked.
 */
@Composable
internal fun ExpandedWifiContent(
    factory: InternetDetailsHolder.Factory,
    glass: HenshinGlass,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val holder = remember(factory, scope) { factory.create(scope) }
    ExpandedWifiContent(holder, glass, modifier)
}

@Composable
internal fun ExpandedWifiContent(
    holder: InternetDetailsHolder,
    glass: HenshinGlass,
    modifier: Modifier = Modifier,
) {
    val state by holder.state.collectAsStateWithLifecycle()
    BoxWithConstraints(modifier) {
        val cardWidth = maxWidth.coerceAtMost(420.dp)
        val cardHeight = maxHeight.coerceAtMost(520.dp)
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.size(cardWidth, cardHeight).padding(16.dp),
        ) {
            Line(
                stringResource(R.string.quick_settings_wifi_label),
                glass.ink,
                20.sp,
                FontWeight.SemiBold,
                Modifier.semantics { heading() },
            )
            SwitchRow(
                label = stringResource(R.string.turn_on_wifi),
                isOn = state.isEnabled,
                enabled = state.canChangeWifiState,
                glass = glass,
                onClick = { holder.setWifiEnabled(!state.isEnabled) },
            )
            Box(Modifier.weight(1f).fillMaxWidth()) {
                val message =
                    when {
                        !state.isEnabled -> R.string.wifi_is_off
                        state.isLocked -> R.string.henshin_unlock_networks
                        !state.canConfigWifi -> R.string.quick_settings_networks_unavailable
                        state.networks.isNotEmpty() -> null
                        state.isScanning -> R.string.wifi_empty_list_wifi_on
                        else -> R.string.henshin_wifi_none
                    }
                if (message != null) {
                    CardMessage(stringResource(message), glass)
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(state.networks, key = { it.key }) { network ->
                            NetworkRow(network, glass, holder)
                        }
                    }
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (!state.isLocked && state.hasMore) {
                    CardButton(
                        stringResource(R.string.see_all_networks),
                        glass,
                        Modifier.weight(1f),
                        holder::openSettings,
                    )
                }
                CardButton(
                    stringResource(R.string.henshin_settings),
                    glass,
                    Modifier.weight(1f),
                    holder::openSettings,
                )
            }
        }
    }
}

@Composable
private fun NetworkRow(
    network: HenshinWifiNetwork,
    glass: HenshinGlass,
    holder: InternetDetailsHolder,
) {
    val ground by
        animateColorAsState(
            if (network.isConnected) glass.accent else glass.well,
            label = "wifiNetwork",
        )
    val ink = if (network.isConnected) Color.White else glass.ink
    val soft = if (network.isConnected) Color.White.copy(alpha = .8f) else glass.soft
    // The icon only changes with the strength or the state, not with every scan.
    val icon =
        remember(network.key, network.level, network.isConnected) { holder.icon(network) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier =
            Modifier.fillMaxWidth()
                .heightIn(min = 56.dp)
                .block(glass) { ground }
                .clickable(
                    enabled = network.isEnabled,
                    role = Role.Button,
                    onClick = { holder.onNetworkClick(network) },
                )
                .semantics { if (!network.isEnabled) disabled() }
                .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        if (icon != null) {
            Icon(rememberDrawablePainter(icon), null, Modifier.size(24.dp), ink)
        }
        Column(Modifier.weight(1f)) {
            Line(network.title, ink, 15.sp, FontWeight.Medium, lines = 2)
            if (network.summary.isNotEmpty()) {
                Line(network.summary, soft, 13.sp, lines = 2)
            }
        }
        if (network.isConnected) {
            Icon(painterResource(R.drawable.ic_settings_24dp), null, Modifier.size(20.dp), ink)
        } else if (network.isSecured) {
            val lock = painterResource(R.drawable.ic_friction_lock_closed)
            Icon(lock, null, Modifier.size(20.dp), soft)
        }
    }
}
