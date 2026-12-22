/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.magicbar

import android.os.SystemClock
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.android.systemui.res.R
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlinx.coroutines.delay

/** Restrained flagship palette aligned with HenshinOS and iOS/One UI system colors. */
internal object MagicPalette {
    val Emerald = Color(0xFF30D158)
    val EmeraldBright = Color(0xFF30D158)
    val Cyan = Color(0xFF32ADE6)
    val CyanBright = Color(0xFF32ADE6)
    val Amber = Color(0xFFFF9F0A)
    val AmberBright = Color(0xFFFF9F0A)
    val Red = Color(0xFFFF453A)
    val Purple = Color(0xFFBF5AF2)
    val Blue = Color(0xFF0A84FF)

    val IslandBlack = Color(0xFF000000)
    val DarkGlass = Color(0xEB1C1C1E)
    val LightGlass = Color(0xF2F5F5F7)
    val HairlineDark = Color.White.copy(alpha = 0.09f)
    val HairlineLight = Color.Black.copy(alpha = 0.07f)

    val DarkInk = Color(0xFF1C1C1E)
    val LightInk = Color(0xFFFFFFFF)
    val DarkMuted = Color(0xFF6E6E73)
    val LightMuted = Color(0xFFAEAEB2)

    fun colorFor(accent: MagicBarAccent): Color =
        when (accent) {
            MagicBarAccent.Emerald -> Emerald
            MagicBarAccent.Cyan -> Cyan
            MagicBarAccent.Amber -> Amber
            MagicBarAccent.Red -> Red
            MagicBarAccent.Purple -> Purple
            MagicBarAccent.Blue -> Blue
        }
}

/** Ticks every 500ms while a chronometer item is visible. */
@Composable
internal fun rememberChronometerText(item: MagicBarItem): String {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(item.isChronometer, item.chronometerBaseMs, item.isCountDown) {
        if (!item.isChronometer) return@LaunchedEffect
        while (true) {
            now = SystemClock.elapsedRealtime()
            delay(500L)
        }
    }
    if (!item.isChronometer || item.chronometerBaseMs <= 0L) return item.compactText
    val diffMs = if (item.isCountDown) item.chronometerBaseMs - now else now - item.chronometerBaseMs
    val totalSec = (diffMs.coerceAtLeast(0L) / 1000L)
    val hrs = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return if (hrs > 0) "%d:%02d:%02d".format(hrs, mins, secs) else "%02d:%02d".format(mins, secs)
}

/** Clean 4-bar rounded equalizer waveform with calm single-tone tint. */
@Composable
internal fun MagicWaveform(
    active: Boolean,
    accent: MagicBarAccent,
    modifier: Modifier = Modifier,
    barCount: Int = 4,
    barWidth: Dp = 2.dp,
    maxHeight: Dp = 13.dp,
) {
    val transition = rememberInfiniteTransition(label = "magicWave")
    val phase by
        transition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec =
                infiniteRepeatable(
                    animation = tween(durationMillis = 1150, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart,
                ),
            label = "wavePhase",
        )
    val color = MagicPalette.colorFor(accent)
    val gapDp = 2.dp
    Canvas(modifier = modifier.height(maxHeight).width(barWidth * barCount + gapDp * (barCount - 1))) {
        val bw = barWidth.toPx()
        val gap = if (barCount > 1) (size.width - bw * barCount) / (barCount - 1) else 0f
        for (i in 0 until barCount) {
            val frac =
                if (active) {
                    val s = abs(sin(phase + i * 1.1f))
                    (0.26f + 0.74f * s).coerceIn(0.24f, 1f)
                } else {
                    0.26f + 0.12f * (i % 2)
                }
            val bh = size.height * frac
            val x = i * (bw + gap)
            val y = (size.height - bh) / 2f
            drawRoundRect(
                color = color,
                topLeft = Offset(x, y),
                size = Size(bw, bh),
                cornerRadius = CornerRadius(bw / 2f),
            )
        }
    }
}

/** Clean restrained pulsing indicator dot for Screen Recording or Privacy. */
@Composable
internal fun PulsingDot(color: Color, size: Dp = 7.dp) {
    val transition = rememberInfiniteTransition(label = "magicPulse")
    val alpha by
        transition.animateFloat(
            initialValue = 1f,
            targetValue = 0.42f,
            animationSpec =
                infiniteRepeatable(
                    animation = tween(900, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse,
                ),
            label = "dotAlpha",
        )
    Canvas(modifier = Modifier.size(size)) {
        drawCircle(color = color.copy(alpha = alpha), radius = this.size.minDimension / 2f)
    }
}

/** Crisp circular mini ring for Charging or Timer progress. */
@Composable
internal fun MiniProgressRing(
    progress: Float,
    color: Color,
    trackColor: Color = color.copy(alpha = 0.22f),
    strokeWidth: Dp = 2.dp,
    size: Dp = 18.dp,
    content: @Composable (() -> Unit)? = null,
) {
    Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val sw = strokeWidth.toPx()
            val inset = sw / 2f
            val arcSize = Size(this.size.width - sw, this.size.height - sw)
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = sw, cap = StrokeCap.Round),
            )
            drawArc(
                color = color,
                startAngle = -90f,
                sweepAngle = 360f * progress.coerceIn(0f, 1f),
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = sw, cap = StrokeCap.Round),
            )
        }
        content?.invoke()
    }
}

