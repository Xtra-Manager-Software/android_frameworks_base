/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.magicbar

import android.app.PendingIntent
import android.graphics.Bitmap
import android.os.SystemClock
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Visual bitmaps & intents kept separate from pure-Kotlin [MagicBarItem] for testability. */
data class MagicBarAsset(
    val artwork: Bitmap? = null,
    val contentIntent: PendingIntent? = null,
)

/** Action handler installed by [MagicBarStartable] so Compose cards trigger real controls. */
interface MagicBarActionHandler {
    fun perform(item: MagicBarItem, action: MagicBarAction)
    fun openItem(item: MagicBarItem)
    fun seekMedia(mediaKey: String, positionMs: Long) {}
}

/**
 * Process-wide state hub shared across Dynamic Island, StatusBar left pill, Notification Shade,
 * Lockscreen Now Bar, and SystemEventCoordinator (to suppress AOSP's BatteryEvent chip).
 */
object MagicBarHub {
    private val lock = Any()
    private val persistentItems = LinkedHashMap<String, MagicBarItem>()
    private val transientItems = LinkedHashMap<String, MagicBarItem>()
    private val assetMap = ConcurrentHashMap<String, MagicBarAsset>()

    private var currentSettings = MagicBarSettings.Default
    private var activeIndex = 0
    private var expanded = false
    private var landscape = false
    private var fullscreen = false
    private var foregroundPackage = ""
    private var absorbPulseToken = 0L
    private var shadeExpanded = false
    private var assetsDirty = false

    private val _uiState = MutableStateFlow(MagicBarUiState())
    val uiState: StateFlow<MagicBarUiState> = _uiState.asStateFlow()

    private val _assets = MutableStateFlow<Map<String, MagicBarAsset>>(emptyMap())
    val assets: StateFlow<Map<String, MagicBarAsset>> = _assets.asStateFlow()

    @Volatile
    var actionHandler: MagicBarActionHandler? = null

    /** Called by SystemEventCoordinator to avoid showing AOSP's green battery chip alongside us. */
    @JvmStatic
    fun shouldSuppressAospBatteryEvent(): Boolean =
        currentSettings.shouldSuppressAospBatteryEvent()

    fun updateSettings(settings: MagicBarSettings) {
        synchronized(lock) {
            currentSettings = settings
            if (!settings.mode.isEnabled) {
                expanded = false
                activeIndex = 0
            }
            publishLocked(nowMs = SystemClock.elapsedRealtime())
        }
    }

    fun updateEnvironment(isLandscape: Boolean, isFullscreen: Boolean) {
        synchronized(lock) {
            if (landscape == isLandscape && fullscreen == isFullscreen) return
            landscape = isLandscape
            fullscreen = isFullscreen
            if (isLandscape && isFullscreen && currentSettings.hideInLandscape) {
                expanded = false
            }
            publishLocked(nowMs = SystemClock.elapsedRealtime())
        }
    }

    fun updateShadeExpanded(value: Boolean) {
        synchronized(lock) {
            if (shadeExpanded == value) return
            shadeExpanded = value
            publishLocked(nowMs = SystemClock.elapsedRealtime())
        }
    }

    /**
     * Tracks the current foreground app package so app-owned activities (e.g. Spotify, Clock)
     * stay hidden while inside that app and animate into Magic Bar the moment the user exits to Home.
     */
    fun updateForegroundPackage(pkg: String) {
        synchronized(lock) {
            if (pkg == foregroundPackage) return
            val prevPkg = foregroundPackage
            foregroundPackage = pkg
            val now = SystemClock.elapsedRealtime()
            val resolved =
                MagicBarQueue.resolve(
                    persistentItems.values,
                    transientItems.values,
                    currentSettings,
                    now,
                    foregroundPackage,
                )
            if (prevPkg.isNotEmpty()) {
                val absorbedIdx = resolved.indexOfFirst { it.packageName == prevPkg }
                if (absorbedIdx >= 0) {
                    activeIndex = absorbedIdx
                    absorbPulseToken = now
                }
            }
            publishLocked(nowMs = now)
        }
    }

    fun upsertPersistent(item: MagicBarItem, asset: MagicBarAsset? = null) {
        synchronized(lock) {
            if (persistentItems[item.id] == item && asset == null) return
            persistentItems[item.id] = item
            if (asset != null) {
                assetMap[item.id] = asset
                assetsDirty = true
            }
            publishLocked(nowMs = SystemClock.elapsedRealtime())
        }
    }

    fun removePersistent(id: String) {
        synchronized(lock) {
            val removed = persistentItems.remove(id)
            if (removed != null) {
                if (!transientItems.containsKey(id) && assetMap.remove(id) != null) {
                    assetsDirty = true
                }
                publishLocked(nowMs = SystemClock.elapsedRealtime())
            }
        }
    }

