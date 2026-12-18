/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.controls

import android.media.AudioManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.systemui.henshin.volume.HenshinGlass
import com.android.systemui.res.R
import com.android.systemui.volume.panel.component.volume.slider.ui.viewmodel.AudioStreamSliderViewModel
import com.android.systemui.volume.panel.component.volume.slider.ui.viewmodel.SliderState

/** The volume controls shown inside the shared expanded card. */
@Composable
internal fun ExpandedVolumeContent(
    media: AudioStreamSliderViewModel,
    viewModel: ExpandedVolumeViewModel,
    glass: HenshinGlass,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier) {
        val availableWidth = maxWidth
        val availableHeight = maxHeight
        val cardWidth = availableWidth.coerceAtMost(420.dp)
        val cardHeight = availableHeight.coerceAtMost(520.dp)
        val landscape = cardWidth > cardHeight
        Column(
            modifier = Modifier.size(cardWidth, cardHeight).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Line(
                stringResource(R.string.accessibility_volume_settings),
                glass.ink,
                18.sp,
                FontWeight.SemiBold,
                Modifier.semantics { heading() },
            )
            if (landscape) {
                Row(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.width(80.dp).fillMaxHeight(),
                    ) {
                        VolumeBlock(media, ControlSize(2, 6), glass)
                    }
                    Column(
                        modifier =
                            Modifier.weight(1f)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (!viewModel.isSingleVolume) {
                            RingerModes(viewModel, glass)
                            CompactSlider(viewModel.ring, glass)
                            CompactSlider(viewModel.notification, glass)
                            CompactSlider(viewModel.alarm, glass)
                            CompactSlider(viewModel.call, glass)
                        }
                        OutputButton(viewModel, glass)
                    }
                }
            } else {
                Column(
                    modifier =
                        Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column {
                        SliderLabel(media, glass)
                        Box(Modifier.fillMaxWidth().height(112.dp)) {
                            VolumeBlock(media, ControlSize(6, 2), glass)
                        }
                    }
                    if (!viewModel.isSingleVolume) {
                        RingerModes(viewModel, glass)
                        CompactSlider(viewModel.ring, glass)
                        CompactSlider(viewModel.notification, glass)
                        CompactSlider(viewModel.alarm, glass)
                        CompactSlider(viewModel.call, glass)
                    }
                    OutputButton(viewModel, glass)
                }
            }
        }
    }
}

@Composable
private fun CompactSlider(viewModel: AudioStreamSliderViewModel, glass: HenshinGlass) {
    val state by viewModel.slider.collectAsStateWithLifecycle()
    if (state is SliderState.Empty) return
    Column(modifier = Modifier.fillMaxWidth()) {
        SliderLabel(viewModel, glass)
        Box(Modifier.fillMaxWidth().height(64.dp)) {
            VolumeBlock(viewModel, ControlSize(6, 1), glass)
        }
    }
}

/** The name of a stream, right above its slider so that it is not read as the one above it. */
@Composable
private fun SliderLabel(viewModel: AudioStreamSliderViewModel, glass: HenshinGlass) {
    val state by viewModel.slider.collectAsStateWithLifecycle()
    if (state is SliderState.Empty) return
    Line(
        state.label,
        glass.soft,
        13.sp,
        FontWeight.Medium,
        Modifier.fillMaxWidth().padding(start = 12.dp, top = 4.dp, bottom = 6.dp),
        lines = 2,
    )
}

@Composable
private fun OutputButton(viewModel: ExpandedVolumeViewModel, glass: HenshinGlass) {
    Row(
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier.fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(glass.shapeOf(52.dp))
                .background(glass.well)
                .clickable(role = Role.Button) { viewModel.openAudioOutput() }
                .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Icon(
            painterResource(R.drawable.ic_volume_media),
            contentDescription = null,
            tint = glass.ink,
            modifier = Modifier.size(20.dp),
        )
        Line(
            stringResource(R.string.henshin_audio_output),
            glass.ink,
            14.sp,
            FontWeight.Medium,
            Modifier.weight(1f),
            lines = 2,
            align = TextAlign.Center,
        )
    }
}

@Composable
private fun RingerModes(viewModel: ExpandedVolumeViewModel, glass: HenshinGlass) {
    val current by viewModel.ringerMode.collectAsStateWithLifecycle()
    val modes = viewModel.availableRingerModes(current)
    val groupLabel = stringResource(R.string.volume_ringer_mode)
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .heightIn(min = 56.dp)
                .semantics { contentDescription = groupLabel }
                .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        modes.forEach { mode ->
            val (label, icon) =
                when (mode.value) {
                    AudioManager.RINGER_MODE_NORMAL ->
                        stringResource(R.string.volume_ringer_status_normal) to
                            R.drawable.ic_notifications_active
                    AudioManager.RINGER_MODE_VIBRATE ->
                        stringResource(R.string.volume_ringer_status_vibrate) to
                            R.drawable.ic_mobile_vibrate
                    else ->
                        stringResource(R.string.volume_ringer_status_silent) to
                            R.drawable.ic_notifications_off
                }
            val selected = mode == current
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier =
                    Modifier.weight(1f).heightIn(min = 56.dp)
                        .clip(glass.shapeOf(56.dp))
                        .background(if (selected) glass.accent else glass.well)
                        .selectable(
                            selected = selected,
                            role = Role.RadioButton,
                            onClick = { viewModel.setRingerMode(mode) },
                        )
                        .padding(horizontal = 4.dp, vertical = 4.dp),
            ) {
                Icon(
                    painterResource(icon),
                    contentDescription = null,
                    tint = if (selected) Color.White else glass.ink,
                    modifier = Modifier.size(18.dp),
                )
                Line(
                    label,
                    if (selected) Color.White else glass.ink,
                    12.sp,
                    FontWeight.Medium,
                    Modifier.fillMaxWidth(),
                    lines = 2,
                    align = TextAlign.Center,
                )
            }
        }
    }
}
