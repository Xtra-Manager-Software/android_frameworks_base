/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.notifications

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.compose.animation.Expandable
import com.android.compose.animation.rememberExpandableController
import com.android.systemui.animation.Expandable
import com.android.systemui.henshin.controls.Line
import com.android.systemui.henshin.controls.block
import com.android.systemui.henshin.volume.HenshinGlass
import com.android.systemui.res.R

private val BUTTON = 52.dp

/** The room, which the notifications leave for the buttons above the navigation bar. */
val HENSHIN_DOCK = BUTTON + 24.dp

/**
 * The buttons of the panel, which stay below the notifications while these are scrolled, or beside
 * them as [isStacked].
 */
@Composable
fun HenshinDock(
    viewModel: HenshinNotificationsViewModel,
    glass: HenshinGlass,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    isStacked: Boolean = false,
    pull: () -> Float = { 1f },
) {
    val modifier =
        modifier.graphicsLayer {
            val part = pull()
            alpha = ((part - .3f) / .7f).coerceIn(0f, 1f)
            // They come from where they stay.
            val way = (1f - part) * 72.dp.toPx()
            if (isStacked) translationX = way else translationY = way
        }
    if (isStacked) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = modifier,
        ) {
            AnimatedVisibility(viewModel.canClear, enter = fadeIn(), exit = fadeOut()) {
                ClearButton(glass, onClear)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                HistoryButton(viewModel, glass)
                SettingsButton(viewModel, glass)
            }
        }
        return
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.padding(vertical = 12.dp),
    ) {
        HistoryButton(viewModel, glass)
        AnimatedVisibility(
            viewModel.canClear,
            enter =
                fadeIn() +
                    expandHorizontally(expandFrom = Alignment.CenterHorizontally, clip = false),
            exit =
                fadeOut() +
                    shrinkHorizontally(shrinkTowards = Alignment.CenterHorizontally, clip = false),
        ) {
            ClearButton(glass, onClear)
        }
        SettingsButton(viewModel, glass)
    }
}

@Composable
private fun ClearButton(glass: HenshinGlass, onClick: () -> Unit) {
    val about = stringResource(R.string.accessibility_clear_all)
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier.height(BUTTON)
                .widthIn(min = 148.dp, max = 220.dp)
                .block(glass)
                .clickable(role = Role.Button, onClick = onClick)
                .semantics { contentDescription = about }
                .padding(horizontal = 20.dp),
    ) {
        Icon(painterResource(R.drawable.ic_close), null, Modifier.size(20.dp), glass.ink)
        Line(
            stringResource(R.string.clear_all_notifications_text),
            glass.ink,
            15.sp,
            FontWeight.SemiBold,
        )
    }
}

@Composable
private fun HistoryButton(viewModel: HenshinNotificationsViewModel, glass: HenshinGlass) =
    RoundButton(
        R.drawable.notif_footer_btn_history,
        R.string.notification_history_button_description,
        glass,
        viewModel::openHistory,
    )

@Composable
private fun SettingsButton(viewModel: HenshinNotificationsViewModel, glass: HenshinGlass) =
    RoundButton(
        R.drawable.notif_footer_btn_settings,
        R.string.notification_settings_button_description,
        glass,
        viewModel::openSettings,
    )

@Composable
private fun RoundButton(
    @DrawableRes icon: Int,
    @StringRes label: Int,
    glass: HenshinGlass,
    onClick: (Expandable) -> Unit,
) {
    val name = stringResource(label)
    Expandable(
        controller = rememberExpandableController(color = { glass.block }, shape = glass.shape),
        modifier = Modifier.size(BUTTON).block(glass),
        useModifierBasedImplementation = true,
        defaultMinSize = false,
    ) { source ->
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier.fillMaxSize()
                    .clickable(role = Role.Button) { onClick(source) }
                    .semantics { contentDescription = name },
        ) {
            Icon(painterResource(icon), null, Modifier.size(22.dp), glass.ink)
        }
    }
}

/** A quiet horizon, as in the setup, and why there is nothing to see. */
@Composable
fun HenshinEmpty(text: String, glass: HenshinGlass, modifier: Modifier = Modifier) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier.padding(horizontal = 40.dp),
    ) {
        Canvas(Modifier.size(132.dp, 44.dp).clipToBounds()) {
            val radius = size.width * .95f
            val middle = Offset(size.width / 2, radius + 6.dp.toPx())
            val sides = listOf(Color.Transparent, glass.bright, Color.Transparent)
            drawCircle(
                // It ends before the sides, where the arc is cut.
                Brush.radialGradient(
                    listOf(glass.bright.copy(alpha = .30f), Color.Transparent),
                    Offset(size.width / 2, 6.dp.toPx()),
                    size.height - 6.dp.toPx(),
                ),
                radius,
                middle,
            )
            drawCircle(Brush.horizontalGradient(sides), radius, middle, style = Stroke(2.dp.toPx()))
        }
        Line(text, glass.soft, 15.sp, FontWeight.Medium, lines = 3, align = TextAlign.Center)
    }
}
