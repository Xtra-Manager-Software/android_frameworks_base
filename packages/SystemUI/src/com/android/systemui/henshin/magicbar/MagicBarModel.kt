/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.magicbar

import java.util.Locale
import kotlin.math.abs

/** Display mode for HenshinOS Magic Bar (independent of status bar style). */
enum class MagicBarMode(val value: Int) {
    /** Completely disabled; AOSP charging banner and status chips behave normally. */
    Off(0),
    /** Floating capsule morphing around the top display cutout (default). */
    DynamicIsland(1),
    /** One UI 7-style Live Notifications: status bar chip, shade top card, lockscreen pill. */
    NowBar(2);

    val usesDynamicIsland: Boolean
        get() = this == DynamicIsland

    val usesNowBar: Boolean
        get() = this == NowBar

    val isEnabled: Boolean
        get() = this != Off

    companion object {
        val Default = DynamicIsland

        /** Unknown or legacy removed modes (such as old Both=3) fall back to DynamicIsland. */
        fun from(value: Int): MagicBarMode =
            entries.firstOrNull { it.value == value } ?: Default
    }
}

/** Supported live activity categories with priority ordering and defaults. */
enum class MagicBarCategory(
    val key: String,
    val priority: Int,
    val defaultEnabled: Boolean,
    val isTransientDefault: Boolean = false,
) {
    Call("call", priority = 10, defaultEnabled = true),
    Charging("charging", priority = 15, defaultEnabled = true, isTransientDefault = true),
    ScreenRecord("screen_record", priority = 20, defaultEnabled = true),
    Cast("cast", priority = 25, defaultEnabled = true),
    LiveUpdate("live_update", priority = 30, defaultEnabled = true),
    Timer("timer", priority = 40, defaultEnabled = true),
    Media("media", priority = 50, defaultEnabled = true),
    Bluetooth("bluetooth", priority = 55, defaultEnabled = true, isTransientDefault = true),
    Ringer("ringer", priority = 58, defaultEnabled = true, isTransientDefault = true),
    Hotspot("hotspot", priority = 60, defaultEnabled = true),
    Flashlight("flashlight", priority = 65, defaultEnabled = true),
    Dnd("dnd", priority = 70, defaultEnabled = true),
    BatterySaver("battery_saver", priority = 75, defaultEnabled = true),
    Vpn("vpn", priority = 80, defaultEnabled = false),
    DataSaver("data_saver", priority = 85, defaultEnabled = false),
    Alarm("alarm", priority = 90, defaultEnabled = false),
    Privacy("privacy", priority = 95, defaultEnabled = true),
    Rotation("rotation", priority = 98, defaultEnabled = false, isTransientDefault = true),
    BatteryTemp("battery_temp", priority = 99, defaultEnabled = true);

    val settingKey: String
        get() = "henshin_mb_cat_$key"

    companion object {
        fun fromKey(key: String): MagicBarCategory? = entries.firstOrNull { it.key == key }
    }
}

/** Semantic action buttons surfaced inside expanded Magic Bar cards. */
enum class MagicBarActionKind {
    OpenApp,
    TurnOffHotspot,
    TurnOffFlashlight,
    FlashlightDim,
    FlashlightBrighten,
    TurnOffDnd,
    TurnOffBatterySaver,
    TurnOffDataSaver,
    StopScreenRecord,
    StopCast,
    OpenVpnSettings,
    OpenAlarmApp,
    OpenBluetoothSettings,
    MediaPrev,
    MediaPlayPause,
    MediaNext,
    EndCall,
}

data class MagicBarAction(
    val kind: MagicBarActionKind,
    val label: String,
    val isDestructive: Boolean = false,
    val isPrimary: Boolean = false,
)

/** Accent theme applied to compact dots, rings, waveforms, and active buttons. */
enum class MagicBarAccent {
    Emerald,
    Cyan,
    Amber,
    Red,
    Purple,
    Blue,
}

