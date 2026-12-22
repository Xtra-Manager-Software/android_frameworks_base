/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.magicbar

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.systemui.res.R
import java.util.Locale
import kotlinx.coroutines.delay

/** Clean ring that sweeps from 0 to [progress] when it first appears. */
@Composable
internal fun AnimatedRing(
    progress: Float,
    color: Color,
    size: Dp,
    strokeWidth: Dp,
    pulse: Boolean = false,
    content: @Composable () -> Unit = {},
) {
    var go by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { go = true }
    val p by
        animateFloatAsState(
            targetValue = if (go) progress.coerceIn(0f, 1f) else 0f,
            animationSpec = tween(750, easing = FastOutSlowInEasing),
            label = "ringSweep",
        )
    Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val sw = strokeWidth.toPx()
            val inset = sw / 2f
            val arcSize = Size(this.size.width - sw, this.size.height - sw)
            drawArc(
                color = color.copy(alpha = 0.20f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = sw),
            )
            drawArc(
                color = color,
                startAngle = -90f,
                sweepAngle = 360f * p,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = sw, cap = StrokeCap.Round),
            )
        }
        content()
    }
}

/** Native bolt icon with a subtle breath animation for charging states. */
@Composable
internal fun PulsingBolt(color: Color, size: Dp) {
    val transition = rememberInfiniteTransition(label = "bolt")
    val alpha by
        transition.animateFloat(
            initialValue = 0.72f,
            targetValue = 1.0f,
            animationSpec =
                infiniteRepeatable(
                    animation = tween(950, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse,
                ),
            label = "boltAlpha",
        )
    MagicCategoryIcon(MagicBarCategory.Charging, color.copy(alpha = alpha), size)
}

/** Counts from 0 up to [target] once, used for percentages. */
@Composable
internal fun rememberCountUp(target: Int, durationMs: Int = 750): Int {
    var go by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { go = true }
    val v by
        animateIntAsState(
            targetValue = if (go) target else 0,
            animationSpec = tween(durationMs, easing = FastOutSlowInEasing),
            label = "countUp",
        )
    return v
}

/** Minimalist 4dp rounded progress bar without decorative shimmer streaks. */
@Composable
private fun CleanProgressBar(progress: Float, fill: Color, track: Color) {
    val p by
        animateFloatAsState(
            targetValue = progress.coerceIn(0f, 1f),
            animationSpec = tween(450, easing = FastOutSlowInEasing),
            label = "barProgress",
        )
    Box(modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(track)) {
        Box(
            modifier =
                Modifier.fillMaxWidth(p.coerceAtLeast(0.02f))
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(fill)
        )
    }
}

@Composable
private fun PlayPauseGlyph(playing: Boolean, color: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        if (playing) {
            val barW = w * 0.22f
            val barH = h * 0.68f
            val top = h * 0.16f
            val r = CornerRadius(w * 0.06f)
            drawRoundRect(color, Offset(w * 0.21f, top), Size(barW, barH), r)
            drawRoundRect(color, Offset(w * 0.57f, top), Size(barW, barH), r)
        } else {
            drawPath(
                Path().apply {
                    moveTo(w * 0.30f, h * 0.16f)
                    lineTo(w * 0.84f, h * 0.50f)
                    lineTo(w * 0.30f, h * 0.84f)
                    close()
                },
                color = color,
            )
        }
    }
}

/** "Elapsed 4m 58s" / "Berlalu 4 mnt 58 dtk" for stopwatch, timer, call and recording items. */
@Composable
internal fun rememberElapsedSpoken(item: MagicBarItem): String {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(item.isChronometer, item.chronometerBaseMs) {
        if (!item.isChronometer) return@LaunchedEffect
        while (true) {
            now = SystemClock.elapsedRealtime()
            delay(500L)
        }
    }
    if (!item.isChronometer || item.chronometerBaseMs <= 0L) return ""
    val diff =
        (if (item.isCountDown) item.chronometerBaseMs - now else now - item.chronometerBaseMs)
            .coerceAtLeast(0L)
    val totalSec = diff / 1000L
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    val indo = Locale.getDefault().language == "in"
    val prefix =
        if (item.isCountDown) (if (indo) "Sisa" else "Remaining")
        else (if (indo) "Berlalu" else "Elapsed")
    val body =
        if (indo) {
            buildString {
                if (h > 0) append("$h jam ")
                if (h > 0 || m > 0) append("$m mnt ")
                append("$s dtk")
            }
        } else {
            buildString {
                if (h > 0) append("${h}h ")
                if (h > 0 || m > 0) append("${m}m ")
                append("${s}s")
            }
        }
    return "$prefix $body"
}

private fun formatMs(ms: Long): String {
    val total = (ms / 1000L).coerceAtLeast(0L)
    val m = total / 60L
    val s = total % 60L
    return "%d:%02d".format(m, s)
}

