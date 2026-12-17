/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.controls

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.systemui.common.shared.model.Text.Companion.loadText
import com.android.systemui.henshin.volume.HenshinGlass
import com.android.systemui.qs.panels.ui.compose.TileListener
import com.android.systemui.qs.panels.ui.compose.infinitegrid.SmallTileContent
import com.android.systemui.res.R
import kotlin.math.abs

/** Moves, resizes, adds and removes the blocks of the control center. */
@Composable
fun HenshinControlsEditor(
    viewModel: HenshinControlsViewModel,
    glass: HenshinGlass,
    modifier: Modifier = Modifier,
) {
    val editMode = viewModel.editMode
    var isAdding by remember { mutableStateOf(false) }
    BackHandler { if (isAdding) isAdding = false else editMode.stopEditing() }
    DisposableEffect(Unit) {
        onDispose {
            viewModel.setTyping(false)
            editMode.stopEditing()
        }
    }
    val known by editMode.tiles.collectAsStateWithLifecycle(emptyList())
    val removable =
        known.filter { it.isRemovable }.map { it.tileSpec.spec } + ControlsLayout.SPECIAL

    Column(modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 10.dp),
        ) {
            TextButton(R.string.henshin_edit_reset, glass, onClick = viewModel::reset)
            Spacer(Modifier.width(8.dp))
            TextButton(
                R.string.henshin_edit_undo,
                glass,
                isEnabled = viewModel.canUndo,
                onClick = viewModel::undo,
            )
            Spacer(Modifier.weight(1f))
            TextButton(R.string.henshin_edit_done, glass, isFilled = true) {
                editMode.stopEditing()
            }
        }
        // A phone on its side needs the room for the blocks.
        if (LocalConfiguration.current.screenHeightDp >= 480) {
            Line(stringResource(R.string.henshin_edit_hint), glass.soft, 12.sp, lines = 2)
            Spacer(Modifier.height(12.dp))
        }
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            if (isAdding) {
                Choices(viewModel, glass)
            } else {
                Spacer(Modifier.height(8.dp))
                EditGrid(viewModel, glass, removable.toSet())
            }
            Spacer(Modifier.height(12.dp))
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
        ) {
            if (isAdding) {
                TextButton(
                    R.string.henshin_edit_done,
                    glass,
                    icon = R.drawable.ic_check,
                    modifier = Modifier.weight(1f),
                ) {
                    isAdding = false
                }
            } else {
                TextButton(
                    R.string.henshin_edit_add,
                    glass,
                    icon = R.drawable.ic_add,
                    modifier = Modifier.weight(1f),
                ) {
                    isAdding = true
                }
                TextButton(
                    R.string.henshin_edit_tidy,
                    glass,
                    icon = R.drawable.ic_expand_more_rounded,
                    modifier = Modifier.weight(1f),
                ) {
                    viewModel.change(viewModel.layout.tidy())
                }
            }
        }
    }
}