/** Pure-Kotlin representation of a single live event inside Magic Bar. */
data class MagicBarItem(
    val id: String,
    val category: MagicBarCategory,
    val title: String,
    val subtitle: String = "",
    val compactText: String = "",
    val badgeText: String = "",
    val accent: MagicBarAccent = MagicBarAccent.Cyan,
    val progress: Float? = null,
    val isChronometer: Boolean = false,
    val chronometerBaseMs: Long = 0L,
    val isCountDown: Boolean = false,
    val isPlaying: Boolean = false,
    val level: Int? = null,
    val count: Int? = null,
    val packageName: String? = null,
    val isTransient: Boolean = false,
    val expiresAtMs: Long = 0L,
    val primaryAction: MagicBarAction? = null,
    val secondaryAction: MagicBarAction? = null,
    val tertiaryAction: MagicBarAction? = null,
    val mediaKey: String? = null,
    val castDeviceId: String? = null,
    val privacyFlags: Int = 0,
    val updatedAtMs: Long = 0L,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val decimalPercentText: String = "",
    val wattageText: String = "",
    val tempText: String = "",
    val flashLevel: Int = 0,
    val flashMaxLevel: Int = 0,
) {
    fun isExpired(nowMs: Long): Boolean = isTransient && expiresAtMs > 0L && nowMs >= expiresAtMs

    /**
     * Stable key for compact pill AnimatedContent so live numeric ticks (media positionMs,
     * charging wattage/decimal percent, battery temp, torch level) update smoothly in-place
     * without tearing down and crossfade-flickering the compact island.
     */
    fun compactVisualKey(): String =
        when (category) {
            MagicBarCategory.Media -> "$id|$category|$isPlaying|$title"
            MagicBarCategory.Charging -> "$id|$category"
            MagicBarCategory.BatteryTemp -> "$id|$category"
            MagicBarCategory.Flashlight -> "$id|$category"
            else ->
                "$id|$category|$isPlaying|$isChronometer|$chronometerBaseMs|$isCountDown|$privacyFlags|$badgeText|$compactText"
        }
}

/** User settings read from Settings.Secure for Magic Bar. */
data class MagicBarSettings(
    val mode: MagicBarMode = MagicBarMode.Default,
    val nowBarStatusBar: Boolean = true,
    val nowBarShade: Boolean = true,
    val nowBarLockscreen: Boolean = true,
    val nowBarBatteryTempAlwaysOn: Boolean = false,
    val hideInLandscape: Boolean = true,
    val islandAlwaysOn: Boolean = false,
    val islandLengthDp: Int = 0,
    val chargingPersistent: Boolean = false,
    val categoryOverrides: Map<MagicBarCategory, Boolean> = emptyMap(),
    val disabledPackages: Set<String> = emptySet(),
) {
    fun isCategoryEnabled(category: MagicBarCategory): Boolean =
        categoryOverrides[category] ?: category.defaultEnabled

    fun isPackageAllowed(packageName: String?): Boolean =
        packageName == null || packageName !in disabledPackages

    fun shouldSuppressAospBatteryEvent(): Boolean =
        mode.isEnabled && isCategoryEnabled(MagicBarCategory.Charging)

    companion object {
        const val KEY_MODE = "henshin_magic_bar_mode"
        const val KEY_NB_STATUSBAR = "henshin_magic_bar_nb_statusbar"
        const val KEY_NB_SHADE = "henshin_magic_bar_nb_shade"
        const val KEY_NB_LOCKSCREEN = "henshin_magic_bar_nb_lockscreen"
        const val KEY_NB_BATTERY_TEMP_ALWAYS_ON = "henshin_magic_bar_nb_temp_always_on"
        const val KEY_HIDE_LANDSCAPE = "henshin_magic_bar_hide_landscape"
        const val KEY_ISLAND_ALWAYS_ON = "henshin_magic_bar_island_always_on"
        const val KEY_ISLAND_LENGTH_DP = "henshin_magic_bar_island_length_dp"
        const val KEY_CHARGING_PERSISTENT = "henshin_magic_bar_charging_persistent"
        const val KEY_DISABLED_PACKAGES = "henshin_magic_bar_disabled_pkgs"

        const val MIN_ISLAND_LENGTH_DP = -12
        const val MAX_ISLAND_LENGTH_DP = 60

        val Default = MagicBarSettings()
    }
}

