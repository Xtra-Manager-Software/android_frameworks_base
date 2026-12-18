/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.qs.tiles.dialog

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.net.Network
import android.net.NetworkCapabilities
import android.provider.Settings
import android.text.Html
import android.telephony.ServiceState
import android.telephony.SignalStrength
import android.telephony.TelephonyDisplayInfo
import com.android.settingslib.wifi.WifiEnterpriseRestrictionUtils
import com.android.settingslib.wifi.WifiUtils
import com.android.systemui.dagger.qualifiers.Application
import com.android.systemui.keyguard.data.repository.KeyguardRepository
import com.android.systemui.plugins.ActivityStarter
import com.android.systemui.statusbar.connectivity.AccessPointController
import com.android.systemui.statusbar.pipeline.wifi.data.repository.WifiRepository
import com.android.wifitrackerlib.WifiEntry
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import javax.inject.Provider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * One Wi-Fi network of the expanded card. It is not a data class on purpose: nothing should
 * print the name of a network.
 */
class HenshinWifiNetwork
internal constructor(
    internal val entry: WifiEntry,
    val key: String,
    val title: String,
    val summary: String,
    val isConnected: Boolean,
    val isSecured: Boolean,
    val isEnabled: Boolean,
    val level: Int,
)

/** What the Wi-Fi block shows. While locked it holds no network at all. */
class HenshinWifiState(
    val isLocked: Boolean = true,
    val isEnabled: Boolean = false,
    val canConfigWifi: Boolean = false,
    val canChangeWifiState: Boolean = true,
    val isScanning: Boolean = false,
    val networks: List<HenshinWifiNetwork> = emptyList(),
    val hasMore: Boolean = false,
)

/**
 * The Wi-Fi of the Internet dialog for the expanded card of HenshinOS.
 *
 * It lives as long as [scope], which must be the scope of the card. A
 * [InternetDetailsContentController] of its own is started only while the screen is unlocked, and
 * stopped, with every network dropped, as soon as the keyguard shows or the card closes.
 */
