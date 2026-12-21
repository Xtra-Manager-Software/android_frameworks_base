/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.statusbar

import androidx.annotation.DrawableRes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The style currently in use. The status bar owns the repository, while the light-weight icon
 * binders read this snapshot instead of depending on the repository graph.
 */
object HenshinStatusBarStyle {
    private val mutableStyle = MutableStateFlow(StatusBarStyle.Henshin)

    val style: StateFlow<StatusBarStyle> = mutableStyle

    fun update(style: StatusBarStyle) {
        mutableStyle.value = style
    }
}

/**
 * Process-wide snapshot of [StatusBarTuning] so legacy Java views (StatusBarWindowControllerImpl,
 * HeadsUpManagerImpl) stay synchronized without constructor churn.
 */
object HenshinStatusBarTuningState {
    private val mutableTuning = MutableStateFlow(StatusBarTuning.Default)
    private val listeners = java.util.concurrent.CopyOnWriteArraySet<Runnable>()

    val tuning: StateFlow<StatusBarTuning> = mutableTuning

    fun update(next: StatusBarTuning) {
        val clamped = next.clamped()
        if (mutableTuning.value != clamped) {
            mutableTuning.value = clamped
            listeners.forEach { it.run() }
        }
    }

    fun addListener(listener: Runnable) {
        listeners.add(listener)
    }

    fun removeListener(listener: Runnable) {
        listeners.remove(listener)
    }
}

/**
 * Whether no cellular subscription is active while airplane mode is off (iOS shows "SOS" in place
 * of the missing cellular indicator).
 */
object HenshinNoSimState {
    private val mutableShowSos = MutableStateFlow(false)

    val showSos: StateFlow<Boolean> = mutableShowSos

    fun update(showSos: Boolean) {
        mutableShowSos.value = showSos
    }
}

/** Active cellular subscription IDs observed by the status bar for IMS/VoLTE registration. */
object HenshinActiveSubs {
    private val mutableSubIds = MutableStateFlow<List<Int>>(emptyList())

    val subIds: StateFlow<List<Int>> = mutableSubIds

    fun update(subIds: List<Int>) {
        mutableSubIds.value = subIds
    }
}

/** Whether any active subscription is registered for IMS voice over LTE or NR (VoLTE/VoNR). */
object HenshinVolteState {
    private val mutableVolteSubIds = MutableStateFlow<Set<Int>>(emptySet())
    private val mutableIsVolteActive = MutableStateFlow(false)

    val isVolteActive: StateFlow<Boolean> = mutableIsVolteActive

    fun setRegistered(subId: Int, registered: Boolean) {
        val next =
            if (registered) mutableVolteSubIds.value + subId
            else mutableVolteSubIds.value - subId
        mutableVolteSubIds.value = next
        mutableIsVolteActive.value = next.isNotEmpty()
    }

    fun retain(activeSubIds: Set<Int>) {
        val next = mutableVolteSubIds.value.intersect(activeSubIds)
        mutableVolteSubIds.value = next
        mutableIsVolteActive.value = next.isNotEmpty()
    }
}

/**
 * Maps the stock network type resources that iOS shows as short labels ("2G", "3G", "4G", "4G+",
 * "5G", "5G+"). Anything not listed keeps the stock icon.
 */
class IosNetworkTypeLabels(
    private val lteIcons: IntArray,
    private val ltePlusIcons: IntArray = IntArray(0),
    private val twoGIcons: IntArray = IntArray(0),
    private val threeGIcons: IntArray = IntArray(0),
    private val fiveGIcons: IntArray = IntArray(0),
    private val fiveGPlusIcons: IntArray = IntArray(0),
) {
    fun labelFor(@DrawableRes resId: Int): String? =
        when {
            twoGIcons.contains(resId) -> "2G"
            threeGIcons.contains(resId) -> "3G"
            lteIcons.contains(resId) -> "4G"
            ltePlusIcons.contains(resId) -> "4G+"
            fiveGIcons.contains(resId) -> "5G"
            fiveGPlusIcons.contains(resId) -> "5G+"
            else -> null
        }
}

/**
 * Returns true when iOS should replace the cellular signal bars with "SOS": the SIM has no
 * usable service/bars, is not in carrier-change animation, and has no data network label.
 */
fun iosShouldShowSosForSignal(
    spec: IosCellularSpec,
    hasNetworkType: Boolean,
): Boolean =
    spec.filledBars == 0 && spec.showExclamationMark && !spec.carrierChange && !hasNetworkType

/**
 * iOS puts the network type to the right of the signal bars, while the stock layout has it on the
 * left. Every other style keeps the original child order.
 */
fun <T> mobileGroupOrderForStyle(
    original: List<T>,
    networkType: T,
    signal: T,
    style: StatusBarStyle,
): List<T> {
    if (style != StatusBarStyle.Ios) return original
    if (original.none { it == networkType } || original.none { it == signal }) return original

    val withoutNetworkType = original.filterNot { it == networkType }.toMutableList()
    val signalIndex = withoutNetworkType.indexOfFirst { it == signal }
    withoutNetworkType.add(signalIndex + 1, networkType)
    return withoutNetworkType
}

/** Virtual coordinate constants shared by [IosBattery] and its layout container. */
const val IOS_BATTERY_HEIGHT = 12.5f
const val IOS_BATTERY_NUB_GAP = 0.9f
const val IOS_BATTERY_NUB_WIDTH = 1.5f
const val IOS_BATTERY_CORNER_RADIUS = 3.8f
const val IOS_BATTERY_INTER_GLYPH_PAD = 0.45f
const val IOS_BATTERY_ATTR_SCALE = 0.86f
const val IOS_BATTERY_MAX_GLYPH_HEIGHT = 7.6f
const val IOS_BATTERY_HORIZONTAL_MARGIN = 1.6f

