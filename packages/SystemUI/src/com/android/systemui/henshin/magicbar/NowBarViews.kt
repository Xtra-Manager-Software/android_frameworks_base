/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.magicbar

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs

/**
 * Surface 1 of One UI 7-style Live Notifications / Now Bar:
 * calm tonal pill right next to the clock with native vector icon & crisp tabular text.
 */
@Composable
fun NowBarStatusBarChip(
    isDark: Boolean,
    modifier: Modifier = Modifier,
) {
    val state by MagicBarHub.uiState.collectAsState()
    val assets by MagicBarHub.assets.collectAsState()
    if (!state.showNowBarStatusChip) return
    val item = state.primaryItem ?: return
    val accent = MagicPalette.colorFor(item.accent)
    val timer = rememberChronometerText(item)
    val pillBg = if (isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.06f)
    val hairline = if (isDark) MagicPalette.HairlineDark else MagicPalette.HairlineLight
    val textColor = if (isDark) Color.White else MagicPalette.DarkInk
    val maxChipText =
        when (item.category) {
            MagicBarCategory.Charging -> 124.dp
            MagicBarCategory.Hotspot -> 104.dp
            else -> 76.dp
        }

    val absorbProgress = remember { Animatable(1f) }
    LaunchedEffect(state.absorbPulseToken, item.id) {
        absorbProgress.snapTo(0f)
        absorbProgress.animateTo(
            1f,
            spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMediumLow),
        )
    }

    Row(
        modifier =
            modifier
                .wrapContentHeight(Alignment.CenterVertically)
                .height(22.dp)
                .graphicsLayer {
                    val p = absorbProgress.value
                    translationY = (1f - p) * 16.dp.toPx()
                    scaleX = 0.76f + 0.24f * p
                    scaleY = 0.76f + 0.24f * p
                    alpha = p.coerceIn(0f, 1f)
                }
                .animateContentSize(
                    animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)
                )
                .clip(CircleShape)
                .background(pillBg)
                .border(0.5.dp, hairline, CircleShape)
                .clickable { MagicBarHub.toggleExpanded() }
                .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        val art = assets[item.id]?.artwork
        if (art != null && item.category == MagicBarCategory.Media) {
            val imageBitmap = remember(art) { art.asImageBitmap() }
            Image(
                bitmap = imageBitmap,
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(14.dp).clip(CircleShape),
            )
        } else if (item.category == MagicBarCategory.Charging && item.level != null) {
            AnimatedRing(
                progress = item.level / 100f,
                color = MagicPalette.Emerald,
                size = 14.dp,
                strokeWidth = 1.8.dp,
            ) {
                MagicCategoryIcon(MagicBarCategory.Charging, MagicPalette.Emerald, size = 7.5.dp)
            }
        } else if (item.category == MagicBarCategory.ScreenRecord) {
            PulsingDot(MagicPalette.Red, size = 7.dp)
        } else {
            MagicCategoryIcon(item.category, accent, size = 13.dp, privacyFlags = item.privacyFlags)
        }

        val label =
            when {
                item.category == MagicBarCategory.Charging && item.decimalPercentText.isNotEmpty() ->
                    if (item.wattageText.isNotEmpty()) "${item.decimalPercentText} · ${item.wattageText}"
                    else item.decimalPercentText
                item.category == MagicBarCategory.Charging && item.level != null ->
                    "${rememberCountUp(item.level, durationMs = 750)}%"
                item.category == MagicBarCategory.BatteryTemp && item.tempText.isNotEmpty() ->
                    item.tempText
                item.isChronometer -> timer
                item.badgeText.isNotEmpty() -> item.badgeText
                item.compactText.isNotEmpty() -> item.compactText
                else -> item.title
            }
        BasicText(
            text = label,
            style =
                TextStyle(
                    color = textColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = maxChipText),
        )
        if (item.category == MagicBarCategory.Media && item.isPlaying) {
            MagicWaveform(
                active = true,
                accent = item.accent,
                barCount = 3,
                barWidth = 1.8.dp,
                maxHeight = 10.dp,
            )
        }
    }
}

/**
 * Surface 2 of One UI 7-style Live Notifications / Now Bar:
 * neutral stacked glass card deck perched above notifications with smooth bidirectional morph.
 */