/** Pure output snapshot consumed by both Dynamic Island and Now Bar renderers. */
data class MagicBarUiState(
    val settings: MagicBarSettings = MagicBarSettings.Default,
    val items: List<MagicBarItem> = emptyList(),
    val activeIndex: Int = 0,
    val isExpanded: Boolean = false,
    val isLandscape: Boolean = false,
    val isFullscreen: Boolean = false,
    val foregroundPackage: String = "",
    val absorbPulseToken: Long = 0L,
    val isShadeExpanded: Boolean = false,
) {
    val visibleItems: List<MagicBarItem>
        get() =
            if (!settings.mode.isEnabled || (settings.hideInLandscape && isLandscape && isFullscreen)) {
                emptyList()
            } else {
                items
            }

    val primaryItem: MagicBarItem?
        get() {
            val list = visibleItems
            if (list.isEmpty()) return null
            val idx = activeIndex.coerceIn(0, list.lastIndex)
            return list[idx]
        }

    val secondaryItem: MagicBarItem?
        get() {
            val list = visibleItems
            if (list.size < 2) return null
            val pIdx = activeIndex.coerceIn(0, list.lastIndex)
            val sIdx = if (pIdx == 0) 1 else 0
            return list.getOrNull(sIdx)
        }

    val showIdleIsland: Boolean
        get() =
            settings.mode.usesDynamicIsland &&
                settings.islandAlwaysOn &&
                !(settings.hideInLandscape && isLandscape && isFullscreen) &&
                visibleItems.isEmpty()

    val showDynamicIsland: Boolean
        get() =
            settings.mode.usesDynamicIsland &&
                !(settings.hideInLandscape && isLandscape && isFullscreen) &&
                (visibleItems.isNotEmpty() || settings.islandAlwaysOn)

    val showNowBarStatusChip: Boolean
        get() =
            settings.mode.usesNowBar &&
                settings.nowBarStatusBar &&
                !(settings.hideInLandscape && isLandscape && isFullscreen) &&
                primaryItem != null

    val showNowBarShade: Boolean
        get() = settings.mode.usesNowBar && settings.nowBarShade && items.isNotEmpty()

    val showNowBarLockscreen: Boolean
        get() = settings.mode.usesNowBar && settings.nowBarLockscreen && !isShadeExpanded && items.isNotEmpty()

    val shouldHideHenshinPlayer: Boolean
        get() =
            settings.mode.usesNowBar &&
                settings.nowBarShade &&
                items.any { it.category == MagicBarCategory.Media }

    val shouldHideStatusBarOngoingChips: Boolean
        get() =
            (settings.mode.usesDynamicIsland || (settings.mode.usesNowBar && settings.nowBarStatusBar)) &&
                visibleItems.any {
                    it.category == MagicBarCategory.Call ||
                        it.category == MagicBarCategory.ScreenRecord ||
                        it.category == MagicBarCategory.Cast ||
                        it.category == MagicBarCategory.LiveUpdate ||
                        it.category == MagicBarCategory.Timer
                }
}

/** Pure formatting & battery telemetry helpers (comma decimals as requested, e.g. 99,10%). */
object MagicBarFormat {
    fun formatDecimalPercent(percent: Double): String =
        String.format(Locale.US, "%.2f", percent.coerceIn(0.0, 100.0)).replace('.', ',') + "%"

    fun formatWatts(watts: Double): String =
        String.format(Locale.US, "%.1f W", watts.coerceAtLeast(0.0)).replace('.', ',')

    fun formatTempC(tempTenthsC: Int): String =
        String.format(Locale.US, "%.1f°C", tempTenthsC / 10.0).replace('.', ',')

    fun normalizeMicroAmps(rawAbs: Int): Long =
        if (rawAbs in 1..15_000) rawAbs * 1_000L else rawAbs.toLong()

    fun computeDecimalPercent(
        level: Int,
        scale: Int,
        chargeCounterUah: Int,
        maxCapacityUah: Int,
        isFull: Boolean,
    ): Double {
        val safeScale = if (scale > 0) scale else 100
        val base = (level.toDouble() / safeScale.toDouble()) * 100.0
        if (isFull || level >= safeScale) return 100.0
        if (chargeCounterUah > 0 && maxCapacityUah > 0) {
            val raw = (chargeCounterUah.toDouble() / maxCapacityUah.toDouble()) * 100.0
            if (abs(raw - base) <= 2.5) {
                return raw.coerceIn(0.0, 99.99)
            }
        }
        return base.coerceIn(0.0, 100.0)
    }