/** Maps every Magic Bar category to a crisp native static SystemUI/Material vector drawable. */
internal fun categoryIconRes(category: MagicBarCategory, privacyFlags: Int = 0): Int =
    when (category) {
        MagicBarCategory.Call -> R.drawable.ic_call
        MagicBarCategory.Charging -> R.drawable.ic_accessory_popup_bolt
        MagicBarCategory.ScreenRecord -> R.drawable.vd_screenrecord
        MagicBarCategory.Cast -> R.drawable.ic_cast_connected
        MagicBarCategory.LiveUpdate -> R.drawable.ic_notifications_active
        MagicBarCategory.Timer -> R.drawable.ic_sr_clock
        MagicBarCategory.Alarm -> R.drawable.ic_alarm
        MagicBarCategory.Media -> R.drawable.ic_music_note
        MagicBarCategory.Bluetooth -> R.drawable.vd_bluetooth
        MagicBarCategory.Ringer -> R.drawable.ic_volume_ringer
        MagicBarCategory.Hotspot -> R.drawable.vd_hotspot
        MagicBarCategory.Flashlight -> R.drawable.vd_flashlight_on
        MagicBarCategory.Dnd -> R.drawable.vd_dnd
        MagicBarCategory.BatterySaver -> R.drawable.vd_battery_saver
        MagicBarCategory.Vpn -> R.drawable.ic_qs_vpn
        MagicBarCategory.DataSaver -> R.drawable.vd_data_saver
        MagicBarCategory.Rotation -> R.drawable.vd_autorotate
        MagicBarCategory.BatteryTemp -> R.drawable.ic_device_thermostat_24
        MagicBarCategory.Privacy ->
            when {
                (privacyFlags and MagicBarQueue.PRIVACY_CAMERA) != 0 -> R.drawable.ic_privacy_camera
                (privacyFlags and MagicBarQueue.PRIVACY_MIC) != 0 -> R.drawable.ic_privacy_mic
                else -> R.drawable.ic_privacy_location
            }
    }

/** Native SystemUI/Material vector glyph tinted consistently at any size. */
@Composable
internal fun MagicCategoryIcon(
    category: MagicBarCategory,
    color: Color,
    size: Dp = 16.dp,
    privacyFlags: Int = 0,
) {
    val effectiveColor =
        if (category == MagicBarCategory.Privacy) {
            when {
                (privacyFlags and MagicBarQueue.PRIVACY_CAMERA) != 0 -> MagicPalette.Emerald
                (privacyFlags and MagicBarQueue.PRIVACY_MIC) != 0 -> MagicPalette.Amber
                else -> MagicPalette.Blue
            }
        } else {
            color
        }
    Image(
        painter = painterResource(categoryIconRes(category, privacyFlags)),
        contentDescription = null,
        colorFilter = ColorFilter.tint(effectiveColor),
        contentScale = ContentScale.Fit,
        modifier = Modifier.size(size),
    )
}

internal fun MagicBarItem.categoryLabel(): String {
    val indo = Locale.getDefault().language == "in"
    return when (category) {
        MagicBarCategory.Call -> if (indo) "Panggilan" else "Call"
        MagicBarCategory.Charging -> if (indo) "Pengisian Daya" else "Charging"
        MagicBarCategory.ScreenRecord -> if (indo) "Rekam Layar" else "Recording"
        MagicBarCategory.Cast -> if (indo) "Casting" else "Casting"
        MagicBarCategory.LiveUpdate -> if (indo) "Pembaruan" else "Live Update"
        MagicBarCategory.Timer -> "Timer"
        MagicBarCategory.Media -> if (indo) "Sedang Diputar" else "Now Playing"
        MagicBarCategory.Bluetooth -> "Bluetooth"
        MagicBarCategory.Ringer -> if (indo) "Mode Suara" else "Sound Mode"
        MagicBarCategory.Hotspot -> "Hotspot"
        MagicBarCategory.Flashlight -> if (indo) "Senter" else "Flashlight"
        MagicBarCategory.Dnd -> if (indo) "Jangan Ganggu" else "Do Not Disturb"
        MagicBarCategory.BatterySaver -> if (indo) "Hemat Baterai" else "Battery Saver"
        MagicBarCategory.Vpn -> "VPN"
        MagicBarCategory.DataSaver -> if (indo) "Hemat Data" else "Data Saver"
        MagicBarCategory.Alarm -> "Alarm"
        MagicBarCategory.Privacy -> if (indo) "Privasi" else "Privacy"
        MagicBarCategory.Rotation -> if (indo) "Rotasi" else "Rotation"
        MagicBarCategory.BatteryTemp -> if (indo) "Suhu Baterai" else "Battery Temp"
    }
}