@Composable
private fun EditGrid(
    viewModel: HenshinControlsViewModel,
    glass: HenshinGlass,
    removable: Set<String>,
) {
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val layout = viewModel.layout
    val now by rememberUpdatedState(layout)
    // While a finger moves something, the grid already shows how it would be.
    var preview by remember { mutableStateOf<ControlsLayout?>(null) }
    var held by remember { mutableStateOf<HeldBlock?>(null) }
    var column by remember { mutableStateOf(1f) }
    val row = with(density) { UNIT.toPx() }
    val shown = preview ?: layout

    TileListener(shown.blocks.mapNotNull { viewModel.tile(it.id) } + viewModel.links) { true }

    fun show(next: ControlsLayout) {
        if (next == (preview ?: now)) return
        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        preview = next
    }

    fun drop() {
        preview?.let(viewModel::change)
        held = null
        preview = null
    }

    val empty = glass.soft.copy(alpha = .22f)
    ControlGrid(
        shown,
        // The corners of the blocks at the edge are where the back gesture starts.
        Modifier.systemGestureExclusion()
            .onSizeChanged {
                column = (it.width + with(density) { GAP.toPx() }) / ControlsLayout.COLUMNS
            }
            .drawBehind {
                // A dot in every empty cell.
                val cell = ControlsLayout.CELL
                for (y in 0 until shown.rows step cell) for (x in
                    0 until ControlsLayout.COLUMNS step cell) {
                    val empties = ControlBlock("", x, y, ControlSize(cell, cell))
                    if (shown.blocks.any { it.overlaps(empties) }) continue
                    val middle =
                        Offset(
                            x * column + (cell * column - GAP.toPx()) / 2,
                            y * row + (cell * row - GAP.toPx()) / 2,
                        )
                    drawCircle(empty, 3.dp.toPx(), middle)
                }
            },
        held,
    ) { block ->
        val isHeld = held?.id == block.id
        val lift by animateFloatAsState(if (isHeld) 1.05f else 1f, label = "lift")
        val name = nameOf(viewModel, block.id)
        val sizes = ControlsLayout.sizesOf(block.id)
        val resize = stringResource(R.string.henshin_edit_resize)
        val up = stringResource(R.string.henshin_edit_up)
        val down = stringResource(R.string.henshin_edit_down)
        val remove = stringResource(R.string.qs_customize_remove)
        val isRemovable = block.id in removable

        fun nextSize() {
            val next = sizes[(sizes.indexOf(block.size) + 1) % sizes.size]
            viewModel.change(now.resized(block.id, next))
        }

        Box(
            Modifier.graphicsLayer {
                scaleX = lift
                scaleY = lift
            }
        ) {
            Box(Modifier.fillMaxSize().clearAndSetSemantics {}, propagateMinConstraints = true) {
                ControlContent(viewModel, block, glass)
            }
            // It lies above the content, so that nothing switches on by accident.
            Box(
                Modifier.fillMaxSize()
                    .semantics {
                        contentDescription = name
                        customActions = buildList {
                            add(
                                CustomAccessibilityAction(resize) {
                                    nextSize()
                                    true
                                }
                            )
                            add(
                                CustomAccessibilityAction(up) {
                                    viewModel.change(now.moved(block.id, block.x, now.above(block)))
                                    true
                                }
                            )
                            add(
                                CustomAccessibilityAction(down) {
                                    viewModel.change(now.moved(block.id, block.x, now.below(block)))
                                    true
                                }
                            )
                            if (isRemovable)
                                add(
                                    CustomAccessibilityAction(remove) {
                                        viewModel.remove(block.id)
                                        true
                                    }
                                )
                        }
                    }
                    .pointerInput(block.id) {
                        var start = block
                        var way = Offset.Zero
                        detectDragGesturesAfterLongPress(
                            onDragStart = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                start = now[block.id] ?: block
                                way = Offset.Zero
                                held = HeldBlock(start.id, start.x.toFloat(), start.y.toFloat())
                            },
                            onDragEnd = ::drop,
                            onDragCancel = ::drop,
                        ) { change, by ->
                            change.consume()
                            way += by
                            val x = start.x + way.x / column
                            val y = start.y + way.y / row
                            held = HeldBlock(start.id, x, y)
                            val (left, top) = now.snapped(start.id, x, y)
                            show(now.moved(start.id, left, top))
                        }
                    }
            )
            if (isRemovable)
                Badge(glass, remove, Modifier.align(Alignment.TopStart)) {
                    viewModel.remove(block.id)
                }
            Handle(
                glass,
                Modifier.align(Alignment.BottomEnd).pointerInput(block.id) {
                    var start = block
                    var way = Offset.Zero
                    detectDragGestures(
                        onDragStart = {
                            start = now[block.id] ?: block
                            way = Offset.Zero
                        },
                        onDragEnd = ::drop,
                        onDragCancel = ::drop,
                    ) { change, by ->
                        change.consume()
                        way += by
                        val width = start.size.width + way.x / column
                        val height = start.size.height + way.y / row
                        val size = sizes.minBy { abs(it.width - width) + abs(it.height - height) }
                        show(now.resized(start.id, size))
                    }
                },
                ::nextSize,
            )
        }
    }
}

@Composable
private fun nameOf(viewModel: HenshinControlsViewModel, id: String): String =
    when (id) {
        ControlsLayout.BRIGHTNESS -> stringResource(R.string.henshin_block_brightness)
        ControlsLayout.VOLUME -> stringResource(R.string.henshin_block_volume)
        ControlsLayout.LINKS -> stringResource(R.string.henshin_block_links)
        ControlsLayout.MEDIA -> stringResource(R.string.henshin_block_media)
        else -> viewModel.tile(id)?.currentState?.label?.toString().orEmpty()
    }

@Composable
private fun Badge(glass: HenshinGlass, label: String, modifier: Modifier, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .offset((-8).dp, (-8).dp)
                .size(32.dp)
                .clickable(onClickLabel = label, role = Role.Button, onClick = onClick)
                .clearAndSetSemantics {},
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(22.dp).clip(CircleShape).background(glass.ink),
        ) {
            Icon(
                painterResource(R.drawable.ic_remove),
                null,
                Modifier.size(16.dp),
                if (glass.isNight) Color.Black else Color.White,
            )
        }
    }
}

/** The corner, at which a block is pulled. A tap takes the next size. */
@Composable
private fun Handle(glass: HenshinGlass, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .offset(6.dp, 6.dp)
            .size(40.dp)
            .clickable(interactionSource = null, indication = null, onClick = onClick)
            .clearAndSetSemantics {}
            .drawBehind {
                val line = 4.dp.toPx()
                val side = 22.dp.toPx()
                val corner =
                    Offset(size.width - 10.dp.toPx() - side, size.height - 10.dp.toPx() - side)
                for ((color, width) in
                    listOf(Color.White to line + 2.dp.toPx(), glass.accent to line)) drawArc(
                    color,
                    8f,
                    74f,
                    false,
                    corner,
                    Size(side, side),
                    style = Stroke(width, cap = StrokeCap.Round),
                )
            }
    )
}

