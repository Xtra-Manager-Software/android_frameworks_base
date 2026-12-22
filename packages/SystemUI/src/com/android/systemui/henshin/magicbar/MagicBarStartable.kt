/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.magicbar

import android.app.ActivityManager
import android.app.AlarmManager
import android.app.Notification
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.database.ContentObserver
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Icon
import android.media.AudioManager
import android.media.projection.StopReason
import android.media.session.MediaController
import android.os.BatteryManager
import android.os.Bundle
import android.os.Handler
import android.os.SystemClock
import android.provider.AlarmClock
import android.provider.Settings
import android.service.notification.ZenModeConfig
import android.text.format.DateFormat
import com.android.systemui.CoreStartable
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.dagger.qualifiers.Application
import com.android.systemui.dagger.qualifiers.Main
import com.android.systemui.flashlight.domain.interactor.FlashlightInteractor
import com.android.systemui.flashlight.shared.model.FlashlightModel
import com.android.systemui.media.controls.data.repository.MediaDataRepository
import com.android.systemui.media.controls.shared.model.MediaData
import com.android.systemui.plugins.ActivityStarter
import com.android.systemui.privacy.PrivacyItem
import com.android.systemui.privacy.PrivacyItemController
import com.android.systemui.privacy.PrivacyType
import com.android.systemui.shade.domain.interactor.ShadeInteractor
import com.android.systemui.shared.system.ActivityManagerWrapper
import com.android.systemui.shared.system.TaskStackChangeListener
import com.android.systemui.shared.system.TaskStackChangeListeners
import com.android.systemui.statusbar.chips.mediaprojection.domain.interactor.MediaProjectionChipInteractor
import com.android.systemui.statusbar.notification.collection.notifcollection.CommonNotifCollection
import com.android.systemui.statusbar.notification.domain.interactor.ActiveNotificationsInteractor
import com.android.systemui.statusbar.chips.mediaprojection.domain.model.ProjectionChipModel
import com.android.systemui.statusbar.chips.screenrecord.domain.interactor.ScreenRecordChipInteractor
import com.android.systemui.statusbar.chips.screenrecord.domain.model.ScreenRecordChipModel
import com.android.systemui.statusbar.notification.promoted.domain.interactor.PromotedNotificationsInteractor
import com.android.systemui.statusbar.notification.promoted.shared.model.PromotedNotificationContentModel
import com.android.systemui.statusbar.phone.ongoingcall.domain.interactor.OngoingCallInteractor
import com.android.systemui.statusbar.phone.ongoingcall.shared.model.OngoingCallModel
import com.android.systemui.statusbar.policy.BatteryController
import com.android.systemui.statusbar.policy.BluetoothController
import com.android.systemui.statusbar.policy.CastController
import com.android.systemui.statusbar.policy.DataSaverController
import com.android.systemui.statusbar.policy.FlashlightController
import com.android.systemui.statusbar.policy.HotspotController
import com.android.systemui.statusbar.policy.NextAlarmController
import com.android.systemui.statusbar.policy.RotationLockController
import com.android.systemui.statusbar.policy.ZenModeController
import com.android.systemui.statusbar.policy.vpn.domain.interactor.VpnInteractor
import java.util.Date
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Central SysUISingleton aggregator wiring existing Android 17 / HenshinOS controllers &
 * interactors into [MagicBarHub] and owning the [DynamicIslandOverlay] window.
 */