@Composable
fun NowBarShadeDeck(
    isDark: Boolean,
    modifier: Modifier = Modifier,
) {
    val state by MagicBarHub.uiState.collectAsState()
    val assets by MagicBarHub.assets.collectAsState()
    var expandedInPlace by remember { mutableStateOf(false) }
    val items = state.items
    LaunchedEffect(items.isEmpty()) {
        if (items.isEmpty()) expandedInPlace = false
    }
    if (!state.showNowBarShade) return
    val current = items.getOrNull(state.activeIndex.coerceIn(0, items.lastIndex)) ?: return

    val bounceScale = remember { Animatable(1f) }
    LaunchedEffect(state.absorbPulseToken) {
        if (state.absorbPulseToken > 0L) {
            bounceScale.snapTo(0.94f)
            bounceScale.animateTo(
                1f,
                spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
            )
        }
    }

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = bounceScale.value
                    scaleY = bounceScale.value
                }
                .animateContentSize(
                    animationSpec =
                        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
                )
                .padding(bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier =
                Modifier.fillMaxWidth()
                    .animateContentSize(
                        animationSpec =
                            spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMediumLow,
                            )
                    )
        ) {
            AnimatedContent(
                targetState = expandedInPlace,
                transitionSpec = {
                    (fadeIn(tween(200, delayMillis = 35)) +
                            scaleIn(
                                initialScale = 0.96f,
                                animationSpec =
                                    spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessMediumLow,
                                    ),
                            ))
                        .togetherWith(
                            fadeOut(tween(150)) +
                                scaleOut(targetScale = 0.96f, animationSpec = tween(150))
                        )
                        .using(
                            SizeTransform(clip = false) { _, _ ->
                                spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMediumLow,
                                )
                            }
                        )
                },
                label = "nowBarShadeExpand",
            ) { expanded ->
                if (expanded) {
                    MagicBarRichCard(
                        item = current,
                        artwork = assets[current.id]?.artwork,
                        isIsland = false,
                        isDark = isDark,
                        onAction = { MagicBarHub.performAction(current, it) },
                        onOpen = { MagicBarHub.openItem(current) },
                        onCollapse = { expandedInPlace = false },
                    )
                } else {
                    StackedGlassPill(
                        item = current,
                        artwork = assets[current.id]?.artwork,
                        stackCount = items.size,
                        isDark = isDark,
                        onClick = { expandedInPlace = true },
                        onSwipe = { delta -> MagicBarHub.cycleNext(delta) },
                    )
                }
            }
        }

        if (items.size > 1) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                items.indices.forEach { i ->
                    val selected = i == state.activeIndex.coerceIn(0, items.lastIndex)
                    val dotColor =
                        if (selected) {
                            if (isDark) Color.White.copy(alpha = 0.85f) else Color.Black.copy(alpha = 0.72f)
                        } else {
                            if (isDark) Color.White.copy(alpha = 0.25f) else Color.Black.copy(alpha = 0.18f)
                        }
                    Box(
                        modifier =
                            Modifier.height(4.dp)
                                .widthIn(min = if (selected) 14.dp else 4.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                                .clickable { MagicBarHub.selectIndex(i) }
                    )
                }
            }
        }
    }
}

/**
 * Surface 3 of One UI 7-style Live Notifications / Now Bar:
 * compact stacked capsule anchored at the bottom-center of the lockscreen.
 */
@Composable
fun NowBarLockscreenPill(
    isDark: Boolean,
    modifier: Modifier = Modifier,
) {
    val state by MagicBarHub.uiState.collectAsState()
    val assets by MagicBarHub.assets.collectAsState()
    if (!state.showNowBarLockscreen) return
    val items = state.items
    val current = items.getOrNull(state.activeIndex.coerceIn(0, items.lastIndex)) ?: return

    Box(
        modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        StackedGlassPill(
            item = current,
            artwork = assets[current.id]?.artwork,
            stackCount = items.size,
            isDark = isDark,
            onClick = { MagicBarHub.openItem(current) },
            onSwipe = { delta -> MagicBarHub.cycleNext(delta) },
        )
    }
}