/** Everything, which is not in the grid yet, with a field to find it. */
@Composable
private fun Choices(viewModel: HenshinControlsViewModel, glass: HenshinGlass) {
    val tiles by viewModel.editMode.tiles.collectAsStateWithLifecycle(emptyList())
    val context = LocalContext.current
    var search by remember { mutableStateOf("") }
    val layout = viewModel.layout

    class Choice(
        val id: String,
        val name: String,
        val about: String,
        val icon: @Composable () -> Unit,
    )

    val blocks =
        ControlsLayout.SPECIAL.filter { layout[it] == null }
            .map { id ->
                Choice(id, nameOf(viewModel, id), "") {
                    Icon(painterResource(iconOf(id)), null, Modifier.size(24.dp), glass.ink)
                }
            }
    val others =
        tiles
            .filter { !it.isCurrent && !viewModel.isInLinks(it.tileSpec.spec) }
            .map {
                val about =
                    "${it.appName?.text.orEmpty()} ${it.category.label.loadText(context).orEmpty()}"
                Choice(it.tileSpec.spec, it.name, about) {
                    // Some tiles have an animation as their icon.
                    SmallTileContent({ it.icon }, glass.ink, size = { 24.dp })
                }
            }
    val words = search.trim().split(' ').filter { it.isNotEmpty() }
    val found =
        (blocks + others).filter { choice ->
            words.all {
                choice.name.contains(it, true) ||
                    choice.about.contains(it, true) ||
                    choice.id.contains(it, true)
            }
        }

    SearchField(search, glass, viewModel::setTyping) { search = it }
    Spacer(Modifier.height(14.dp))
    if (found.isEmpty()) Line(stringResource(R.string.henshin_edit_none), glass.soft, 14.sp)
    val perLine = ControlsLayout.COLUMNS / ControlsLayout.CELL
    for (line in found.chunked(perLine)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(GAP),
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
        ) {
            for (choice in line) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier =
                        Modifier.weight(1f).clickable(
                            interactionSource = null,
                            indication = null,
                            onClickLabel = stringResource(R.string.henshin_edit_add),
                            role = Role.Button,
                        ) {
                            viewModel.add(choice.id)
                        },
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxWidth().height(60.dp).block(glass),
                    ) {
                        choice.icon()
                    }
                    Spacer(Modifier.height(5.dp))
                    Line(choice.name, glass.ink, 11.sp)
                }
            }
            repeat(perLine - line.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@DrawableRes
private fun iconOf(id: String) =
    when (id) {
        ControlsLayout.BRIGHTNESS -> R.drawable.ic_brightness_full
        ControlsLayout.VOLUME -> R.drawable.ic_volume_media
        ControlsLayout.MEDIA -> R.drawable.ic_music_note
        else -> R.drawable.ic_qs_category_connectivty
    }

@Composable
private fun SearchField(
    text: String,
    glass: HenshinGlass,
    onTyping: (Boolean) -> Unit,
    onChange: (String) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier.fillMaxWidth()
                .height(46.dp)
                .clip(glass.shape)
                .background(glass.block)
                .padding(horizontal = 14.dp),
    ) {
        Icon(
            painterResource(R.drawable.ic_shortcutlist_search),
            null,
            Modifier.size(20.dp),
            glass.soft,
        )
        Spacer(Modifier.width(10.dp))
        Box(contentAlignment = Alignment.CenterStart, modifier = Modifier.weight(1f)) {
            val hint = stringResource(R.string.henshin_edit_search)
            if (text.isEmpty()) Line(hint, glass.soft, 15.sp)
            BasicTextField(
                text,
                onChange,
                Modifier.fillMaxWidth()
                    .onFocusChanged { onTyping(it.isFocused) }
                    .semantics { contentDescription = hint },
                singleLine = true,
                textStyle = TextStyle(color = glass.ink, fontSize = 15.sp),
                cursorBrush = SolidColor(glass.accent),
            )
        }
    }
}

@Composable
private fun TextButton(
    @StringRes label: Int,
    glass: HenshinGlass,
    modifier: Modifier = Modifier,
    isFilled: Boolean = false,
    isEnabled: Boolean = true,
    @DrawableRes icon: Int? = null,
    onClick: () -> Unit,
) {
    val color = if (isFilled) Color.White else glass.ink
    val shown = if (isEnabled) color else color.copy(alpha = .38f)
    Row(
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .height(if (icon == null) 38.dp else BUTTON)
                .clip(glass.shape)
                .background(if (isFilled) glass.accent else glass.block)
                .clickable(enabled = isEnabled, role = Role.Button, onClick = onClick)
                .padding(horizontal = 16.dp),
    ) {
        if (icon != null) {
            Icon(painterResource(icon), null, Modifier.size(20.dp), shown)
            Spacer(Modifier.width(8.dp))
        }
        Line(stringResource(label), shown, 14.sp, FontWeight.Medium)
    }
}

private val BUTTON: Dp = 46.dp