    fun pushTransient(item: MagicBarItem, durationMs: Long, asset: MagicBarAsset? = null) {
        val now = SystemClock.elapsedRealtime()
        val withExpiry =
            item.copy(
                isTransient = true,
                expiresAtMs = now + durationMs.coerceAtLeast(800L),
                updatedAtMs = now,
            )
        synchronized(lock) {
            transientItems[item.id] = withExpiry
            if (asset != null) {
                assetMap[item.id] = asset
                assetsDirty = true
            }
            activeIndex = 0
            publishLocked(nowMs = now)
        }
    }

    /** Updates live telemetry on an active transient item without extending its expiry. */
    fun updateTransientInPlace(item: MagicBarItem) {
        synchronized(lock) {
            val existing = transientItems[item.id] ?: return
            val updated =
                item.copy(
                    isTransient = true,
                    expiresAtMs = existing.expiresAtMs,
                    updatedAtMs = existing.updatedAtMs,
                )
            if (updated == existing) return
            transientItems[item.id] = updated
            publishLocked(nowMs = SystemClock.elapsedRealtime())
        }
    }

    fun pruneExpired(nowMs: Long = SystemClock.elapsedRealtime()): Long? {
        synchronized(lock) {
            val expiredKeys = transientItems.values.filter { it.isExpired(nowMs) }.map { it.id }
            if (expiredKeys.isNotEmpty()) {
                for (k in expiredKeys) {
                    transientItems.remove(k)
                    if (!persistentItems.containsKey(k) && assetMap.remove(k) != null) {
                        assetsDirty = true
                    }
                }
                publishLocked(nowMs = nowMs)
            }
            return transientItems.values.minOfOrNull { it.expiresAtMs }
        }
    }

    fun setExpanded(value: Boolean) {
        synchronized(lock) {
            if (expanded == value) return
            expanded = value && _uiState.value.visibleItems.isNotEmpty()
            publishLocked(nowMs = SystemClock.elapsedRealtime())
        }
    }

    fun toggleExpanded() {
        synchronized(lock) {
            val next = !expanded
            expanded = next && _uiState.value.visibleItems.isNotEmpty()
            publishLocked(nowMs = SystemClock.elapsedRealtime())
        }
    }

    fun cycleNext(delta: Int = 1) {
        synchronized(lock) {
            val size = _uiState.value.visibleItems.size
            if (size <= 1) return
            activeIndex = ((activeIndex + delta) % size + size) % size
            publishLocked(nowMs = SystemClock.elapsedRealtime())
        }
    }

    fun selectIndex(index: Int) {
        synchronized(lock) {
            val size = _uiState.value.visibleItems.size
            if (size == 0) return
            activeIndex = index.coerceIn(0, size - 1)
            publishLocked(nowMs = SystemClock.elapsedRealtime())
        }
    }

    fun performAction(item: MagicBarItem, action: MagicBarAction) {
        actionHandler?.perform(item, action)
    }

    fun openItem(item: MagicBarItem) {
        actionHandler?.openItem(item)
    }

    fun dismissCurrentTransient() {
        synchronized(lock) {
            val primary = _uiState.value.primaryItem ?: return
            if (primary.isTransient && transientItems.remove(primary.id) != null) {
                if (!persistentItems.containsKey(primary.id)) {
                    assetMap.remove(primary.id)
                }
                expanded = false
                publishLocked(nowMs = SystemClock.elapsedRealtime())
            } else {
                expanded = false
                publishLocked(nowMs = SystemClock.elapsedRealtime())
            }
        }
    }

    private fun publishLocked(nowMs: Long) {
        val resolved =
            MagicBarQueue.resolve(
                persistentItems.values,
                transientItems.values,
                currentSettings,
                nowMs,
                foregroundPackage,
            )
        if (resolved.isEmpty()) {
            activeIndex = 0
            expanded = false
        } else if (activeIndex >= resolved.size) {
            activeIndex = 0
        }
        // Only emit a fresh asset map when artwork/intents actually changed, preventing
        // unnecessary Image recomposition & flicker on 1s media position ticks.
        if (assetsDirty) {
            _assets.value = HashMap(assetMap)
            assetsDirty = false
        }
        _uiState.value =
            MagicBarUiState(
                settings = currentSettings,
                items = resolved,
                activeIndex = activeIndex,
                isExpanded = expanded,
                isLandscape = landscape,
                isFullscreen = fullscreen,
                foregroundPackage = foregroundPackage,
                absorbPulseToken = absorbPulseToken,
                isShadeExpanded = shadeExpanded,
            )
    }
}