@Composable
private fun StackedGlassPill(
    item: MagicBarItem,
    artwork: android.graphics.Bitmap?,
    stackCount: Int,
    isDark: Boolean,
    onClick: () -> Unit,
    onSwipe: (Int) -> Unit,
) {
    val bg = if (isDark) MagicPalette.DarkGlass else MagicPalette.LightGlass
    val hairline = if (isDark) MagicPalette.HairlineDark else MagicPalette.HairlineLight
    val ink = if (isDark) MagicPalette.LightInk else MagicPalette.DarkInk
    val muted = if (isDark) MagicPalette.LightMuted else MagicPalette.DarkMuted
    val accent = MagicPalette.colorFor(item.accent)
    val timer = rememberChronometerText(item)
    val spoken = rememberElapsedSpoken(item)

    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        if (stackCount >= 3) {
            Box(
                modifier =
                    Modifier.fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 8.dp)
                        .height(54.dp)
                        .clip(RoundedCornerShape(27.dp))
                        .background(bg.copy(alpha = 0.55f))
                        .border(0.5.dp, hairline, RoundedCornerShape(27.dp))
            )
        }
        if (stackCount >= 2) {
            Box(
                modifier =
                    Modifier.fillMaxWidth()
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                        .height(56.dp)
                        .clip(RoundedCornerShape(28.dp))
                        .background(bg.copy(alpha = 0.78f))
                        .border(0.5.dp, hairline, RoundedCornerShape(28.dp))
            )
        }
        Row(
            modifier =
                Modifier.fillMaxWidth()
                    .height(58.dp)
                    .clip(RoundedCornerShape(29.dp))
                    .background(bg)
                    .border(0.5.dp, hairline, RoundedCornerShape(29.dp))
                    .clickable { onClick() }
                    .pointerInput(item.id) {
                        var dragX = 0f
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                if (abs(dragX) > 48f) onSwipe(if (dragX < 0) 1 else -1)
                                dragX = 0f
                            },
                            onHorizontalDrag = { _, delta -> dragX += delta },
                        )
                    }
                    .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (artwork != null && item.category == MagicBarCategory.Media) {
                val imageBitmap = remember(artwork) { artwork.asImageBitmap() }
                Image(
                    bitmap = imageBitmap,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)),
                )
            } else if (item.category == MagicBarCategory.Charging && item.level != null) {
                AnimatedRing(
                    progress = item.level / 100f,
                    color = MagicPalette.Emerald,
                    size = 36.dp,
                    strokeWidth = 2.8.dp,
                ) {
                    MagicCategoryIcon(MagicBarCategory.Charging, MagicPalette.Emerald, size = 16.dp)
                }
            } else if (item.category == MagicBarCategory.ScreenRecord) {
                Box(
                    modifier =
                        Modifier.size(36.dp)
                            .clip(CircleShape)
                            .background(MagicPalette.Red.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    PulsingDot(MagicPalette.Red, size = 11.dp)
                }
            } else {
                Box(
                    modifier =
                        Modifier.size(36.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    MagicCategoryIcon(
                        item.category,
                        accent,
                        size = 18.dp,
                        privacyFlags = item.privacyFlags,
                    )
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                BasicText(
                    text = item.title,
                    style = TextStyle(color = ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val sub =
                    when {
                        item.isChronometer && spoken.isNotEmpty() -> spoken
                        item.isChronometer -> timer
                        item.subtitle.isNotEmpty() -> item.subtitle.replace(" • ", " · ")
                        else -> item.badgeText
                    }
                if (sub.isNotEmpty()) {
                    BasicText(
                        text = sub,
                        style =
                            TextStyle(
                                color = muted,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Normal,
                            ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (item.category == MagicBarCategory.Media) {
                MagicWaveform(
                    active = item.isPlaying,
                    accent = item.accent,
                    barCount = 4,
                    maxHeight = 14.dp,
                )
                val toggleAct =
                    listOfNotNull(item.primaryAction, item.secondaryAction, item.tertiaryAction)
                        .firstOrNull { it.kind == MagicBarActionKind.MediaPlayPause }
                toggleAct?.let { act ->
                    Box(
                        modifier =
                            Modifier.size(34.dp)
                                .clip(CircleShape)
                                .background(ink.copy(alpha = if (isDark) 0.12f else 0.07f))
                                .clickable { MagicBarHub.performAction(item, act) },
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            text = if (item.isPlaying) "II" else "▸",
                            style =
                                TextStyle(
                                    color = ink,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                        )
                    }
                }
            } else if (item.category == MagicBarCategory.Charging && item.level != null) {
                val pctText =
                    item.decimalPercentText.ifEmpty { "${rememberCountUp(item.level, durationMs = 750)}%" }
                BasicText(
                    text = pctText,
                    style =
                        TextStyle(
                            color = ink,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum",
                        ),
                    maxLines = 1,
                )
            } else if (item.category == MagicBarCategory.BatteryTemp && item.tempText.isNotEmpty()) {
                BasicText(
                    text = item.tempText,
                    style =
                        TextStyle(
                            color = ink,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum",
                        ),
                    maxLines = 1,
                )
            } else if (item.isChronometer) {
                BasicText(
                    text = timer,
                    style =
                        TextStyle(
                            color = accent,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum",
                        ),
                )
            } else if (item.primaryAction != null) {
                val act = item.primaryAction
                Box(
                    modifier =
                        Modifier.clip(RoundedCornerShape(16.dp))
                            .background(
                                if (act.isDestructive) MagicPalette.Red
                                else ink.copy(alpha = if (isDark) 0.12f else 0.07f)
                            )
                            .clickable { MagicBarHub.performAction(item, act) }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                ) {
                    BasicText(
                        text = act.label,
                        style =
                            TextStyle(
                                color = if (act.isDestructive) Color.White else ink,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
