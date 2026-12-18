/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.notifications

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.compose.animation.Expandable
import com.android.compose.animation.rememberExpandableController
import com.android.systemui.animation.Expandable
import com.android.systemui.henshin.controls.Cover
import com.android.systemui.henshin.controls.ExpandedBlockController
import com.android.systemui.henshin.controls.Line
import com.android.systemui.henshin.controls.MediaButton
import com.android.systemui.henshin.controls.MediaButtons
import com.android.systemui.henshin.controls.MediaText
import com.android.systemui.henshin.controls.QUICK_MEDIA
import com.android.systemui.henshin.controls.block
import com.android.systemui.henshin.controls.expandedSource
import com.android.systemui.henshin.volume.HenshinGlass
import com.android.systemui.lifecycle.rememberViewModel
import com.android.systemui.media.remedia.shared.model.MediaSessionState
import com.android.systemui.media.remedia.ui.viewmodel.MediaCardViewModel
import com.android.systemui.media.remedia.ui.viewmodel.MediaCarouselVisibility
import com.android.systemui.media.remedia.ui.viewmodel.MediaNavigationViewModel
import com.android.systemui.media.remedia.ui.viewmodel.MediaViewModel
import com.android.systemui.res.R

/**
 * The players above the notifications, side by side if there are several. With an [expansion] a
 * tap opens the card of the media, from which the app is opened; without one it opens the app.
 */
@Composable
fun HenshinPlayer(
    factory: MediaViewModel.Factory,
    glass: HenshinGlass,
    onDismissed: () -> Unit,
    modifier: Modifier = Modifier,
    expansion: ExpandedBlockController? = null,
) {
    val context = LocalContext.current
    val viewModel =
        rememberViewModel("HenshinPlayer", key = context) {
            factory.create(context, MediaCarouselVisibility.WhenAnyCardIsActive)
        }
    val cards = viewModel.cards
    if (!viewModel.isCarouselVisible || cards.isEmpty()) return
    val pager = rememberPagerState(viewModel.currentIndex.coerceIn(cards.indices)) { cards.size }
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.collect { viewModel.onCardSelected(it) }
    }
    // The card grows out of the whole player: a page that leaves must not take the card along.
    val onExpand = expansion?.let { { it.open(QUICK_MEDIA) } }
    HorizontalPager(
        pager,
        modifier.expandedSource(expansion, QUICK_MEDIA.takeIf { expansion != null }),
        pageSpacing = 12.dp,
        userScrollEnabled = cards.size > 1,
        key = { cards.getOrNull(it)?.key ?: it },
    ) { page ->
        cards.getOrNull(page)?.let { Player(it, glass, onDismissed, onExpand) }
    }
}

@Composable
private fun Player(
    card: MediaCardViewModel,
    glass: HenshinGlass,
    onDismissed: () -> Unit,
    onExpand: (() -> Unit)?,
) {
    val detailsLabel = onExpand?.let { stringResource(R.string.henshin_show_details) }
    val open = remember { Expandable(mutableSetOf()) }
    Expandable(
        expandable = open,
        controller = rememberExpandableController(color = { glass.block }, shape = glass.shape),
        modifier = Modifier.fillMaxWidth().block(glass),
        useModifierBasedImplementation = true,
        defaultMinSize = false,
    ) { source ->
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier =
                Modifier.fillMaxWidth()
                    .clickable(onClickLabel = detailsLabel) {
                        onExpand?.invoke() ?: card.onClick(source)
                    }
                    .semantics { contentDescription = card.contentDescription }
                    .padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Cover(card.background, glass, 56.dp)
                Spacer(Modifier.width(14.dp))
                MediaText(card, glass, Modifier.weight(1f))
                MediaButton(card.outputSwitcherChipButton, glass, 40.dp)
                if (card.playPauseAction?.state == MediaSessionState.Paused) {
                    val hide = stringResource(R.string.controls_media_dismiss_button)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier =
                            Modifier.size(40.dp)
                                .clip(CircleShape)
                                .clickable(role = Role.Button, onClick = onDismissed)
                                .semantics { contentDescription = hide },
                    ) {
                        Icon(
                            painterResource(R.drawable.ic_close),
                            null,
                            Modifier.size(18.dp),
                            glass.soft,
                        )
                    }
                }
            }
            (card.navigation as? MediaNavigationViewModel.Showing)?.let { SeekBar(it, glass) }
            Row(
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                val more = card.additionalActions
                more.firstOrNull()?.let { MediaButton(it, glass, 42.dp) }
                MediaButtons(card, glass, 46.dp, Arrangement.spacedBy(18.dp))
                more.getOrNull(1)?.let { MediaButton(it, glass, 42.dp) }
            }
        }
    }
}

@Composable
internal fun SeekBar(
    position: MediaNavigationViewModel.Showing,
    glass: HenshinGlass,
    targetHeight: Dp = 28.dp,
) {
    val now by rememberUpdatedState(position)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Line(position.progressText, glass.soft, 12.sp)
        Box(
            Modifier.weight(1f)
                .padding(horizontal = 10.dp)
                .height(targetHeight)
                .semantics {
                    contentDescription = position.contentDescription
                    progressBarRangeInfo = ProgressBarRangeInfo(position.progress, 0f..1f)
                    position.onScrubChange?.let { change ->
                        setProgress {
                            change(it.coerceIn(0f, 1f))
                            position.onScrubFinished?.invoke(Offset(1f, 0f), true)
                            true
                        }
                    }
                }
                .pointerInput(Unit) {
                    var start = 0f
                    var way = 0f
                    detectHorizontalDragGestures(
                        onDragStart = {
                            start = now.progress
                            way = 0f
                        },
                        onDragEnd = { now.onScrubFinished?.invoke(Offset(way, 0f), true) },
                        onDragCancel = { now.onScrubFinished?.invoke(Offset(way, 0f), false) },
                    ) { change, by ->
                        val scrub = now.onScrubChange ?: return@detectHorizontalDragGestures
                        change.consume()
                        way += by
                        scrub((start + way / size.width).coerceIn(0f, 1f))
                    }
                }
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val line = (if (position.isScrubbing) 8.dp else 5.dp).toPx()
                val top = (size.height - line) / 2
                val done = size.width * position.progress.coerceIn(0f, 1f)
                val corner = CornerRadius(line / 2)
                drawRoundRect(glass.well, Offset(0f, top), Size(size.width, line), corner)
                if (done > 0f)
                    drawRoundRect(
                        glass.bright,
                        Offset(0f, top),
                        Size(done.coerceAtLeast(line), line),
                        corner,
                    )
            }
        }
        Line(position.durationText, glass.soft, 12.sp)
    }
}
