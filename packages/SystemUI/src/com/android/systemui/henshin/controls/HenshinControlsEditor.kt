/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.controls

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.res.dimensionResource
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
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.systemui.common.shared.model.Text.Companion.loadText
import com.android.systemui.henshin.shade.fadeAtTop
import com.android.systemui.henshin.volume.HenshinGlass
import com.android.systemui.qs.panels.ui.compose.TileListener
import com.android.systemui.qs.panels.ui.compose.infinitegrid.SmallTileContent
import com.android.systemui.res.R
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Moves, resizes, adds and removes the blocks of the control center.
 *
 * @param top the space above the buttons. With it the blocks are where they are in the panel, and
 *   the pages are the same.
 */
@Composable
fun HenshinControlsEditor(
    viewModel: HenshinControlsViewModel,
    glass: HenshinGlass,
    side: Dp,
    top: Dp,
    modifier: Modifier = Modifier,
    isList: Boolean = false,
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
    val pages = remember { PagesState() }

    Column(modifier.padding(horizontal = side)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier.fillMaxWidth()
                    .padding(top = top)
                    .height(dimensionResource(R.dimen.overlay_qs_layout_toolbar_height)),
        ) {
            if (isAdding) {
                Line(stringResource(R.string.henshin_edit_add), glass.ink, 18.sp, FontWeight.Medium)
            } else {
                RoundButton(R.drawable.ic_add, R.string.henshin_edit_add, glass) { isAdding = true }
                RoundButton(R.drawable.ic_henshin_tidy, R.string.henshin_edit_tidy, glass) {
                    viewModel.change(viewModel.layout.tidy())
                }
                RoundButton(
                    R.drawable.ic_henshin_undo,
                    R.string.henshin_edit_undo,
                    glass,
                    isEnabled = viewModel.canUndo,
                    onClick = viewModel::undo,
                )
                RoundButton(
                    R.drawable.ic_henshin_reset,
                    R.string.henshin_edit_reset,
                    glass,
                    onClick = viewModel::reset,
                )
            }
            Spacer(Modifier.weight(1f))
            DoneButton(glass) { if (isAdding) isAdding = false else editMode.stopEditing() }
        }
        Spacer(Modifier.height(HENSHIN_TOOLBAR_GAP))
        if (isAdding)
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Choices(viewModel, glass)
                Spacer(Modifier.height(12.dp))
            }
        else if (isList) EditList(viewModel, glass, side, pages, removable.toSet())
        else EditGrid(viewModel, glass, side, pages, removable.toSet())
    }
}

/** All blocks below each other. At its ends the list moves on, as long as a block is held there. */
@Composable
private fun EditList(
    viewModel: HenshinControlsViewModel,
    glass: HenshinGlass,
    side: Dp,
    pages: PagesState,
    removable: Set<String>,
) {
    val list = rememberScrollState()
    Box(Modifier.fillMaxSize().fadeAtTop { list.value.toFloat() }.verticalScroll(list)) {
        EditGrid(viewModel, glass, side, pages, removable, list)
    }
}