@SysUISingleton
class MagicBarStartable
@Inject
constructor(
    @Application private val context: Context,
    @Application private val scope: CoroutineScope,
    @Main private val mainHandler: Handler,
    private val activityStarter: ActivityStarter,
    private val batteryController: BatteryController,
    private val hotspotController: HotspotController,
    private val flashlightController: FlashlightController,
    private val zenModeController: ZenModeController,
    private val dataSaverController: DataSaverController,
    private val nextAlarmController: NextAlarmController,
    private val bluetoothController: BluetoothController,
    private val castController: CastController,
    private val rotationLockController: RotationLockController,
    private val privacyItemController: PrivacyItemController,
    private val vpnInteractor: VpnInteractor,
    private val ongoingCallInteractor: OngoingCallInteractor,
    private val screenRecordChipInteractor: ScreenRecordChipInteractor,
    private val mediaProjectionChipInteractor: MediaProjectionChipInteractor,
    private val promotedNotificationsInteractor: PromotedNotificationsInteractor,
    private val mediaDataRepository: MediaDataRepository,
    private val activeNotificationsInteractor: ActiveNotificationsInteractor,
    private val shadeInteractor: ShadeInteractor,
    private val commonNotifCollection: CommonNotifCollection,
    private val flashlightInteractor: FlashlightInteractor,
) : CoreStartable, MagicBarActionHandler {

    private val overlay = DynamicIslandOverlay(context)
    private val pendingIntents = ConcurrentHashMap<String, PendingIntent>()
    private val mediaControllers = ConcurrentHashMap<String, MediaController>()
    private val packageMap = ConcurrentHashMap<String, String>()
    private var lastPluggedIn = false
    private var lastBtConnected = false
    private var lastRingerMode = -1
    private var lastRotationLocked = false
    private var recordStartElapsedMs = 0L
    private var expiryRunnable: Runnable? = null
    private var lastFlashLevel = 0
    private var lastFlashMaxLevel = 0
    private var chargingPersistentEnabled = false
    private var nowBarTempAlwaysOn = false
    private var currentMode = MagicBarMode.Default

    private val settingsObserver =
        object : ContentObserver(mainHandler) {
            override fun onChange(selfChange: Boolean) {
                loadSettings()
            }
        }

    private val ringerReceiver =
        object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action != AudioManager.RINGER_MODE_CHANGED_ACTION) return
                val mode = intent.getIntExtra(AudioManager.EXTRA_RINGER_MODE, AudioManager.RINGER_MODE_NORMAL)
                if (lastRingerMode == -1) {
                    lastRingerMode = mode
                    return
                }
                if (mode != lastRingerMode) {
                    lastRingerMode = mode
                    val (title, badge, accent) =
                        when (mode) {
                            AudioManager.RINGER_MODE_SILENT -> Triple("Silent", "OFF", MagicBarAccent.Amber)
                            AudioManager.RINGER_MODE_VIBRATE -> Triple("Vibrate", "VIB", MagicBarAccent.Purple)
                            else -> Triple("Ring", "ON", MagicBarAccent.Cyan)
                        }
                    MagicBarHub.pushTransient(
                        MagicBarItem(
                            id = "sys_ringer",
                            category = MagicBarCategory.Ringer,
                            title = title,
                            subtitle = "Sound mode changed",
                            badgeText = badge,
                            accent = accent,
                        ),
                        durationMs = 2400L,
                    )
                    scheduleExpiryCheck()
                }
            }
        }

    override fun start() {
        MagicBarHub.actionHandler = this
        registerSettingsObserver()
        loadSettings()
        updateEnvironment()

        // Drive DynamicIslandOverlay cleanly on the main thread.
        scope.launch {
            MagicBarHub.uiState.collect { uiState ->
                mainHandler.post { overlay.syncVisibility(uiState) }
            }
        }

        // Watch orientation changes via a lightweight periodic/config check.
        scope.launch {
            while (true) {
                updateEnvironment()
                delay(1500L)
            }
        }

        registerPolicyCallbacks()
        collectInteractors()
        registerRingerBroadcast()
        registerForegroundAppWatcher()

        // Live media position so the expanded player can show a real scrubber without flickering
        // the compact Dynamic Island (assets map & updatedAtMs are kept untouched).
        scope.launch {
            while (true) {
                delay(1000L)
                val m = MagicBarHub.uiState.value.items.firstOrNull { it.id == "sys_media" } ?: continue
                if (!m.isPlaying) continue
                val key = m.mediaKey ?: continue
                val (pos, dur) = mediaPosition(key)
                if (dur > 0L && kotlin.math.abs(pos - m.positionMs) >= 250L) {
                    MagicBarHub.upsertPersistent(
                        m.copy(positionMs = pos, durationMs = dur, progress = pos.toFloat() / dur)
                    )
                }
            }
        }

        // Live battery wattage / decimal % while charging, plus Now Bar always-on battery temp.
        scope.launch {
            var tick = 0
            while (true) {
                delay(2000L)
                tick++
                if (batteryController.isPluggedIn) {
                    val item = buildChargingItem(currentBatteryLevel())
                    if (chargingPersistentEnabled) {
                        MagicBarHub.upsertPersistent(item)
                    } else if (MagicBarHub.uiState.value.items.any { it.id == "sys_charging" }) {
                        MagicBarHub.updateTransientInPlace(item)
                    }
                }
                if (tick % 2 == 0) {
                    syncBatteryTempItem()
                }
            }
        }
    }

    private fun isIndonesian(): Boolean = java.util.Locale.getDefault().language == "in"

    private fun connectedLabel(n: Int): String =
        when {
            n <= 0 -> if (isIndonesian()) "Aktif" else "On"
            isIndonesian() -> "Tersambung $n"
            else -> "Connected $n"
        }

    private fun mediaPosition(key: String): Pair<Long, Long> {
        val c = mediaControllers[key] ?: return 0L to 0L
        val st = c.playbackState ?: return 0L to 0L
        val dur = c.metadata?.getLong(android.media.MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        var pos = st.position
        if (st.state == android.media.session.PlaybackState.STATE_PLAYING) {
            pos += ((SystemClock.elapsedRealtime() - st.lastPositionUpdateTime) * st.playbackSpeed).toLong()
        }
        val maxPos = if (dur > 0L) dur else Long.MAX_VALUE
        return pos.coerceIn(0L, maxPos) to dur.coerceAtLeast(0L)
    }

    private data class BatteryTelemetry(
        val level: Int,
        val scale: Int,
        val isFull: Boolean,
        val decimalPct: Double,
        val decimalPctText: String,
        val watts: Double,
        val wattText: String,
        val tempTenthsC: Int,
        val tempText: String,
        val voltageMv: Int,
    )

    private fun readBatteryTelemetry(fallbackLevel: Int): BatteryTelemetry {
        val bm = context.getSystemService(BatteryManager::class.java)
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, fallbackLevel) ?: fallbackLevel
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
            ?: BatteryManager.BATTERY_STATUS_UNKNOWN
        val isFull = status == BatteryManager.BATTERY_STATUS_FULL || (scale > 0 && level >= scale)
        val rawCurrent = kotlin.math.abs(bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) ?: 0)
        val microAmps = MagicBarFormat.normalizeMicroAmps(rawCurrent)
        val voltageMv = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        val watts = (microAmps / 1_000_000.0) * (voltageMv / 1000.0)
        val chargeCounter =
            (bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER) ?: 0)
                .takeIf { it > 0 }
                ?: (intent?.getIntExtra(BatteryManager.EXTRA_CHARGE_COUNTER, 0) ?: 0)
        val maxCap = intent?.getIntExtra(BatteryManager.EXTRA_MAXIMUM_CAPACITY, 0) ?: 0
        val decPct = MagicBarFormat.computeDecimalPercent(level, scale, chargeCounter, maxCap, isFull)
        val tempTenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        return BatteryTelemetry(
            level = level.coerceIn(0, 100),
            scale = scale,
            isFull = isFull,
            decimalPct = decPct,
            decimalPctText = MagicBarFormat.formatDecimalPercent(decPct),
            watts = watts,
            wattText = MagicBarFormat.formatWatts(watts),
            tempTenthsC = tempTenths,
            tempText = if (tempTenths > 0) MagicBarFormat.formatTempC(tempTenths) else "",
            voltageMv = voltageMv,
        )
    }

    private fun buildChargingItem(fallbackLevel: Int): MagicBarItem {
        val t = readBatteryTelemetry(fallbackLevel)
        val id = isIndonesian()
        val statusText =
            when {
                t.isFull -> if (id) "Baterai penuh" else "Battery full"
                t.watts >= 18.0 -> if (id) "Pengisian cepat" else "Fast charging"
                t.watts >= 1.0 -> if (id) "Mengisi daya" else "Charging"
                else -> if (id) "Daya terhubung" else "Power connected"
            }
        val subtitle =
            buildString {
                append(t.wattText)
                if (t.tempText.isNotEmpty()) {
                    append(" • ")
                    append(t.tempText)
                }
                append(" • ")
                append(statusText)
            }
        return MagicBarItem(
            id = "sys_charging",
            category = MagicBarCategory.Charging,
            title =
                if (t.isFull) (if (id) "Terisi penuh" else "Fully charged")
                else (if (id) "Mengisi daya" else "Charging"),
            subtitle = subtitle,
            badgeText = t.wattText,
            compactText = t.decimalPctText,
            level = t.level,
            progress = (t.decimalPct / 100.0).toFloat().coerceIn(0f, 1f),
            accent = MagicBarAccent.Emerald,
            decimalPercentText = t.decimalPctText,
            wattageText = t.wattText,
            tempText = t.tempText,
        )
    }

    private fun syncChargingState(pluggedIn: Boolean, level: Int, justPluggedIn: Boolean) {
        if (!pluggedIn) {
            MagicBarHub.removePersistent("sys_charging")
            return
        }
        val item = buildChargingItem(level)
        if (chargingPersistentEnabled) {
            MagicBarHub.upsertPersistent(item)
        } else {
            MagicBarHub.removePersistent("sys_charging")
            if (justPluggedIn) {
                MagicBarHub.pushTransient(item, durationMs = 4500L)
                scheduleExpiryCheck()
            }
        }
    }

    private fun syncBatteryTempItem() {
        if (currentMode != MagicBarMode.NowBar || !nowBarTempAlwaysOn) {
            MagicBarHub.removePersistent("sys_battery_temp")
            return
        }
        val t = readBatteryTelemetry(currentBatteryLevel())
        if (t.tempTenthsC <= 0) return
        val id = isIndonesian()
        val band =
            when {
                t.tempTenthsC >= 400 -> if (id) "Panas" else "Warm/Hot"
                t.tempTenthsC >= 355 -> if (id) "Hangat" else "Warm"
                else -> if (id) "Normal" else "Cool"
            }
        val voltageText =
            if (t.voltageMv > 0) {
                String.format(java.util.Locale.US, "%.2f V", t.voltageMv / 1000.0).replace('.', ',')
            } else {
                ""
            }
        val subtitle = if (voltageText.isNotEmpty()) "$band • $voltageText" else band
        MagicBarHub.upsertPersistent(
            MagicBarItem(
                id = "sys_battery_temp",
                category = MagicBarCategory.BatteryTemp,
                title = if (id) "Suhu Baterai" else "Battery Temp",
                subtitle = subtitle,
                badgeText = t.tempText,
                compactText = t.tempText,
                tempText = t.tempText,
                level = t.level,
                accent = MagicBarFormat.batteryTempAccent(t.tempTenthsC),
            )
        )
    }

    private fun updateFlashlightItem(enabled: Boolean, level: Int, maxLevel: Int) {
        if (!enabled) {
            MagicBarHub.removePersistent("sys_flashlight")
            return
        }
        val id = isIndonesian()
        val hasLevels = maxLevel > 1 && level > 0
        val pct = if (hasLevels) ((level.toFloat() / maxLevel.toFloat()) * 100f).toInt().coerceIn(1, 100) else 0
        val subtitle =
            when {
                hasLevels && id -> "Kecerahan $pct% • Ketuk untuk mengatur"
                hasLevels -> "Brightness $pct% • Tap to adjust"
                id -> "Ketuk tombol untuk mematikan"
                else -> "Tap button to turn off"
            }
        MagicBarHub.upsertPersistent(
            MagicBarItem(
                id = "sys_flashlight",
                category = MagicBarCategory.Flashlight,
                title = if (id) "Senter Aktif" else "Flashlight On",
                subtitle = subtitle,
                badgeText = if (hasLevels) "$pct%" else (if (id) "AKTIF" else "ON"),
                compactText = if (hasLevels) "$pct%" else (if (id) "Senter" else "Torch"),
                progress = if (hasLevels) level.toFloat() / maxLevel.toFloat() else null,
                accent = MagicBarAccent.Amber,
                flashLevel = level,
                flashMaxLevel = maxLevel,
                primaryAction =
                    if (hasLevels) MagicBarAction(MagicBarActionKind.FlashlightDim, "−")
                    else MagicBarAction(MagicBarActionKind.TurnOffFlashlight, if (id) "Matikan" else "Turn Off", isPrimary = true),
                secondaryAction =
                    if (hasLevels)
                        MagicBarAction(MagicBarActionKind.TurnOffFlashlight, if (id) "Matikan" else "Turn Off", isPrimary = true)
                    else null,
                tertiaryAction =
                    if (hasLevels) MagicBarAction(MagicBarActionKind.FlashlightBrighten, "+")
                    else null,
            )
        )
    }

    private fun updateEnvironment() {
        val isLand = context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val prevLand = MagicBarHub.uiState.value.isLandscape
        MagicBarHub.updateEnvironment(isLandscape = isLand, isFullscreen = false)
        if (isLand != prevLand) {
            mainHandler.post { overlay.refreshLayout() }
        }
    }

    private fun registerSettingsObserver() {
        val resolver = context.contentResolver
        val keys = buildList {
            add(MagicBarSettings.KEY_MODE)
            add(MagicBarSettings.KEY_NB_STATUSBAR)
            add(MagicBarSettings.KEY_NB_SHADE)
            add(MagicBarSettings.KEY_NB_LOCKSCREEN)
            add(MagicBarSettings.KEY_NB_BATTERY_TEMP_ALWAYS_ON)
            add(MagicBarSettings.KEY_HIDE_LANDSCAPE)
            add(MagicBarSettings.KEY_ISLAND_ALWAYS_ON)
            add(MagicBarSettings.KEY_ISLAND_LENGTH_DP)
            add(MagicBarSettings.KEY_CHARGING_PERSISTENT)
            add(MagicBarSettings.KEY_DISABLED_PACKAGES)
            MagicBarCategory.entries.forEach { add(it.settingKey) }
        }
        for (key in keys) {
            resolver.registerContentObserver(
                Settings.Secure.getUriFor(key),
                false,
                settingsObserver,
            )
        }
    }

    private fun loadSettings() {
        val r = context.contentResolver
        val mode = MagicBarMode.from(Settings.Secure.getInt(r, MagicBarSettings.KEY_MODE, MagicBarMode.Default.value))
        val nbStatus = Settings.Secure.getInt(r, MagicBarSettings.KEY_NB_STATUSBAR, 1) != 0
        val nbShade = Settings.Secure.getInt(r, MagicBarSettings.KEY_NB_SHADE, 1) != 0
        val nbLock = Settings.Secure.getInt(r, MagicBarSettings.KEY_NB_LOCKSCREEN, 1) != 0
        val nbTempAlwaysOn = Settings.Secure.getInt(r, MagicBarSettings.KEY_NB_BATTERY_TEMP_ALWAYS_ON, 0) != 0
        val hideLand = Settings.Secure.getInt(r, MagicBarSettings.KEY_HIDE_LANDSCAPE, 1) != 0
        val islandAlwaysOn = Settings.Secure.getInt(r, MagicBarSettings.KEY_ISLAND_ALWAYS_ON, 0) != 0
        val islandLengthDp =
            Settings.Secure.getInt(r, MagicBarSettings.KEY_ISLAND_LENGTH_DP, 0)
                .coerceIn(MagicBarSettings.MIN_ISLAND_LENGTH_DP, MagicBarSettings.MAX_ISLAND_LENGTH_DP)
        val chargingPersistent = Settings.Secure.getInt(r, MagicBarSettings.KEY_CHARGING_PERSISTENT, 0) != 0
        currentMode = mode
        nowBarTempAlwaysOn = nbTempAlwaysOn
        chargingPersistentEnabled = chargingPersistent
        val disabledPkgs =
            Settings.Secure.getString(r, MagicBarSettings.KEY_DISABLED_PACKAGES)
                ?.split(",")
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?.toSet() ?: emptySet()
        val overrides = LinkedHashMap<MagicBarCategory, Boolean>()
        for (cat in MagicBarCategory.entries) {
            val raw = Settings.Secure.getInt(r, cat.settingKey, -1)
            if (raw == 0 || raw == 1) overrides[cat] = (raw == 1)
        }
        MagicBarHub.updateSettings(
            MagicBarSettings(
                mode = mode,
                nowBarStatusBar = nbStatus,
                nowBarShade = nbShade,
                nowBarLockscreen = nbLock,
                nowBarBatteryTempAlwaysOn = nbTempAlwaysOn,
                hideInLandscape = hideLand,
                islandAlwaysOn = islandAlwaysOn,
                islandLengthDp = islandLengthDp,
                chargingPersistent = chargingPersistent,
                categoryOverrides = overrides,
                disabledPackages = disabledPkgs,
            )
        )
        syncChargingState(batteryController.isPluggedIn, currentBatteryLevel(), justPluggedIn = false)
        syncBatteryTempItem()
    }

    private fun registerRingerBroadcast() {
        val am = context.getSystemService(AudioManager::class.java)
        lastRingerMode = am?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL
        context.registerReceiver(
            ringerReceiver,
            IntentFilter(AudioManager.RINGER_MODE_CHANGED_ACTION),
            Context.RECEIVER_EXPORTED,
        )
    }

    private fun refreshForegroundPackage() {
        try {
            val task = ActivityManagerWrapper.getInstance().runningTask
            val pkg = task?.topActivity?.packageName ?: task?.baseActivity?.packageName ?: ""
            if (pkg.isNotEmpty()) {
                MagicBarHub.updateForegroundPackage(pkg)
            }
        } catch (_: Throwable) {}
    }

    private fun registerForegroundAppWatcher() {
        refreshForegroundPackage()
        TaskStackChangeListeners.getInstance()
            .registerTaskStackListener(
                object : TaskStackChangeListener {
                    override fun onTaskMovedToFront(taskInfo: ActivityManager.RunningTaskInfo) {
                        val pkg =
                            taskInfo.topActivity?.packageName
                                ?: taskInfo.baseActivity?.packageName
                                ?: ""
                        if (pkg.isNotEmpty()) {
                            MagicBarHub.updateForegroundPackage(pkg)
                        }
                    }

                    override fun onTaskStackChanged() {
                        refreshForegroundPackage()
                    }
                }
            )
    }

    private fun registerPolicyCallbacks() {
        // 1. Battery (Charging transient or persistent with live wattage & decimal %, plus Battery Saver)
        lastPluggedIn = batteryController.isPluggedIn
        batteryController.addCallback(
            object : BatteryController.BatteryStateChangeCallback {
                override fun onBatteryLevelChanged(level: Int, pluggedIn: Boolean, charging: Boolean) {
                    val justPlugged = pluggedIn && !lastPluggedIn
                    syncChargingState(pluggedIn, level, justPluggedIn = justPlugged)
                    lastPluggedIn = pluggedIn
                    if (batteryController.isPowerSave) {
                        updateBatterySaverItem(level)
                    }
                    syncBatteryTempItem()
                }

                override fun onPowerSaveChanged(isPowerSave: Boolean) {
                    if (isPowerSave) {
                        updateBatterySaverItem(currentBatteryLevel())
                    } else {
                        MagicBarHub.removePersistent("sys_battery_saver")
                    }
                }
            }
        )
        if (batteryController.isPluggedIn && chargingPersistentEnabled) {
            syncChargingState(pluggedIn = true, level = currentBatteryLevel(), justPluggedIn = false)
        }
        if (batteryController.isPowerSave) updateBatterySaverItem(currentBatteryLevel())
        syncBatteryTempItem()

        // 2. Hotspot
        hotspotController.addCallback(
            object : HotspotController.Callback {
                override fun onHotspotChanged(enabled: Boolean, numDevices: Int) {
                    if (enabled) {
                        val devs = connectedLabel(numDevices)
                        MagicBarHub.upsertPersistent(
                            MagicBarItem(
                                id = "sys_hotspot",
                                category = MagicBarCategory.Hotspot,
                                title = if (isIndonesian()) "Hotspot Aktif" else "Hotspot Active",
                                subtitle = devs,
                                badgeText = devs,
                                compactText = devs,
                                count = numDevices,
                                accent = MagicBarAccent.Cyan,
                                primaryAction =
                                    MagicBarAction(MagicBarActionKind.TurnOffHotspot, "Turn Off", isDestructive = true),
                                secondaryAction = MagicBarAction(MagicBarActionKind.OpenApp, "Settings"),
                                updatedAtMs = SystemClock.elapsedRealtime(),
                            )
                        )
                    } else {
                        MagicBarHub.removePersistent("sys_hotspot")
                    }
                }
            }
        )

        // 3. Flashlight (with adjustable strength levels via FlashlightInteractor when supported)
        flashlightController.addCallback(
            object : FlashlightController.FlashlightListener {
                override fun onFlashlightChanged(enabled: Boolean) {
                    updateFlashlightItem(enabled, lastFlashLevel, lastFlashMaxLevel)
                }

                override fun onFlashlightError() {
                    MagicBarHub.removePersistent("sys_flashlight")
                }

                override fun onFlashlightAvailabilityChanged(available: Boolean) {
                    if (!available) MagicBarHub.removePersistent("sys_flashlight")
                }
            }
        )
        if (flashlightController.isEnabled) {
            updateFlashlightItem(true, lastFlashLevel, lastFlashMaxLevel)
        }

        // 4. Do Not Disturb (ZenMode)
        zenModeController.addCallback(
            object : ZenModeController.Callback {
                override fun onZenChanged(zen: Int) {
                    updateDnd(zen, zenModeController.config)
                }

                override fun onConfigChanged(config: ZenModeConfig?) {
                    updateDnd(zenModeController.zen, config)
                }
            }
        )
        updateDnd(zenModeController.zen, zenModeController.config)

        // 5. Data Saver
        dataSaverController.addCallback { saving ->
            if (saving) {
                MagicBarHub.upsertPersistent(
                    MagicBarItem(
                        id = "sys_data_saver",
                        category = MagicBarCategory.DataSaver,
                        title = "Data Saver On",
                        subtitle = "Background data restricted",
                        badgeText = "ON",
                        compactText = "Saver",
                        accent = MagicBarAccent.Blue,
                        primaryAction =
                            MagicBarAction(MagicBarActionKind.TurnOffDataSaver, "Turn Off", isPrimary = true),
                        updatedAtMs = SystemClock.elapsedRealtime(),
                    )
                )
            } else {
                MagicBarHub.removePersistent("sys_data_saver")
            }
        }

        // 6. Next Alarm (opt-in; shown when alarm is within 60 minutes)
        nextAlarmController.addCallback { alarm: AlarmManager.AlarmClockInfo? ->
            if (alarm == null) {
                MagicBarHub.removePersistent("sys_alarm")
                return@addCallback
            }
            val deltaMs = alarm.triggerTime - System.currentTimeMillis()
            if (deltaMs in 1..3_600_000L) {
                val formatted = DateFormat.getTimeFormat(context).format(Date(alarm.triggerTime))
                val minsLeft = (deltaMs / 60_000L).coerceAtLeast(1L)
                MagicBarHub.upsertPersistent(
                    MagicBarItem(
                        id = "sys_alarm",
                        category = MagicBarCategory.Alarm,
                        title = "Alarm at $formatted",
                        subtitle = "Rings in $minsLeft min",
                        badgeText = formatted,
                        compactText = formatted,
                        accent = MagicBarAccent.Amber,
                        primaryAction = MagicBarAction(MagicBarActionKind.OpenAlarmApp, "Open Clock", isPrimary = true),
                        updatedAtMs = SystemClock.elapsedRealtime(),
                    )
                )
            } else {
                MagicBarHub.removePersistent("sys_alarm")
            }
        }

        // 7. Bluetooth device connected transient
        lastBtConnected = bluetoothController.isBluetoothConnected
        bluetoothController.addCallback(
            object : BluetoothController.Callback {
                override fun onBluetoothStateChange(enabled: Boolean) {}

                override fun onBluetoothDevicesChanged() {
                    val connected = bluetoothController.isBluetoothConnected
                    if (connected && !lastBtConnected) {
                        val name = bluetoothController.connectedDeviceName?.takeIf { it.isNotBlank() } ?: "Bluetooth"
                        val lvl = bluetoothController.batteryLevel.takeIf { it in 0..100 }
                        MagicBarHub.pushTransient(
                            MagicBarItem(
                                id = "sys_bt",
                                category = MagicBarCategory.Bluetooth,
                                title = name,
                                subtitle = "Bluetooth connected",
                                badgeText = lvl?.let { "$it%" } ?: "BT",
                                compactText = name.take(10),
                                level = lvl,
                                accent = MagicBarAccent.Blue,
                                primaryAction =
                                    MagicBarAction(MagicBarActionKind.OpenBluetoothSettings, "Settings"),
                            ),
                            durationMs = 3200L,
                        )
                        scheduleExpiryCheck()
                    }
                    lastBtConnected = connected
                }
            }
        )

        // 8. Cast devices
        castController.addCallback {
            val active = castController.castDevices.firstOrNull { it.isCasting }
            if (active != null) {
                MagicBarHub.upsertPersistent(
                    MagicBarItem(
                        id = "sys_cast",
                        category = MagicBarCategory.Cast,
                        title = active.name?.takeIf { it.isNotBlank() } ?: "Casting Screen",
                        subtitle = active.description ?: "Connected",
                        badgeText = "CAST",
                        compactText = "Cast",
                        castDeviceId = active.id,
                        accent = MagicBarAccent.Cyan,
                        primaryAction = MagicBarAction(MagicBarActionKind.StopCast, "Stop Cast", isDestructive = true),
                        updatedAtMs = SystemClock.elapsedRealtime(),
                    )
                )
            } else {
                MagicBarHub.removePersistent("sys_cast")
            }
        }

        // 9. Rotation lock transient
        lastRotationLocked = rotationLockController.isRotationLocked
        rotationLockController.addCallback { locked, _ ->
            if (locked != lastRotationLocked) {
                lastRotationLocked = locked
                MagicBarHub.pushTransient(
                    MagicBarItem(
                        id = "sys_rotation",
                        category = MagicBarCategory.Rotation,
                        title = if (locked) "Rotation Locked" else "Auto-Rotate",
                        subtitle = if (locked) "Portrait lock enabled" else "Orientation unlocked",
                        badgeText = if (locked) "LOCK" else "AUTO",
                        accent = MagicBarAccent.Cyan,
                    ),
                    durationMs = 2100L,
                )
                scheduleExpiryCheck()
            }
        }

        // 10. Privacy dot indicators (Camera / Mic / Location)
        privacyItemController.addCallback(
            object : PrivacyItemController.Callback {
                override fun onPrivacyItemsChanged(privacyItems: List<PrivacyItem>) {
                    var flags = 0
                    var label = ""
                    for (p in privacyItems) {
                        when (p.privacyType) {
                            PrivacyType.TYPE_CAMERA -> {
                                flags = flags or MagicBarQueue.PRIVACY_CAMERA
                                label = "Camera"
                            }
                            PrivacyType.TYPE_MICROPHONE -> {
                                flags = flags or MagicBarQueue.PRIVACY_MIC
                                if (label.isEmpty()) label = "Microphone"
                            }
                            PrivacyType.TYPE_LOCATION -> {
                                flags = flags or MagicBarQueue.PRIVACY_LOCATION
                                if (label.isEmpty()) label = "Location"
                            }
                            else -> Unit
                        }
                    }
                    if (flags != 0) {
                        MagicBarHub.upsertPersistent(
                            MagicBarItem(
                                id = "sys_privacy",
                                category = MagicBarCategory.Privacy,
                                title = "$label in use",
                                subtitle = privacyItems.firstOrNull()?.application?.packageName ?: "",
                                compactText = label,
                                privacyFlags = flags,
                                accent =
                                    if ((flags and MagicBarQueue.PRIVACY_CAMERA) != 0) MagicBarAccent.Emerald
                                    else if ((flags and MagicBarQueue.PRIVACY_MIC) != 0) MagicBarAccent.Amber
                                    else MagicBarAccent.Blue,
                                updatedAtMs = SystemClock.elapsedRealtime(),
                            )
                        )
                    } else {
                        MagicBarHub.removePersistent("sys_privacy")
                    }
                }
            }
        )
    }

    private fun updateBatterySaverItem(level: Int) {
        MagicBarHub.upsertPersistent(
            MagicBarItem(
                id = "sys_battery_saver",
                category = MagicBarCategory.BatterySaver,
                title = "Battery Saver",
                subtitle = "$level% remaining • Performance limited",
                badgeText = "$level%",
                compactText = "$level%",
                level = level,
                accent = MagicBarAccent.Amber,
                primaryAction =
                    MagicBarAction(MagicBarActionKind.TurnOffBatterySaver, "Turn Off", isPrimary = true),
                updatedAtMs = SystemClock.elapsedRealtime(),
            )
        )
    }

    private fun updateDnd(zen: Int, config: ZenModeConfig?) {
        if (zen != Settings.Global.ZEN_MODE_OFF) {
            val raw = config?.manualRule?.enabler?.takeIf { it.isNotBlank() }
            val subtitle =
                if (raw != null && !raw.contains(".")) raw else "Notifications silenced"
            MagicBarHub.upsertPersistent(
                MagicBarItem(
                    id = "sys_dnd",
                    category = MagicBarCategory.Dnd,
                    title = "Do Not Disturb",
                    subtitle = subtitle,
                    badgeText = "DND",
                    compactText = "DND",
                    accent = MagicBarAccent.Purple,
                    primaryAction =
                        MagicBarAction(MagicBarActionKind.TurnOffDnd, "Turn Off", isPrimary = true),
                    updatedAtMs = SystemClock.elapsedRealtime(),
                )
            )
        } else {
            MagicBarHub.removePersistent("sys_dnd")
        }
    }

    private fun collectInteractors() {
        // Observe torch strength levels on Android 17 devices that support adjustable brightness.
        scope.launch {
            flashlightInteractor.state.collect { model ->
                when (model) {
                    is FlashlightModel.Available.Level -> {
                        lastFlashLevel = model.level
                        lastFlashMaxLevel = model.max
                        updateFlashlightItem(model.enabled, model.level, model.max)
                    }
                    is FlashlightModel.Available.Binary -> {
                        lastFlashLevel = 0
                        lastFlashMaxLevel = 0
                        updateFlashlightItem(model.enabled, 0, 0)
                    }
                    else -> Unit
                }
            }
        }

        // Hide lockscreen Now Bar pill while the notification shade is expanded.
        scope.launch {
            shadeInteractor.isAnyExpanded.collect { expanded ->
                MagicBarHub.updateShadeExpanded(expanded)
            }
        }

        // VPN
        scope.launch {
            vpnInteractor.vpnState.collect { vpn ->
                if (vpn.isEnabled) {
                    MagicBarHub.upsertPersistent(
                        MagicBarItem(
                            id = "sys_vpn",
                            category = MagicBarCategory.Vpn,
                            title = "VPN Connected",
                            subtitle = if (vpn.isValidated) "Traffic encrypted & verified" else "Connecting...",
                            badgeText = "VPN",
                            compactText = "VPN",
                            accent = MagicBarAccent.Blue,
                            primaryAction = MagicBarAction(MagicBarActionKind.OpenVpnSettings, "Manage"),
                            updatedAtMs = SystemClock.elapsedRealtime(),
                        )
                    )
                } else {
                    MagicBarHub.removePersistent("sys_vpn")
                }
            }
        }

        // Ongoing Calls
        scope.launch {
            ongoingCallInteractor.ongoingCallState.collect { state ->
                when (state) {
                    is OngoingCallModel.InCall -> {
                        val elapsedStart =
                            if (state.startTimeMs > 0L) {
                                SystemClock.elapsedRealtime() -
                                    (System.currentTimeMillis() - state.startTimeMs).coerceAtLeast(0L)
                            } else {
                                SystemClock.elapsedRealtime()
                            }
                        state.intent?.let { pendingIntents["sys_call"] = it }
                        packageMap["sys_call"] = state.packageName
                        MagicBarHub.upsertPersistent(
                            MagicBarItem(
                                id = "sys_call",
                                category = MagicBarCategory.Call,
                                title = state.appName.ifBlank { "Active Call" },
                                subtitle = "Ongoing call",
                                packageName = state.packageName,
                                isChronometer = state.startTimeMs > 0L,
                                chronometerBaseMs = elapsedStart,
                                accent = MagicBarAccent.Emerald,
                                primaryAction = MagicBarAction(MagicBarActionKind.OpenApp, "Return to Call", isPrimary = true),
                                updatedAtMs = SystemClock.elapsedRealtime(),
                            )
                        )
                    }
                    OngoingCallModel.NoCall -> {
                        pendingIntents.remove("sys_call")
                        packageMap.remove("sys_call")
                        MagicBarHub.removePersistent("sys_call")
                    }
                }
            }
        }

        // Screen Recording
        scope.launch {
            screenRecordChipInteractor.screenRecordState.collect { rec ->
                when (rec) {
                    is ScreenRecordChipModel.Recording -> {
                        if (recordStartElapsedMs == 0L) recordStartElapsedMs = SystemClock.elapsedRealtime()
                        MagicBarHub.upsertPersistent(
                            MagicBarItem(
                                id = "sys_screen_record",
                                category = MagicBarCategory.ScreenRecord,
                                title = "Screen Recording",
                                subtitle =
                                    if (rec.recordedTask != null) "Recording single app"
                                    else "Recording entire screen",
                                isChronometer = true,
                                chronometerBaseMs = recordStartElapsedMs,
                                accent = MagicBarAccent.Red,
                                primaryAction =
                                    MagicBarAction(MagicBarActionKind.StopScreenRecord, "Stop", isDestructive = true),
                                updatedAtMs = SystemClock.elapsedRealtime(),
                            )
                        )
                    }
                    is ScreenRecordChipModel.Starting -> {
                        recordStartElapsedMs = 0L
                        MagicBarHub.upsertPersistent(
                            MagicBarItem(
                                id = "sys_screen_record",
                                category = MagicBarCategory.ScreenRecord,
                                title = "Starting Recording",
                                subtitle = "Get ready...",
                                badgeText = "REC",
                                accent = MagicBarAccent.Red,
                                updatedAtMs = SystemClock.elapsedRealtime(),
                            )
                        )
                    }
                    ScreenRecordChipModel.DoingNothing -> {
                        recordStartElapsedMs = 0L
                        MagicBarHub.removePersistent("sys_screen_record")
                    }
                }
            }
        }

        // Screen share / projection
        scope.launch {
            mediaProjectionChipInteractor.projection.collect { proj ->
                if (proj is ProjectionChipModel.Projecting) {
                    val isCast = proj.receiver == ProjectionChipModel.Receiver.CastToOtherDevice
                    MagicBarHub.upsertPersistent(
                        MagicBarItem(
                            id = "sys_projection",
                            category = if (isCast) MagicBarCategory.Cast else MagicBarCategory.ScreenRecord,
                            title = if (isCast) "Casting Display" else "Sharing Screen",
                            subtitle = proj.projectionState.hostPackage,
                            badgeText = if (isCast) "CAST" else "SHARE",
                            packageName = proj.projectionState.hostPackage,
                            accent = if (isCast) MagicBarAccent.Cyan else MagicBarAccent.Red,
                            updatedAtMs = SystemClock.elapsedRealtime(),
                        )
                    )
                } else {
                    MagicBarHub.removePersistent("sys_projection")
                }
            }
        }

        // Promoted Notifications (Android 17 Live Updates: Delivery, Navigation, Timer, Progress)
        scope.launch {
            promotedNotificationsInteractor.aodPromotedNotification.collect { model ->
                val priv = model?.privateVersion
                if (
                    priv == null ||
                        priv.style == PromotedNotificationContentModel.Style.Ineligible ||
                        CLOCK_PACKAGES.any { priv.identity.key.contains(it) }
                ) {
                    MagicBarHub.removePersistent("sys_promoted")
                    return@collect
                }
                val isTimer = priv.time is PromotedNotificationContentModel.When.Chronometer && priv.time.isCountDown
                val progressFrac =
                    priv.oldProgress?.takeIf { it.max > 0 && !it.isIndeterminate }?.let {
                        it.progress.toFloat() / it.max.toFloat()
                    }
                val chrono = priv.time as? PromotedNotificationContentModel.When.Chronometer
                MagicBarHub.upsertPersistent(
                    MagicBarItem(
                        id = "sys_promoted",
                        category = if (isTimer) MagicBarCategory.Timer else MagicBarCategory.LiveUpdate,
                        title = priv.title?.toString()?.takeIf { it.isNotBlank() } ?: priv.appName?.toString() ?: "Live Update",
                        subtitle = priv.text?.toString() ?: priv.appName?.toString() ?: "",
                        badgeText = priv.shortCriticalText ?: "",
                        compactText = priv.shortCriticalText ?: priv.title?.toString()?.take(12) ?: "",
                        progress = progressFrac,
                        isChronometer = chrono != null,
                        chronometerBaseMs = chrono?.elapsedRealtimeMillis ?: 0L,
                        isCountDown = chrono?.isCountDown ?: false,
                        accent = if (isTimer) MagicBarAccent.Amber else MagicBarAccent.Cyan,
                        updatedAtMs = SystemClock.elapsedRealtime(),
                    )
                )
            }
        }

        // Media entries
        scope.launch {
            mediaDataRepository.mediaEntries.collect { entries ->
                val activeEntry =
                    entries.entries.firstOrNull { it.value.active && it.value.isPlaying == true }
                        ?: entries.entries.firstOrNull { it.value.active }
                if (activeEntry == null) {
                    mediaControllers.clear()
                    pendingIntents.remove("sys_media")
                    packageMap.remove("sys_media")
                    MagicBarHub.removePersistent("sys_media")
                    return@collect
                }
                val (key, data) = activeEntry
                data.token?.let { tok ->
                    mediaControllers[key] = MediaController(context, tok)
                }
                data.clickIntent?.let { pendingIntents["sys_media"] = it }
                packageMap["sys_media"] = data.packageName
                val playing = data.isPlaying == true
                val artBitmap = loadBitmapFromIcon(data.artwork)
                val (posMs, durMs) = mediaPosition(key)
                MagicBarHub.upsertPersistent(
                    MagicBarItem(
                        id = "sys_media",
                        category = MagicBarCategory.Media,
                        title = data.song?.toString()?.takeIf { it.isNotBlank() } ?: data.app ?: "Media",
                        subtitle = data.artist?.toString().orEmpty(),
                        compactText = data.song?.toString()?.take(12).orEmpty(),
                        packageName = data.packageName,
                        isPlaying = playing,
                        positionMs = posMs,
                        durationMs = durMs,
                        progress = if (durMs > 0L) posMs.toFloat() / durMs else null,
                        mediaKey = key,
                        accent = MagicBarAccent.Cyan,
                        primaryAction = MagicBarAction(MagicBarActionKind.MediaPrev, "Prev"),
                        secondaryAction =
                            MagicBarAction(
                                MagicBarActionKind.MediaPlayPause,
                                if (playing) "Pause" else "Play",
                                isPrimary = true,
                            ),
                        tertiaryAction = MagicBarAction(MagicBarActionKind.MediaNext, "Next"),
                        updatedAtMs = SystemClock.elapsedRealtime(),
                    ),
                    asset = MagicBarAsset(artwork = artBitmap, contentIntent = data.clickIntent),
                )
            }
        }

        // Clock app: Timer & Stopwatch, parsing Android 17 Notification.MetricStyle extras.
        scope.launch {
            activeNotificationsInteractor.allRepresentativeNotifications.collect { all ->
                val clock =
                    all.values.firstOrNull { n ->
                        n.packageName in CLOCK_PACKAGES &&
                            (n.isOngoingEvent || n.isForegroundService) &&
                            !n.isRowDismissed
                    }
                if (clock == null) {
                    pendingIntents.remove("sys_clock")
                    packageMap.remove("sys_clock")
                    MagicBarHub.removePersistent("sys_clock")
                    return@collect
                }
                val nowWall = System.currentTimeMillis()
                val nowElapsed = SystemClock.elapsedRealtime()
                val extras = commonNotifCollection.getEntry(clock.key)?.sbn?.notification?.extras
                var targetWallMs = 0L
                var countDown = false
                var metricLabel = ""
                val metrics = extras?.getParcelableArrayList("android.metrics", Bundle::class.java)
                if (metrics != null) {
                    for (metric in metrics) {
                        val valueBundle = metric.getBundle("value") ?: continue
                        val zeroTime = valueBundle.getLong("zeroTime", 0L)
                        if (zeroTime > 0L) {
                            targetWallMs = zeroTime
                            countDown = valueBundle.getBoolean("countDown", true)
                            metricLabel = metric.getString("label").orEmpty()
                            break
                        }
                    }
                }
                if (targetWallMs <= 0L) {
                    if (clock.whenTime <= 0L) {
                        pendingIntents.remove("sys_clock")
                        packageMap.remove("sys_clock")
                        MagicBarHub.removePersistent("sys_clock")
                        return@collect
                    }
                    targetWallMs = clock.whenTime
                    countDown =
                        extras?.getBoolean(
                            Notification.EXTRA_CHRONOMETER_COUNT_DOWN,
                            clock.whenTime > nowWall,
                        ) ?: (clock.whenTime > nowWall)
                }
                val base = nowElapsed + (targetWallMs - nowWall)
                clock.contentIntent?.let { pendingIntents["sys_clock"] = it }
                packageMap["sys_clock"] = clock.packageName
                MagicBarHub.upsertPersistent(
                    MagicBarItem(
                        id = "sys_clock",
                        category = MagicBarCategory.Timer,
                        title = if (countDown) "Timer" else "Stopwatch",
                        subtitle = metricLabel.ifEmpty { clock.appName },
                        packageName = clock.packageName,
                        isChronometer = true,
                        chronometerBaseMs = base,
                        isCountDown = countDown,
                        accent = MagicBarAccent.Amber,
                        primaryAction =
                            MagicBarAction(
                                MagicBarActionKind.OpenApp,
                                if (isIndonesian()) "Buka Jam" else "Open Clock",
                                isPrimary = true,
                            ),
                        updatedAtMs = SystemClock.elapsedRealtime(),
                    )
                )
            }
        }
    }

    private fun loadBitmapFromIcon(icon: Icon?): Bitmap? {
        if (icon == null) return null
        return try {
            val d = icon.loadDrawable(context) ?: return null
            if (d is BitmapDrawable && d.bitmap != null) {
                d.bitmap
            } else {
                val bmp = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
                val c = android.graphics.Canvas(bmp)
                d.setBounds(0, 0, c.width, c.height)
                d.draw(c)
                bmp
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun currentBatteryLevel(): Int {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100) ?: 100
        return if (level >= 0 && scale > 0) (level * 100) / scale else 0
    }

    private fun scheduleExpiryCheck() {
        expiryRunnable?.let { mainHandler.removeCallbacks(it) }
        val nextExpiry = MagicBarHub.pruneExpired() ?: return
        val delayMs = (nextExpiry - SystemClock.elapsedRealtime()).coerceAtLeast(100L)
        val r = Runnable { scheduleExpiryCheck() }
        expiryRunnable = r
        mainHandler.postDelayed(r, delayMs)
    }

    override fun perform(item: MagicBarItem, action: MagicBarAction) {
        when (action.kind) {
            MagicBarActionKind.TurnOffHotspot -> hotspotController.setHotspotEnabled(false)
            MagicBarActionKind.TurnOffFlashlight -> flashlightController.setFlashlight(false)
            MagicBarActionKind.FlashlightDim -> {
                if (item.flashMaxLevel > 1) {
                    flashlightInteractor.setLevel((item.flashLevel - 1).coerceAtLeast(1))
                }
            }
            MagicBarActionKind.FlashlightBrighten -> {
                if (item.flashMaxLevel > 1) {
                    flashlightInteractor.setLevel((item.flashLevel + 1).coerceAtMost(item.flashMaxLevel))
                }
            }
            MagicBarActionKind.TurnOffDnd ->
                zenModeController.setZen(Settings.Global.ZEN_MODE_OFF, null, "HenshinMagicBar")
            MagicBarActionKind.TurnOffBatterySaver -> batteryController.setPowerSaveMode(false)
            MagicBarActionKind.TurnOffDataSaver -> dataSaverController.setDataSaverEnabled(false)
            MagicBarActionKind.StopScreenRecord -> {
                screenRecordChipInteractor.stopRecording()
                MagicBarHub.setExpanded(false)
            }
            MagicBarActionKind.StopCast -> {
                val dev = castController.castDevices.firstOrNull { it.id == item.castDeviceId }
                if (dev != null) castController.stopCasting(dev, StopReason.STOP_PRIVACY_CHIP)
            }
            MagicBarActionKind.OpenVpnSettings -> startSettings(Settings.ACTION_VPN_SETTINGS)
            MagicBarActionKind.OpenAlarmApp -> startSettings(AlarmClock.ACTION_SHOW_ALARMS)
            MagicBarActionKind.OpenBluetoothSettings -> startSettings(Settings.ACTION_BLUETOOTH_SETTINGS)
            MagicBarActionKind.MediaPrev ->
                item.mediaKey?.let { mediaControllers[it]?.transportControls?.skipToPrevious() }
            MagicBarActionKind.MediaNext ->
                item.mediaKey?.let { mediaControllers[it]?.transportControls?.skipToNext() }
            MagicBarActionKind.MediaPlayPause ->
                item.mediaKey?.let { key ->
                    val tc = mediaControllers[key]?.transportControls ?: return
                    if (item.isPlaying) tc.pause() else tc.play()
                }
            MagicBarActionKind.OpenApp,
            MagicBarActionKind.EndCall -> openItem(item)
        }
    }

    override fun openItem(item: MagicBarItem) {
        val pi = pendingIntents[item.id]
        if (pi != null) {
            try {
                activityStarter.postStartActivityDismissingKeyguard(pi)
                return
            } catch (_: Throwable) {}
        }
        val pkg = item.packageName ?: packageMap[item.id]
        if (pkg != null) {
            val launch = context.packageManager.getLaunchIntentForPackage(pkg)
            if (launch != null) {
                activityStarter.postStartActivityDismissingKeyguard(launch, 0)
                return
            }
        }
        when (item.category) {
            MagicBarCategory.Hotspot -> startSettings("android.settings.TETHER_SETTINGS")
            MagicBarCategory.Dnd -> startSettings(Settings.ACTION_ZEN_MODE_SETTINGS)
            MagicBarCategory.BatterySaver,
            MagicBarCategory.Charging -> startSettings(Intent.ACTION_POWER_USAGE_SUMMARY)
            MagicBarCategory.DataSaver -> startSettings(Settings.ACTION_IGNORE_BACKGROUND_DATA_RESTRICTIONS_SETTINGS)
            MagicBarCategory.Vpn -> startSettings(Settings.ACTION_VPN_SETTINGS)
            MagicBarCategory.Bluetooth -> startSettings(Settings.ACTION_BLUETOOTH_SETTINGS)
            MagicBarCategory.Alarm -> startSettings(AlarmClock.ACTION_SHOW_ALARMS)
            else -> Unit
        }
    }

    private fun startSettings(action: String) {
        val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        activityStarter.postStartActivityDismissingKeyguard(intent, 0)
        MagicBarHub.setExpanded(false)
    }
}

private val CLOCK_PACKAGES =
    setOf(
        // Clock from GApps.
        "com.google.android.deskclock",
        // Clock bundled with LineageOS / AOSP.
        "com.android.deskclock",
    )
