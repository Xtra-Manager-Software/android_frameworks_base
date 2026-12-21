/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.statusbar

import java.util.concurrent.CopyOnWriteArraySet
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Which unified status+battery cluster shape to display on HenshinOS and iOS styles. */
enum class UnifiedClusterMode(val value: Int) {
    /** Classic separated Wi-Fi, cellular, and battery indicators. */
    Off(0),
    /** A. iOS Unified Ring: monochrome precision arc + center glyph + 4 curved dots. */
    IosRing(1),
    /** B. HenshinOS Fluid Halo: glass disc bed + emerald-to-cyan arc + glowing curved dots. */
    HenshinHalo(2),
    /** C. Unified Duo Pill: horizontal glass capsule with Wi-Fi/label, 4 dots, and ring %. */
    DuoPill(3);

    companion object {
        fun from(value: Int): UnifiedClusterMode =
            entries.firstOrNull { it.value == value } ?: Off
    }
}

/** Snapshot of one cellular subscription for unified cluster selection. */
data class UnifiedCellState(
    val subId: Int,
    val filledBars: Int = 0,
    val networkLabel: String = "",
    val isSos: Boolean = false,
    val carrierChange: Boolean = false,
)

/** What glyph sits in the center of the unified ring/halo (or left of the pill). */
sealed interface UnifiedCenterGlyph {
    data object Sos : UnifiedCenterGlyph
    data class Wifi(val level: Int, val noInternet: Boolean) : UnifiedCenterGlyph
    data class CellularLabel(val label: String) : UnifiedCenterGlyph
    data object None : UnifiedCenterGlyph
}

/** Combined live Wi-Fi + cellular state consumed by the unified status cluster composable. */
data class UnifiedStatusSnapshot(
    val wifiVisible: Boolean = false,
    val wifiLevel: Int = 0,
    val wifiNoInternet: Boolean = false,
    val noSim: Boolean = false,
    val filledBars: Int = 0,
    val networkLabel: String = "",
    val cellSos: Boolean = false,
    val carrierChange: Boolean = false,
) {
    /** Picks Wi-Fi when connected, otherwise cellular label, otherwise SOS when no usable SIM. */
    fun centerGlyph(): UnifiedCenterGlyph =
        when {
            wifiVisible -> UnifiedCenterGlyph.Wifi(wifiLevel.coerceIn(0, 4), wifiNoInternet)
            noSim || (cellSos && networkLabel.isEmpty()) -> UnifiedCenterGlyph.Sos
            networkLabel.isNotEmpty() -> UnifiedCenterGlyph.CellularLabel(networkLabel)
            else -> UnifiedCenterGlyph.None
        }

    /** True when the bottom 4 signal indicators should render as hollow empty outlines. */
    fun showEmptyDots(): Boolean = noSim || (cellSos && networkLabel.isEmpty() && !carrierChange)

    /** Returns the battery arc sweep angle (0..240 deg) for a 0..100 battery level. */
    companion object {
        const val ARC_START_DEG = 150f
        const val ARC_SWEEP_DEG = 240f

        fun arcSweepDeg(level: Int): Float =
            ARC_SWEEP_DEG * (level.coerceIn(0, 100) / 100f)

        /** Resolves the preferred cellular state for Dual-SIM (default data SIM, else first). */
        fun selectCell(
            cells: Map<Int, UnifiedCellState>,
            activeOrder: List<Int>,
            defaultDataSubId: Int,
        ): UnifiedCellState? {
            if (cells.isEmpty()) return null
            if (defaultDataSubId >= 0) {
                cells[defaultDataSubId]?.let { return it }
            }
            for (subId in activeOrder) {
                cells[subId]?.let { return it }
            }
            return cells.values.firstOrNull()
        }
    }
}

/** Process-wide live snapshot fed by WifiViewBinder, MobileIconBinder, and MobileUiAdapter. */
object HenshinUnifiedStatusState {
    private val lock = Any()
    private val cellStates = LinkedHashMap<Int, UnifiedCellState>()
    private var activeOrder: List<Int> = emptyList()
    private var defaultDataSubId: Int = -1
    private var wifiVisible = false
    private var wifiLevel = 0
    private var wifiNoInternet = false
    private var noSim = false

    private val mutableSnapshot = MutableStateFlow(UnifiedStatusSnapshot())
    val snapshot: StateFlow<UnifiedStatusSnapshot> = mutableSnapshot

    private val listeners = CopyOnWriteArraySet<Runnable>()

    fun updateWifi(visible: Boolean, level: Int, noInternet: Boolean) {
        synchronized(lock) {
            if (
                wifiVisible == visible &&
                    wifiLevel == level &&
                    wifiNoInternet == noInternet
            ) {
                return
            }
            wifiVisible = visible
            wifiLevel = level.coerceIn(0, 4)
            wifiNoInternet = noInternet
            publishLocked()
        }
    }

    fun updateNoSim(showSos: Boolean) {
        synchronized(lock) {
            if (noSim == showSos) return
            noSim = showSos
            publishLocked()
        }
    }

    fun updateActiveSubs(subIds: List<Int>, dataSubId: Int) {
        synchronized(lock) {
            activeOrder = subIds
            defaultDataSubId = dataSubId
            // Keep demo slot IDs (>= 90) intact while pruning removed real SIMs.
            val allowed = subIds.toSet()
            cellStates.keys.removeAll { it < 90 && it !in allowed }
            publishLocked()
        }
    }

    fun updateCell(state: UnifiedCellState) {
        synchronized(lock) {
            if (cellStates[state.subId] == state) return
            cellStates[state.subId] = state
            publishLocked()
        }
    }

    fun removeCell(subId: Int) {
        synchronized(lock) {
            if (cellStates.remove(subId) != null) {
                publishLocked()
            }
        }
    }

    fun resetForTest() {
        synchronized(lock) {
            cellStates.clear()
            activeOrder = emptyList()
            defaultDataSubId = -1
            wifiVisible = false
            wifiLevel = 0
            wifiNoInternet = false
            noSim = false
            publishLocked()
        }
    }

    private fun publishLocked() {
        val chosen = UnifiedStatusSnapshot.selectCell(cellStates, activeOrder, defaultDataSubId)
        val next =
            UnifiedStatusSnapshot(
                wifiVisible = wifiVisible,
                wifiLevel = wifiLevel,
                wifiNoInternet = wifiNoInternet,
                noSim = noSim,
                filledBars = chosen?.filledBars ?: 0,
                networkLabel = chosen?.networkLabel ?: "",
                cellSos = chosen?.isSos ?: false,
                carrierChange = chosen?.carrierChange ?: false,
            )
        if (mutableSnapshot.value != next) {
            mutableSnapshot.value = next
            listeners.forEach { it.run() }
        }
    }
}