@Composable
private fun EditGrid(
    viewModel: HenshinControlsViewModel,
    glass: HenshinGlass,
    side: Dp,
    pages: PagesState,
    removable: Set<String>,
    list: ScrollState? = null,
) {
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val layout = viewModel.layout
    val now by rememberUpdatedState(layout)
    // While a finger moves something, the grid already shows how it would be.
    var preview by remember { mutableStateOf<ControlsLayout?>(null) }
    var held by remember { mutableStateOf<HeldBlock?>(null) }
    var resized by remember { mutableStateOf<String?>(null) }
    // The places at the beginning of a move, so that it does not depend on what it changes.
    var start by remember { mutableStateOf<ControlPlaces?>(null) }
    /** At which edge the finger waits for the next page: -1 is left and 1 is right. */
    var edge by remember { mutableIntStateOf(0) }
    /** How fast the list moves, in pixels for each frame, and how far it went with the block. */
    var speed by remember { mutableFloatStateOf(0f) }
    var listed by remember { mutableFloatStateOf(0f) }

    TileListener(layout.blocks.mapNotNull { viewModel.tile(it.id) } + viewModel.links) { true }

    fun show(next: ControlsLayout) {
        if (next == (preview ?: now)) return
        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        preview = next
    }

    fun move() {
        val block = held ?: return
        val places = start ?: return
        val page = pages.page.coerceAtMost(places.pages.lastIndex)
        show(places.dropped(block.id, page, block.x - pages.inset, block.y))
    }

    fun change(next: ControlsLayout, id: String) {
        viewModel.change(next)
        // It can be on another page now.
        val page = pages.placesOf(next)?.get(id)?.page ?: return
        if (page != pages.page) scope.launch { pages.show(page) }
    }

    fun drop() {
        val id = held?.id ?: resized
        val next = preview
        edge = 0
        speed = 0f
        if (id != null && next != null) change(next, id)
        held = null
        resized = null
        preview = null
        start = null
    }

    /** The page, for which the finger waits. */
    fun nextPage(): Int? {
        if (edge == 0) return null
        val next = pages.page + if (pages.isRtl) -edge else edge
        return next.takeIf { it in 0 until pages.count }
    }

    LaunchedEffect(edge) {
        while (true) {
            val next = nextPage() ?: break
            delay(700)
            haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
            pages.show(next)
            move()
        }
    }

    if (list != null) {
        LaunchedEffect(speed != 0f) {
            while (speed != 0f) {
                withFrameNanos {}
                val by = list.scrollBy(speed)
                if (by == 0f) continue
                // The finger stays where it is, so that the block goes on over the list.
                listed += by
                held = held?.let { it.copy(y = it.y + by) }
                move()
            }
        }
    }

    val shown = preview ?: layout
    ControlPages(
        viewModel,
        shown,
        glass,
        side,
        // The corners of the blocks at the edge are where the back gesture starts.
        Modifier.systemGestureExclusion(),
        state = pages,
        held = held,
        kept = resized,
        empty = glass.soft.copy(alpha = .22f),
        note = stringResource(R.string.henshin_edit_hint).takeIf { preview == null },
    ) { block, place ->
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
            change(now.resized(block.id, next), block.id)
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
                                    change(now.moved(block.id, block.x, now.above(block)), block.id)
                                    true
                                }
                            )
                            add(
                                CustomAccessibilityAction(down) {
                                    change(now.moved(block.id, block.x, now.below(block)), block.id)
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
                        var first = HeldBlock(block.id, 0f, 0f)
                        var finger = 0f
                        var way = Offset.Zero
                        val near = 36.dp.toPx()
                        detectDragGesturesAfterLongPress(
                            onDragStart = { at ->
                                val places = pages.placesOf(now)
                                val from =
                                    places?.get(block.id) ?: return@detectDragGesturesAfterLongPress
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                first = HeldBlock(block.id, from.x + pages.inset, from.y)
                                finger = first.x + at.x
                                way = Offset.Zero
                                listed = 0f
                                start = places
                                held = first
                            },
                            onDragEnd = ::drop,
                            onDragCancel = ::drop,
                        ) { change, by ->
                            change.consume()
                            if (held == null) return@detectDragGesturesAfterLongPress
                            way += by
                            val y = first.y + way.y + listed
                            held = first.copy(x = first.x + way.x, y = y)
                            if (list != null) {
                                val seen = y - list.value
                                val low = seen + size.height - list.viewportSize
                                speed =
                                    when {
                                        seen < 0 -> seen.coerceAtLeast(-near)
                                        low > 0 -> low.coerceAtMost(near)
                                        else -> 0f
                                    } * .25f
                            }
                            edge =
                                when {
                                    finger + way.x < near -> -1
                                    finger + way.x > pages.stride - near -> 1
                                    else -> 0
                                }
                            // The others stay where they are until it is there.
                            if (nextPage() == null) move()
                        }
                    }
            )
            CompositionLocalProvider(LocalViewConfiguration provides exactTouch()) {
                if (isRemovable)
                    Badge(glass, remove, Modifier.align(Alignment.TopStart)) {
                        viewModel.remove(block.id)
                    }
                // The name of a small tile is below its corner.
                val below = with(density) { (place.height - place.width).toDp() }
                Handle(
                    glass,
                    Modifier.align(Alignment.BottomEnd)
                        .offset(y = if (block.hasName) -below else 0.dp)
                        .pointerInput(block.id) {
                            var from = block
                            var way = Offset.Zero
                            detectDragGestures(
                                onDragStart = {
                                    from = now[block.id] ?: block
                                    way = Offset.Zero
                                    resized = block.id
                                },
                                onDragEnd = ::drop,
                                onDragCancel = ::drop,
                            ) { change, by ->
                                change.consume()
                                way += by
                                val width = from.size.width + way.x / pages.unit
                                val height = from.size.height + way.y / pages.unit
                                val size =
                                    sizes.minBy { abs(it.width - width) + abs(it.height - height) }
                                show(now.resized(from.id, size))
                            }
                        },
                    ::nextSize,
                )
            }
        }
    }
}

/** Otherwise the corners of a small tile reach over its middle, at which it is moved. */
@Composable
private fun exactTouch(): ViewConfiguration {
    val usual = LocalViewConfiguration.current
    return remember(usual) {
        object : ViewConfiguration by usual {
            override val minimumTouchTargetSize = DpSize.Zero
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
            .size(34.dp)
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
                        modifier = Modifier.fillMaxWidth().aspectRatio(1f).block(glass),
                    ) {
                        choice.icon()
                    }
                    TileName(choice.name, glass.ink)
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
        modifier = Modifier.fillMaxWidth().height(46.dp).block(glass).padding(horizontal = 14.dp),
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
private fun RoundButton(
    @DrawableRes icon: Int,
    @StringRes label: Int,
    glass: HenshinGlass,
    isEnabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier.size(BUTTON)
                .block(glass)
                .clickable(enabled = isEnabled, role = Role.Button, onClick = onClick),
    ) {
        Icon(
            painterResource(icon),
            stringResource(label),
            Modifier.size(22.dp),
            if (isEnabled) glass.ink else glass.ink.copy(alpha = .38f),
        )
    }
}

@Composable
private fun DoneButton(glass: HenshinGlass, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier.height(BUTTON)
                .block(glass) { glass.accent }
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 18.dp),
    ) {
        Line(stringResource(R.string.henshin_edit_done), Color.White, 14.sp, FontWeight.Medium)
    }
}