/**
 * Restrained flagship expanded card shared by Dynamic Island (pure OLED black) and
 * Now Bar (neutral charcoal / alabaster glass). Zero radial glows, zero rainbow rims.
 */
@Composable
fun MagicBarRichCard(
    item: MagicBarItem,
    artwork: Bitmap?,
    isIsland: Boolean,
    isDark: Boolean,
    onAction: (MagicBarAction) -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    onCollapse: (() -> Unit)? = null,
) {
    val dark = isIsland || isDark
    val bg =
        when {
            isIsland -> MagicPalette.IslandBlack
            isDark -> MagicPalette.DarkGlass
            else -> MagicPalette.LightGlass
        }
    val hairline = if (dark) MagicPalette.HairlineDark else MagicPalette.HairlineLight
    val ink = if (dark) MagicPalette.LightInk else MagicPalette.DarkInk
    val muted = if (dark) MagicPalette.LightMuted else MagicPalette.DarkMuted
    val accent = MagicPalette.colorFor(item.accent)
    val shape = RoundedCornerShape(if (isIsland) 30.dp else 26.dp)

    var entered by remember(item.id) { mutableStateOf(false) }
    LaunchedEffect(item.id) { entered = true }
    val enter by
        animateFloatAsState(
            targetValue = if (entered) 1f else 0f,
            animationSpec = spring(dampingRatio = 0.88f, stiffness = Spring.StiffnessMediumLow),
            label = "cardEnter",
        )

    val timerText = rememberChronometerText(item)
    val spoken = rememberElapsedSpoken(item)
    val isMedia = item.category == MagicBarCategory.Media
    val isCharging = item.category == MagicBarCategory.Charging
    val isBatteryTemp = item.category == MagicBarCategory.BatteryTemp
    val isTimerHero = item.category == MagicBarCategory.Timer && item.isChronometer
    val count = rememberCountUp(item.level ?: 0)

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(shape)
                .background(bg)
                .border(0.5.dp, hairline, shape)
                .clickable { onOpen() }
                .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Header row: crisp native icon / artwork / ring + title & calm subtitle + single right metric.
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            when {
                artwork != null && isMedia -> {
                    val imageBitmap = remember(artwork) { artwork.asImageBitmap() }
                    Image(
                        bitmap = imageBitmap,
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(52.dp).clip(RoundedCornerShape(14.dp)),
                    )
                }
                isCharging && item.level != null ->
                    AnimatedRing(
                        progress = item.level / 100f,
                        color = MagicPalette.Emerald,
                        size = 58.dp,
                        strokeWidth = 3.5.dp,
                    ) {
                        BasicText(
                            text = item.decimalPercentText.ifEmpty { "$count%" },
                            style =
                                TextStyle(
                                    color = ink,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum",
                                ),
                            maxLines = 1,
                        )
                    }
                item.category == MagicBarCategory.Timer && item.progress != null ->
                    AnimatedRing(item.progress, accent, 46.dp, 3.dp) {
                        MagicCategoryIcon(MagicBarCategory.Timer, accent, size = 20.dp)
                    }
                else ->
                    Box(
                        modifier =
                            Modifier.size(44.dp)
                                .clip(
                                    if (item.category == MagicBarCategory.Call) CircleShape
                                    else RoundedCornerShape(14.dp)
                                )
                                .background(accent.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (item.category == MagicBarCategory.Call && item.title.isNotBlank()) {
                            val initials =
                                item.title.split(" ").filter { it.isNotBlank() }.take(2)
                                    .joinToString("") { it.first().uppercase() }
                            BasicText(
                                text = initials,
                                style = TextStyle(color = accent, fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
                            )
                        } else if (item.category == MagicBarCategory.ScreenRecord) {
                            PulsingDot(MagicPalette.Red, size = 14.dp)
                        } else {
                            MagicCategoryIcon(item.category, accent, size = 22.dp, privacyFlags = item.privacyFlags)
                        }
                    }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                BasicText(
                    text = item.title,
                    style = TextStyle(color = ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val secondary =
                    when {
                        spoken.isNotEmpty() && !isTimerHero -> spoken
                        item.subtitle.isNotEmpty() -> item.subtitle.replace(" • ", " · ")
                        else -> ""
                    }
                if (secondary.isNotEmpty()) {
                    BasicText(
                        text = secondary,
                        style = TextStyle(color = muted, fontSize = 12.5.sp, fontWeight = FontWeight.Normal),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            when {
                isMedia ->
                    MagicWaveform(
                        active = item.isPlaying,
                        accent = item.accent,
                        barCount = 4,
                        maxHeight = 18.dp,
                        barWidth = 2.dp,
                    )
                isCharging -> PulsingBolt(MagicPalette.Emerald, 20.dp)
                isBatteryTemp && item.tempText.isNotEmpty() ->
                    BasicText(
                        text = item.tempText,
                        style =
                            TextStyle(
                                color = ink,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum",
                            ),
                        maxLines = 1,
                    )
                item.isChronometer && !isTimerHero ->
                    BasicText(
                        text = timerText,
                        style =
                            TextStyle(
                                color = ink,
                                fontSize = 19.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum",
                            ),
                    )
                item.badgeText.isNotEmpty() &&
                    item.category != MagicBarCategory.Dnd &&
                    item.category != MagicBarCategory.Hotspot ->
                    BasicText(
                        text = item.badgeText,
                        style =
                            TextStyle(
                                color = muted,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                fontFeatureSettings = "tnum",
                            ),
                        maxLines = 1,
                    )
            }
        }

        // Timer / stopwatch hero readout.
        if (isTimerHero) {
            Column(
                modifier = Modifier.fillMaxWidth().graphicsLayer { alpha = enter },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                BasicText(
                    text = timerText,
                    style =
                        TextStyle(
                            color = accent,
                            fontSize = 42.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum",
                            textAlign = TextAlign.Center,
                        ),
                )
                if (spoken.isNotEmpty()) {
                    BasicText(
                        text = spoken,
                        style = TextStyle(color = muted, fontSize = 12.5.sp, fontWeight = FontWeight.Normal),
                    )
                }
            }
        }

        // Slim 4dp progress track (media scrubber, charging level, torch strength, live update).
        item.progress?.let { frac ->
            Column(
                modifier = Modifier.graphicsLayer { alpha = enter },
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                CleanProgressBar(
                    progress = frac,
                    fill = if (isMedia) ink.copy(alpha = 0.88f) else accent,
                    track = ink.copy(alpha = 0.14f),
                )
                if (isMedia && item.durationMs > 0L) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        BasicText(
                            text = formatMs(item.positionMs),
                            style = TextStyle(color = muted, fontSize = 11.sp, fontFeatureSettings = "tnum"),
                        )
                        BasicText(
                            text = "-" + formatMs(item.durationMs - item.positionMs),
                            style = TextStyle(color = muted, fontSize = 11.sp, fontFeatureSettings = "tnum"),
                        )
                    }
                }
            }
        }

        // Actions: native vector transport for media, clean tonal capsules for everything else.
        val prev = item.primaryAction
        val toggle = item.secondaryAction
        val next = item.tertiaryAction
        if (isMedia && prev != null && toggle != null && next != null) {
            Row(
                modifier = Modifier.fillMaxWidth().graphicsLayer { alpha = enter },
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier =
                        Modifier.size(44.dp)
                            .clip(CircleShape)
                            .clickable { onAction(prev) },
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_media_prev),
                        contentDescription = prev.label,
                        colorFilter = ColorFilter.tint(ink),
                        modifier = Modifier.size(20.dp),
                    )
                }
                Box(
                    modifier =
                        Modifier.size(50.dp)
                            .clip(CircleShape)
                            .background(ink)
                            .clickable { onAction(toggle) },
                    contentAlignment = Alignment.Center,
                ) {
                    PlayPauseGlyph(
                        playing = item.isPlaying,
                        color = if (dark) Color(0xFF000000) else Color(0xFFFFFFFF),
                        size = 20.dp,
                    )
                }
                Box(
                    modifier =
                        Modifier.size(44.dp)
                            .clip(CircleShape)
                            .clickable { onAction(next) },
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_media_next),
                        contentDescription = next.label,
                        colorFilter = ColorFilter.tint(ink),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        } else {
            val actions = listOfNotNull(item.primaryAction, item.secondaryAction, item.tertiaryAction)
            if (actions.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth().graphicsLayer { alpha = enter },
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    actions.forEach { action ->
                        val pillBg =
                            when {
                                action.isDestructive -> MagicPalette.Red
                                action.isPrimary -> accent
                                else -> ink.copy(alpha = if (dark) 0.12f else 0.07f)
                            }
                        val pillText =
                            when {
                                action.isDestructive -> Color.White
                                action.isPrimary -> Color(0xFF000000)
                                else -> ink
                            }
                        Box(
                            modifier =
                                Modifier.weight(1f)
                                    .height(38.dp)
                                    .clip(RoundedCornerShape(19.dp))
                                    .background(pillBg)
                                    .clickable { onAction(action) }
                                    .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            BasicText(
                                text = action.label,
                                style = TextStyle(color = pillText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        if (onCollapse != null) {
            Box(
                modifier =
                    Modifier.align(Alignment.CenterHorizontally)
                        .width(36.dp)
                        .height(3.5.dp)
                        .clip(CircleShape)
                        .background(ink.copy(alpha = 0.18f))
                        .clickable { onCollapse() }
            )
        }
    }
}