/** Virtual coordinate constants shared by HenshinOS's tipless Liquid Capsule battery (B3). */
const val HENSHIN_BATTERY_HEIGHT = 12.2f
const val HENSHIN_BATTERY_CORNER_RADIUS = HENSHIN_BATTERY_HEIGHT / 2f

/** Capsule width in virtual units for the three LineageOS battery percent modes. */
fun henshinBatteryWidth(showInside: Boolean, hasThreeDigitsAndAttr: Boolean): Float =
    when {
        !showInside -> 22.5f
        hasThreeDigitsAndAttr -> 28.5f
        else -> 25.5f
    }

/**
 * Leading bar offset in virtual units for [HenshinCellularDrawable] so the tucked upper-left
 * network label ("2G".."5G+") never collides with the taller third and fourth signal bars.
 */
fun henshinCellularBarsLeft(label: String): Float =
    when {
        label.isEmpty() -> 0.2f
        label.length >= 3 -> 4.8f
        else -> 1.9f
    }

/** Total virtual width of [HenshinCellularDrawable] for a given tucked network label. */
fun henshinCellularVirtualWidth(label: String): Float =
    henshinCellularBarsLeft(label) + 15.8f

/** Body width in virtual units; widens slightly for three digits paired with an attribution glyph. */
fun iosBatteryBodyWidth(hasThreeDigitsAndAttribution: Boolean): Float =
    if (hasThreeDigitsAndAttribution) 24.5f else 22.5f

/** Full capsule width (body + gap + nub) in virtual units. */
fun iosBatteryTotalWidth(hasThreeDigitsAndAttribution: Boolean): Float =
    iosBatteryBodyWidth(hasThreeDigitsAndAttribution) + IOS_BATTERY_NUB_GAP + IOS_BATTERY_NUB_WIDTH

/**
 * How much the percent (and optional charging/power-save glyph) has to shrink so it fits cleanly
 * inside the iOS battery capsule.
 */
fun iosBatteryGlyphScale(
    glyphHeight: Float,
    totalWidth: Float,
    maxHeight: Float = IOS_BATTERY_MAX_GLYPH_HEIGHT,
    maxWidth: Float = iosBatteryBodyWidth(false) - IOS_BATTERY_HORIZONTAL_MARGIN * 2f,
): Float {
    if (glyphHeight <= 0f || totalWidth <= 0f) return 1f
    return minOf(1f, maxHeight / glyphHeight, maxWidth / totalWidth)
}

/**
 * Horizontal margins (start, end) for `mobile_type_container` so the gap sits on the inner edge
 * between signal bars and network type for every style.
 */
fun mobileTypeMarginsForStyle(
    originalStartPx: Int,
    originalEndPx: Int,
    iosStartGapPx: Int,
    style: StatusBarStyle,
): Pair<Int, Int> =
    if (style == StatusBarStyle.Ios) {
        iosStartGapPx to 0
    } else {
        originalStartPx to originalEndPx
    }

/** How a packed [com.android.settingslib.graph.SignalDrawable] state becomes four iOS bars. */
data class IosCellularSpec(
    val filledBars: Int,
    val carrierChange: Boolean = false,
    val showExclamationMark: Boolean = false,
) {
    companion object {
        private const val BAR_COUNT = 4
        private const val LEVEL_MASK = 0xff
        private const val NUM_LEVEL_SHIFT = 8
        private const val STATE_SHIFT = 16
        private const val STATE_CUT = 2
        private const val STATE_CARRIER_CHANGE = 3

        fun fromPackedState(packedState: Int): IosCellularSpec {
            // Levels are packed in one byte. Treat the byte as signed so invalid negative levels
            // stay empty instead of wrapping around to a full signal.
            val level = (packedState and LEVEL_MASK).toByte().toInt()
            val numLevels = (packedState ushr NUM_LEVEL_SHIFT) and LEVEL_MASK
            val state = (packedState ushr STATE_SHIFT) and LEVEL_MASK

            if (state == STATE_CARRIER_CHANGE) {
                return IosCellularSpec(filledBars = 0, carrierChange = true)
            }

            val filledBars =
                if (level <= 0 || numLevels <= 0) {
                    0
                } else {
                    // Round up so the five-level cellular scale still lights all four bars.
                    ((level * BAR_COUNT + numLevels - 1) / numLevels)
                        .coerceIn(0, BAR_COUNT)
                }

            return IosCellularSpec(
                filledBars = filledBars,
                showExclamationMark = state == STATE_CUT,
            )
        }
    }
}

/** Which elements of the iOS Wi-Fi glyph should be lit. */
data class IosWifiSpec(val level: Int, val noInternet: Boolean = false) {
    /** The dot plus the three arcs, ordered from the dot outwards. */
    val activeElements: Int
        get() = level.coerceIn(0, 4)
}

/**
 * Maps the resources in [com.android.systemui.statusbar.connectivity.WifiIcons] back to the iOS
 * Wi-Fi level. Resources that are not part of those tables (hotspot, ethernet, ...) keep the stock
 * glyph.
 */
class IosWifiIcons(
    private val fullIcons: IntArray,
    private val noInternetIcons: IntArray,
) {
    fun specFor(@DrawableRes res: Int): IosWifiSpec? {
        val fullIndex = fullIcons.indexOf(res)
        if (fullIndex >= 0) {
            return IosWifiSpec(level = fullIndex.coerceIn(0, 4), noInternet = false)
        }

        val noInternetIndex = noInternetIcons.indexOf(res)
        if (noInternetIndex >= 0) {
            return IosWifiSpec(level = noInternetIndex.coerceIn(0, 4), noInternet = true)
        }

        return null
    }
}
