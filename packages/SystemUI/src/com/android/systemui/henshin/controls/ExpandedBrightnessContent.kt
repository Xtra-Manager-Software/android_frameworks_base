/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.controls

import android.content.Context
import android.service.quicksettings.Tile
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.systemui.brightness.ui.viewmodel.BrightnessSliderViewModel
import com.android.systemui.common.shared.model.Icon as SystemUiIcon
import com.android.systemui.henshin.volume.HenshinGlass
import com.android.systemui.qs.panels.ui.compose.infinitegrid.SmallTileContent
import com.android.systemui.qs.panels.ui.viewmodel.IconProvider
import com.android.systemui.qs.panels.ui.viewmodel.TileViewModel
import com.android.systemui.qs.tileimpl.QSTileImpl
import com.android.systemui.res.R
import java.text.NumberFormat

/** Brightness controls displayed within the shared expanded card. */
@Composable
internal fun ExpandedBrightnessContent(
    viewModel: BrightnessSliderViewModel,
    darkTheme: TileViewModel?,
    nightLight: TileViewModel?,
    glass: HenshinGlass,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier) {
        val cardWidth = maxWidth.coerceAtMost(420.dp)
        val cardHeight = maxHeight.coerceAtMost(520.dp)
        val isHorizontal = cardWidth > cardHeight
        val percent =
            brightnessPercentage(
                viewModel.currentBrightness.value,
                viewModel.minBrightness.value,
                viewModel.maxBrightness.value,
            )
        val locale = LocalConfiguration.current.locales[0]
        val percentFormatter = remember(locale) { NumberFormat.getPercentInstance(locale) }
        val percentText = percent?.let { percentFormatter.format(it / 100.0) } ?: "—"
        val title = stringResource(R.string.henshin_block_brightness)

        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.size(cardWidth, cardHeight).padding(20.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Line(
                    title,
                    glass.ink,
                    20.sp,
                    FontWeight.SemiBold,
                    Modifier.semantics { heading() },
                )
                Line(percentText, glass.soft, 18.sp)
            }
            // The slider takes what the card has left, so that the card is filled by it.
            val sliderWidth = (cardWidth * .34f).coerceIn(96.dp, 144.dp)
            if (isHorizontal) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                ) {
                    Box(Modifier.width(sliderWidth).fillMaxHeight()) {
                        BrightnessBlock(viewModel, ControlSize(1, 2), glass)
                    }
                    BrightnessActions(
                        viewModel,
                        darkTheme,
                        nightLight,
                        glass,
                        Modifier.weight(1f),
                    )
                }
            } else {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                ) {
                    Box(Modifier.width(sliderWidth).fillMaxHeight()) {
                        BrightnessBlock(viewModel, ControlSize(1, 2), glass)
                    }
                }
                BrightnessActions(
                    viewModel,
                    darkTheme,
                    nightLight,
                    glass,
                    // A large font must leave the slider its room.
                    Modifier.fillMaxWidth().heightIn(max = cardHeight * .4f),
                )
            }
        }
    }
}

/** Maps gamma brightness to a percentage; negative values mean brightness is unavailable. */
internal fun brightnessPercentage(current: Int, minimum: Int, maximum: Int): Int? {
    if (current < 0 || minimum < 0 || maximum <= minimum) return null
    return (((current - minimum).toDouble() / (maximum - minimum)) * 100)
        .toInt()
        .coerceIn(0, 100)
}

@Composable
private fun BrightnessActions(
    viewModel: BrightnessSliderViewModel,
    darkTheme: TileViewModel?,
    nightLight: TileViewModel?,
    glass: HenshinGlass,
    modifier: Modifier,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.verticalScroll(rememberScrollState()),
    ) {
        AutomaticBrightnessButton(viewModel, glass)
        darkTheme?.let { TileToggle(it, glass) }
        nightLight?.let { TileToggle(it, glass) }
    }
}

@Composable
private fun AutomaticBrightnessButton(viewModel: BrightnessSliderViewModel, glass: HenshinGlass) {
    val isOn = viewModel.autoMode
    val label = stringResource(R.string.henshin_auto_brightness)
    val ground by
        animateColorAsState(if (isOn) glass.accent else glass.well, label = "autoBrightness")
    val ink = if (isOn) Color.White else glass.ink
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier =
            Modifier.fillMaxWidth()
                .heightIn(min = 48.dp)
                .block(glass) { ground }
                .clickable(role = Role.Switch, onClick = viewModel::onIconClick)
                .semantics {
                    contentDescription = label
                    toggleableState = ToggleableState(isOn)
                }
                .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Icon(
            painterResource(R.drawable.ic_qs_brightness_auto_on),
            null,
            Modifier.size(26.dp),
            ink,
        )
        Line(label, ink, 14.sp, modifier = Modifier.weight(1f), lines = 2)
    }
}

@Composable
private fun TileToggle(tile: TileViewModel, glass: HenshinGlass) {
    val (state, icon) = rememberTileState(tile)
    val context = LocalContext.current
    val tileIcon = remember(context, icon) { context.loadTileIcon(icon) }
    val accessibility = state.accessibilityUiState
    val isOn = state.visualState == Tile.STATE_ACTIVE
    val enabled = state.handlesMainClick && state.visualState != Tile.STATE_UNAVAILABLE
    val ground by
        animateColorAsState(if (isOn) glass.accent else glass.well, label = "tileToggle")
    val ink =
        when {
            isOn -> Color.White
            !enabled -> glass.ink.copy(alpha = .38f)
            else -> glass.ink
        }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier =
            Modifier.fillMaxWidth()
                .heightIn(min = 48.dp)
                .block(glass) { ground }
                .clickable(enabled = enabled, role = accessibility.accessibilityRole) {
                    if (state.handlesToggleClick) tile.toggleClick() else tile.mainClick(null)
                }
                .semantics {
                    contentDescription = accessibility.contentDescription
                    stateDescription = accessibility.stateDescription
                    role = accessibility.accessibilityRole
                    accessibility.toggleableState?.let { toggleableState = it }
                    if (!enabled) disabled()
                }
                .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        SmallTileContent(
            iconProvider = { tileIcon },
            color = ink,
            size = { 26.dp },
        )
        Line(
            state.label,
            ink,
            14.sp,
            modifier = Modifier.weight(1f),
            lines = 2,
        )
    }
}

private fun Context.loadTileIcon(iconProvider: IconProvider): SystemUiIcon =
    iconProvider.icon?.let { icon ->
        if (icon is QSTileImpl.ResourceIcon) SystemUiIcon.Resource(icon.resId, null)
        else SystemUiIcon.Loaded(icon.getDrawable(this), null)
    } ?: SystemUiIcon.Resource(R.drawable.ic_error_outline, null)