    fun batteryTempAccent(tempTenthsC: Int): MagicBarAccent =
        when {
            tempTenthsC >= 400 -> MagicBarAccent.Red
            tempTenthsC >= 355 -> MagicBarAccent.Amber
            else -> MagicBarAccent.Cyan
        }
}

/** Pure priority queue & filtering logic for Magic Bar events. */
object MagicBarQueue {
    const val PRIVACY_CAMERA = 1
    const val PRIVACY_MIC = 2
    const val PRIVACY_LOCATION = 4

    fun resolve(
        persistent: Collection<MagicBarItem>,
        transients: Collection<MagicBarItem>,
        settings: MagicBarSettings,
        nowMs: Long,
        foregroundPackage: String = "",
    ): List<MagicBarItem> {
        if (!settings.mode.isEnabled) return emptyList()
        val combined = LinkedHashMap<String, MagicBarItem>()
        for (item in persistent) {
            if (
                item.category == MagicBarCategory.BatteryTemp &&
                    !(settings.mode == MagicBarMode.NowBar && settings.nowBarBatteryTempAlwaysOn)
            ) {
                continue
            }
            val inForeground =
                foregroundPackage.isNotEmpty() &&
                    !item.packageName.isNullOrEmpty() &&
                    item.packageName == foregroundPackage
            if (
                !inForeground &&
                    (item.category == MagicBarCategory.BatteryTemp ||
                        settings.isCategoryEnabled(item.category)) &&
                    settings.isPackageAllowed(item.packageName)
            ) {
                combined[item.id] = item
            }
        }
        for (item in transients) {
            val inForeground =
                foregroundPackage.isNotEmpty() &&
                    !item.packageName.isNullOrEmpty() &&
                    item.packageName == foregroundPackage
            if (
                !inForeground &&
                    !item.isExpired(nowMs) &&
                    settings.isCategoryEnabled(item.category) &&
                    settings.isPackageAllowed(item.packageName)
            ) {
                combined[item.id] = item
            }
        }
        return combined.values.sortedWith(
            compareBy<MagicBarItem> { it.category.priority }
                .thenByDescending { it.isTransient }
                .thenByDescending { it.updatedAtMs }
        )
    }
}

/** Device-agnostic geometry calculated from DisplayCutout.boundingRectTop. */
data class IslandCutoutGeometry(
    val centerX: Int,
    val topY: Int,
    val cutoutWidthPx: Int,
    val cutoutHeightPx: Int,
    val hasCutout: Boolean,
) {
    companion object {
        fun compute(
            screenWidthPx: Int,
            cutoutLeft: Int,
            cutoutTop: Int,
            cutoutRight: Int,
            cutoutBottom: Int,
            density: Float,
            isLandscape: Boolean,
        ): IslandCutoutGeometry {
            val safeDensity = density.coerceAtLeast(1f)
            val width = (cutoutRight - cutoutLeft).coerceAtLeast(0)
            val height = (cutoutBottom - cutoutTop).coerceAtLeast(0)
            // Ignore side cutouts in landscape or degenerate empty bounds.
            val usableTopCutout =
                !isLandscape &&
                    width > 0 &&
                    height > 0 &&
                    cutoutTop <= (16f * safeDensity).toInt() &&
                    cutoutLeft > (screenWidthPx * 0.25f).toInt() &&
                    cutoutRight < (screenWidthPx * 0.75f).toInt()
            return if (usableTopCutout) {
                IslandCutoutGeometry(
                    centerX = (cutoutLeft + cutoutRight) / 2,
                    topY = cutoutTop.coerceAtLeast((4f * safeDensity).toInt()),
                    cutoutWidthPx = width,
                    cutoutHeightPx = height,
                    hasCutout = true,
                )
            } else {
                IslandCutoutGeometry(
                    centerX = screenWidthPx / 2,
                    topY = (6f * safeDensity).toInt(),
                    cutoutWidthPx = 0,
                    cutoutHeightPx = (24f * safeDensity).toInt(),
                    hasCutout = false,
                )
            }
        }
    }
}
