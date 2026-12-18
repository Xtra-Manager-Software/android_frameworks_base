/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.controls

import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.android.systemui.bluetooth.qsdialog.BluetoothDetailsContentManager
import com.android.systemui.bluetooth.qsdialog.BluetoothStateInteractor
import com.android.systemui.bluetooth.qsdialog.DeviceFetchTrigger
import com.android.systemui.bluetooth.qsdialog.DeviceItem
import com.android.systemui.bluetooth.qsdialog.DeviceItemActionInteractor
import com.android.systemui.bluetooth.qsdialog.DeviceItemInteractor
import com.android.systemui.dagger.qualifiers.Application
import com.android.systemui.dagger.qualifiers.Main
import com.android.systemui.keyguard.data.repository.KeyguardRepository
import com.android.systemui.plugins.ActivityStarter
import com.android.systemui.statusbar.policy.BluetoothController
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What the Bluetooth block shows. Device names are kept only while the screen is unlocked. */
data class ExpandedBluetoothState(
    val isAvailable: Boolean = true,
    val isLocked: Boolean = true,
    val isEnabled: Boolean = false,
    val canToggle: Boolean = true,
    val devices: List<DeviceItem> = emptyList(),
    val showSeeAll: Boolean = false,
)

/**
 * The Bluetooth state and devices of the expanded card.
 *
 * The devices are fetched the way the Bluetooth tile dialog fetches them, but nothing is
 * collected or requested while the screen is locked, and the fetched names are dropped as soon
 * as the keyguard shows.
 */
class ExpandedBluetoothViewModel
@AssistedInject
constructor(
    @Assisted private val scope: CoroutineScope,
    @Application private val context: Context,
    @Main private val mainDispatcher: CoroutineDispatcher,
    private val deviceItemInteractor: DeviceItemInteractor,
    private val bluetoothStateInteractor: BluetoothStateInteractor,
    private val deviceItemActionInteractor: DeviceItemActionInteractor,
    keyguardRepository: KeyguardRepository,
    private val activityStarter: ActivityStarter,
    private val bluetoothAdapter: BluetoothAdapter?,
    private val bluetoothController: BluetoothController,
) {
    private val devices = MutableStateFlow<List<DeviceItem>>(emptyList())
    private val showSeeAll = MutableStateFlow(false)
    private var updateJob: Job? = null

    /** Also true while the lock screen is merely occluded, so names stay hidden there too. */
    private val isLocked: StateFlow<Boolean> = keyguardRepository.isKeyguardShowing

    val state: StateFlow<ExpandedBluetoothState> =
        combine(
                isLocked,
                bluetoothStateInteractor.bluetoothStateUpdate,
                devices,
                showSeeAll,
            ) { locked, enabled, items, seeAll ->
                ExpandedBluetoothState(
                    isAvailable = bluetoothAdapter != null,
                    isLocked = locked,
                    isEnabled = enabled,
                    canToggle = !locked && bluetoothController.canConfigBluetooth(),
                    devices = if (locked) emptyList() else items,
                    showSeeAll = !locked && seeAll,
                )
            }
            .stateIn(
                scope,
                SharingStarted.WhileSubscribed(5_000),
                ExpandedBluetoothState(isAvailable = bluetoothAdapter != null),
            )

    init {
        // The collector is started first, so the first update cannot arrive before it listens.
        scope.launch { collectDeviceItems() }
        scope.launch { collectRequests() }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun collectDeviceItems() {
        isLocked
            .flatMapLatest { locked ->
                if (locked) {
                    flowOf<Pair<List<DeviceItem>, Boolean>?>(null)
                } else {
                    combine(
                        deviceItemInteractor.deviceItemUpdate,
                        deviceItemInteractor.showSeeAllUpdate,
                    ) { items, seeAll ->
                        items to seeAll
                    }
                }
            }
            .collect { update ->
                if (update == null) {
                    devices.value = emptyList()
                    showSeeAll.value = false
                } else {
                    devices.value = update.first
                    showSeeAll.value = update.second
                }
            }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun collectRequests() {
        isLocked
            .flatMapLatest { locked ->
                if (locked) {
                    updateJob?.cancel()
                    updateJob = null
                    flowOf<DeviceFetchTrigger?>(null)
                } else {
                    merge(
                        flowOf(DeviceFetchTrigger.FIRST_LOAD),
                        deviceItemInteractor.deviceItemUpdateRequest.map {
                            DeviceFetchTrigger.BLUETOOTH_CALLBACK_RECEIVED
                        },
                        bluetoothStateInteractor.bluetoothStateUpdate.drop(1).map {
                            DeviceFetchTrigger.BLUETOOTH_STATE_CHANGE_RECEIVED
                        },
                    )
                }
            }
            .collect { trigger ->
                if (trigger != null) {
                    updateJob?.cancel()
                    updateJob =
                        scope.launch {
                            deviceItemInteractor.updateDeviceItems(context, trigger)
                        }
                }
            }
    }

    /** The switch follows the tile: without the policy to configure, it opens the settings. */
    fun onToggle() {
        if (!state.value.canToggle) {
            openSettings()
            return
        }
        val enabled = state.value.isEnabled
        scope.launch { bluetoothStateInteractor.setBluetoothEnabled(!enabled) }
    }

    fun onDeviceClick(deviceItem: DeviceItem) {
        launchAction { deviceItemActionInteractor.onClick(deviceItem, null) }
    }

    fun onActionIconClick(deviceItem: DeviceItem) {
        launchAction {
            deviceItemActionInteractor.onActionIconClick(deviceItem) { intent ->
                startActivity(intent)
            }
        }
    }

    fun openSeeAll() {
        startActivity(Intent(BluetoothDetailsContentManager.ACTION_PREVIOUSLY_CONNECTED_DEVICE))
    }

    fun pairNewDevice() {
        startActivity(Intent(BluetoothDetailsContentManager.ACTION_PAIR_NEW_DEVICE))
    }

    /** Asks for the keyguard to be dismissed and opens the Bluetooth settings. */
    fun openSettings() {
        startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
    }

    private fun startActivity(intent: Intent) {
        scope.launch(mainDispatcher) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            activityStarter.postStartActivityDismissingKeyguard(intent, 0)
        }
    }

    private fun launchAction(action: suspend () -> Unit) {
        scope.launch {
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (ignored: Exception) {
                // A device that is gone must not take the shade down. Nothing is logged.
            }
        }
    }

    @AssistedFactory
    interface Factory {
        fun create(scope: CoroutineScope): ExpandedBluetoothViewModel
    }
}
