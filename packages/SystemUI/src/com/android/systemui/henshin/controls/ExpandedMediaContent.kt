/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.controls

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.compose.animation.Expandable
import com.android.compose.animation.rememberExpandableController
import com.android.systemui.animation.Expandable
import com.android.systemui.henshin.notifications.SeekBar
import com.android.systemui.henshin.volume.HenshinGlass
import com.android.systemui.lifecycle.rememberViewModel
import com.android.systemui.media.remedia.ui.viewmodel.MediaCardViewModel
import com.android.systemui.media.remedia.ui.viewmodel.MediaCarouselVisibility
import com.android.systemui.media.remedia.ui.viewmodel.MediaNavigationViewModel
import com.android.systemui.media.remedia.ui.viewmodel.MediaSecondaryActionViewModel
import com.android.systemui.media.remedia.ui.viewmodel.MediaViewModel
import com.android.systemui.res.R

/** The media controls shown inside the shared expanded card. */
@Composable
internal fun ExpandedMediaContent(
    factory: MediaViewModel.Factory,
    glass: HenshinGlass,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val viewModel =
        rememberViewModel("HenshinExpandedMedia", key = context) {
            factory.create(context, MediaCarouselVisibility.WhenNotEmpty)
        }
    val cards = viewModel.cards
    if (!viewModel.isCarouselVisible || cards.isEmpty()) {
        val idle = stringResource(R.string.henshin_media_idle)
        BoxWithConstraints(modifier) {
            val cardWidth = maxWidth.coerceAtMost(420.dp)
            val cardHeight = maxHeight.coerceAtMost(520.dp)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(cardWidth, cardHeight),
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Cover(
                        null,
                        glass,
                        minOf(cardWidth - 48.dp, cardHeight * .35f).coerceIn(96.dp, 240.dp),
                    )
                    Line(
                        idle,
                        glass.soft,
                        18.sp,
                        FontWeight.Medium,
                        Modifier.semantics { heading() },
                    )
                }
            }
        }
        return
    }

    val pager = rememberPagerState(viewModel.currentIndex.coerceIn(cards.indices)) { cards.size }
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.collect { viewModel.onCardSelected(it) }
    }
    BoxWithConstraints(modifier) {
        val cardWidth = maxWidth.coerceAtMost(420.dp)
        val cardHeight = maxHeight.coerceAtMost(520.dp)
        HorizontalPager(
            pager,
            modifier = Modifier.size(cardWidth, cardHeight),
            userScrollEnabled = cards.size > 1,
            key = { cards.getOrNull(it)?.key ?: it },
        ) { page ->
            cards.getOrNull(page)?.let { card ->
                ExpandedMediaCard(card, glass, cardWidth, cardHeight)
            }
        }
    }
}

@Composable
private fun ExpandedMediaCard(
    card: MediaCardViewModel,
    glass: HenshinGlass,
    width: Dp,
    height: Dp,
) {
    val landscape = height < 380.dp && width > height
    if (landscape) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                AppCover(card, glass, minOf(width * .3f, height * .42f).coerceIn(72.dp, 160.dp))
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    MediaDetails(card, glass, subtitleLines = 1)
                    MediaButtons(
                        card,
                        glass,
                        44.dp,
                        Arrangement.SpaceEvenly,
                        Modifier.fillMaxWidth(),
                    )
                }
            }
            (card.navigation as? MediaNavigationViewModel.Showing)?.let { navigation ->
                SeekBar(navigation, glass, targetHeight = 48.dp)
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier =
                    Modifier.weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
            ) {
                val extra =
                    card.additionalActions.filterIsInstance<MediaSecondaryActionViewModel.Action>()
                if (extra.isNotEmpty()) ExpandedAdditionalActions(extra, glass)
                MediaOutputChip(card, glass)
            }
        }
    } else {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier =
                Modifier.fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxWidth(),
            ) {
                AppCover(card, glass, minOf(width - 48.dp, height * .38f).coerceIn(96.dp, 240.dp))
            }
            MediaDetails(card, glass)
            ExpandedControls(card, glass)
        }
    }
}

/** The cover, which opens the app of the player, as a tap on the player does without a card. */
@Composable
private fun AppCover(card: MediaCardViewModel, glass: HenshinGlass, size: Dp) {
    val open = remember { Expandable(mutableSetOf()) }
    val label = stringResource(R.string.accessibility_open_application)
    val shape = RoundedCornerShape(minOf(size * .28f, glass.corner * .5f))
    Expandable(
        expandable = open,
        controller = rememberExpandableController(color = { glass.well }, shape = shape),
        modifier = Modifier.size(size),
        useModifierBasedImplementation = true,
        defaultMinSize = false,
    ) { source ->
        Box(
            Modifier.clickable(onClickLabel = label, role = Role.Button) { card.onClick(source) }
                .semantics { contentDescription = card.contentDescription }
        ) {
            Cover(card.background, glass, size)
        }
    }
}

@Composable
private fun MediaDetails(
    card: MediaCardViewModel,
    glass: HenshinGlass,
    subtitleLines: Int = 2,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Line(
            card.title,
            glass.ink,
            20.sp,
            FontWeight.SemiBold,
            Modifier.semantics { heading() },
            lines = 2,
        )
        Line(card.subtitle, glass.soft, 16.sp, lines = subtitleLines)
    }
}

@Composable
private fun ExpandedControls(card: MediaCardViewModel, glass: HenshinGlass) {
    val navigation = card.navigation
    if (navigation is MediaNavigationViewModel.Showing) {
        SeekBar(navigation, glass, targetHeight = 48.dp)
    }
    MediaButtons(
        card,
        glass,
        48.dp,
        Arrangement.SpaceEvenly,
        Modifier.fillMaxWidth(),
    )
    val extra = card.additionalActions.filterIsInstance<MediaSecondaryActionViewModel.Action>()
    if (extra.isNotEmpty()) {
        ExpandedAdditionalActions(extra, glass)
    }
    Spacer(Modifier.height(4.dp))
    MediaOutputChip(card, glass)
}

@Composable
private fun MediaOutputChip(card: MediaCardViewModel, glass: HenshinGlass) {
    val chip = card.outputSwitcherChip
    val deviceDescription =
        chip.text?.toString()?.takeIf { it.isNotBlank() } ?: chip.defaultDescription
    val outputClick = card.outputSwitcherChipButton.onClick
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier =
            Modifier.fillMaxWidth()
                .height(48.dp)
                .clip(CircleShape)
                .clickable(enabled = outputClick != null, role = Role.Button) {
                    outputClick?.invoke()
                }
                .clearAndSetSemantics {
                    contentDescription = deviceDescription
                    role = Role.Button
                    if (outputClick != null) {
                        onClick {
                            outputClick()
                            true
                        }
                    } else {
                        disabled()
                    }
                },
    ) {
        MediaButton(card.outputSwitcherChipButton, glass, 48.dp)
        if (!chip.text.isNullOrBlank()) {
            Spacer(Modifier.width(8.dp))
            Line(chip.text.toString(), glass.ink, 14.sp, lines = 1)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExpandedAdditionalActions(
    actions: List<MediaSecondaryActionViewModel.Action>,
    glass: HenshinGlass,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        actions.forEach { action -> MediaButton(action, glass, 48.dp) }
    }
}