class InternetDetailsHolder
@AssistedInject
constructor(
    @Assisted private val scope: CoroutineScope,
    @Application private val context: Context,
    private val controllerProvider: Provider<InternetDetailsContentController>,
    private val accessPointController: AccessPointController,
    private val wifiStateWorker: WifiStateWorker,
    wifiRepository: WifiRepository,
    keyguardRepository: KeyguardRepository,
    private val activityStarter: ActivityStarter,
) {
    private val networks = MutableStateFlow(NO_NETWORKS)
    private val isScanning = MutableStateFlow(false)
    private val isLocked: StateFlow<Boolean> = keyguardRepository.isKeyguardShowing
    private var controller: InternetDetailsContentController? = null

    val state: StateFlow<HenshinWifiState> =
        combine(isLocked, wifiRepository.isWifiEnabled, networks, isScanning) {
                locked,
                enabled,
                (list, more),
                scanning ->
                HenshinWifiState(
                    isLocked = locked,
                    isEnabled = enabled,
                    canConfigWifi = accessPointController.canConfigWifi(),
                    canChangeWifiState =
                        WifiEnterpriseRestrictionUtils.isChangeWifiStateAllowed(context),
                    isScanning = !locked && enabled && scanning,
                    networks = if (locked || !enabled) emptyList() else list,
                    hasMore = !locked && enabled && more,
                )
            }
            .stateIn(scope, SharingStarted.Eagerly, HenshinWifiState())

    init {
        scope.launch {
            isLocked.collectLatest { locked ->
                if (locked) {
                    clear()
                } else {
                    run()
                }
            }
        }
    }

    private suspend fun run(): Unit = coroutineScope {
        val canConfigWifi = accessPointController.canConfigWifi()
        val started = controllerProvider.get()
        controller = started
        try {
            started.onStart(Callback(), canConfigWifi, this)
            awaitCancellation()
        } finally {
            started.onStop()
            if (controller === started) controller = null
            clear()
        }
    }

    private fun clear() {
        networks.value = NO_NETWORKS
        isScanning.value = false
    }

    /** The icon of [network], made on the main thread like the one of the dialog. */
    fun icon(network: HenshinWifiNetwork): Drawable? =
        controller?.getWifiDrawable(network.entry)

    /** Switches the Wi-Fi as the switch of the Internet dialog does. */
    fun setWifiEnabled(enabled: Boolean) {
        if (!state.value.canChangeWifiState) return
        if (wifiStateWorker.isWifiEnabled != enabled) wifiStateWorker.setWifiEnabled(enabled)
    }

    /** Taps a network the way a row of the Internet dialog is tapped. */
    fun onNetworkClick(network: HenshinWifiNetwork) {
        if (state.value.isLocked) return
        val entry = network.entry
        when {
            network.isConnected -> openDetails(network.key)
            // A WEP network may need the admin to allow it, which only the settings can ask.
            entry.securityTypes.contains(WifiEntry.SECURITY_WEP) -> openSettings()
            entry.shouldEditBeforeConnect() -> {
                val intent =
                    WifiUtils.getWifiDialogIntent(entry.key, /* connectForCaller= */ true)
                        .addFlags(
                            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                        )
                activityStarter.startActivity(intent, /* dismissShade= */ false)
            }
            entry.canConnect() -> controller?.connect(entry)
            entry.isSaved -> openDetails(network.key)
        }
    }

    /** Opens the list of every network, asking to unlock first. */
    fun openSettings() {
        start(Intent(Settings.ACTION_NETWORK_PROVIDER_SETTINGS))
    }

    private fun openDetails(key: String) {
        start(WifiUtils.getWifiDetailsSettingsIntent(key))
    }

    private fun start(intent: Intent) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        activityStarter.postStartActivityDismissingKeyguard(intent, 0)
    }

    private inner class Callback : InternetDetailsContentController.InternetDialogCallback {
        override fun onAccessPointsChanged(
            wifiEntries: MutableList<WifiEntry>?,
            connectedEntry: WifiEntry?,
            hasMoreWifiEntries: Boolean,
        ) {
            val list = buildList {
                connectedEntry?.let { add(it.toNetwork()) }
                wifiEntries?.forEach { if (it !== connectedEntry) add(it.toNetwork()) }
            }
            networks.value = list to hasMoreWifiEntries
        }

        override fun onWifiScan(isScan: Boolean) {
            isScanning.value = isScan
        }

        override fun onRefreshCarrierInfo() {}

        override fun onSimStateChanged() {}

        override fun onCapabilitiesChanged(
            network: Network?,
            networkCapabilities: NetworkCapabilities?,
        ) {}

        override fun onLost(network: Network) {}

        override fun onSubscriptionsChanged(defaultDataSubId: Int) {}

        override fun onServiceStateChanged(serviceState: ServiceState?) {}

        override fun onDataConnectionStateChanged(state: Int, networkType: Int) {}

        override fun onSignalStrengthsChanged(signalStrength: SignalStrength?) {}

        override fun onUserMobileDataStateChanged(enabled: Boolean) {}

        override fun onDisplayInfoChanged(telephonyDisplayInfo: TelephonyDisplayInfo?) {}

        override fun onCarrierNetworkChange(active: Boolean) {}

        override fun dismissDialog() {}

        override fun onSatelliteModemStateChanged(state: Int) {}
    }

    private fun WifiEntry.toNetwork(): HenshinWifiNetwork {
        val connected = connectedState != WifiEntry.CONNECTED_STATE_DISCONNECTED
        return HenshinWifiNetwork(
            entry = this,
            key = key,
            title = title,
            summary =
                Html.fromHtml(getSummary(false).orEmpty(), Html.FROM_HTML_MODE_LEGACY).toString(),
            isConnected = connected,
            isSecured = security != WifiEntry.SECURITY_NONE && security != WifiEntry.SECURITY_OWE,
            isEnabled = canConnect() || canDisconnect() || isSaved,
            level = level,
        )
    }

    @AssistedFactory
    interface Factory {
        fun create(scope: CoroutineScope): InternetDetailsHolder
    }

    private companion object {
        val NO_NETWORKS = emptyList<HenshinWifiNetwork>() to false
    }
}
