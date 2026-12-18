/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.controls

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.android.systemui.henshin.shade.PanelPull
import com.android.systemui.henshin.volume.HenshinGlass
import com.android.systemui.res.R
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/** From one unit of a wide grid to the next. A button is 70 dp large. */
private val WIDE_UNIT = (70.dp + GAP) / ControlsLayout.CELL
private val LEAST_UNIT = 18.dp
/** Three lines of tiles. */
private const val WIDE_ROWS = 3 * ControlsLayout.CELL
/** The least space between the two parts of a wide grid. */
private val MIDDLE = 24.dp
/** The dots with the space above them. */
private val DOTS = 24.dp
private val DOT = 6.dp
/** Below everything. */
private val END = 12.dp

private val GLIDE = spring<Float>(.82f, 420f, .5f)

/** A block under the finger, in pixels from the corner of what is seen of the pages. */
internal data class HeldBlock(val id: String, val x: Float, val y: Float)

/** Which page is seen. */
@Stable
internal class PagesState {
    val scroll = ScrollState(0)
    /** From one page to the next. */
    var stride by mutableIntStateOf(0)
        internal set

    var count by mutableIntStateOf(1)
        internal set

    var unit = 1f
        internal set

    /** From the edge to the first blocks of a page. */
    var inset = 0
        internal set

    var isRtl = false
        internal set

    /** Where the blocks of any layout would be in the same room. */
    var placesOf: (ControlsLayout) -> ControlPlaces? = { null }
        internal set

    val page: Int
        get() =
            if (stride == 0) 0
            else (scroll.value.toFloat() / stride).roundToInt().coerceIn(0, count - 1)

    /** The way from the left end of all pages to what is seen. */
    val offset: Int
        get() = if (isRtl) (count - 1) * stride - scroll.value else scroll.value

    suspend fun show(page: Int) =
        scroll.animateScrollTo(page.coerceIn(0, count - 1) * stride, spring(1f, 380f))
}

/** Stops at whole pages, and goes at most one further. */
private class PageFling(private val state: PagesState, density: Density) : FlingBehavior {
    private val least = with(density) { 250.dp.toPx() }

    override suspend fun ScrollScope.performFling(initialVelocity: Float): Float {
        if (state.stride == 0) return initialVelocity
        val now = state.scroll.value.toFloat()
        val place = now / state.stride
        val page =
            when {
                initialVelocity > least -> floor(place) + 1
                initialVelocity < -least -> ceil(place) - 1
                else -> place.roundToInt().toFloat()
            }
        val way = page.coerceIn(0f, state.count - 1f) * state.stride - now
        // The panels may go on with it.
        if (way == 0f) return initialVelocity
        var last = 0f
        animate(0f, way, initialVelocity, spring(1f, 380f)) { value, _ ->
            scrollBy(value - last)
            last = value
        }
        return 0f
    }
}

/**
 * From one unit of the grid to the next, in both directions, so that buttons are circles. On a low
 * screen it is as small as the highest block needs to be on one page.
 */
private fun Density.unitOf(layout: ControlsLayout, width: Int, height: Int): Float {
    val most = width + GAP.toPx()
    val units = layout.blocks.maxOfOrNull { it.size.height } ?: 1
    val high = highest(height, units)
    if (layout.columns == ControlsLayout.COLUMNS) return minOf(most / layout.columns, high)
    return minOf(WIDE_UNIT.toPx(), (most - MIDDLE.toPx()) / layout.columns, high)
}

/** The unit with which so many of them are as high as a page. */
private fun Density.highest(height: Int, units: Int): Float =
    ((height - DOTS.toPx() + GAP.toPx()) / units).coerceAtLeast(LEAST_UNIT.toPx())

/** The units for the large blocks of a wide grid, which its tiles do not need. */
private fun Density.leftOf(width: Int, height: Int): Int {
    val unit = minOf(WIDE_UNIT.toPx(), highest(height, WIDE_ROWS))
    val units = ((width + GAP.toPx() - MIDDLE.toPx()) / unit).toInt()
    return (units - ControlsLayout.COLUMNS).coerceAtLeast(ControlsLayout.COLUMNS)
}

/** The height of each name with the space above it. */
@Composable
private fun rememberNames(
    viewModel: HenshinControlsViewModel,
    layout: ControlsLayout,
    button: Float,
): Map<String, Float> {
    val measurer = rememberTextMeasurer()
    val style = nameStyle()
    val lines = nameLines()
    val density = LocalDensity.current
    val width = with(density) { nameWidth(button.roundToInt()) }
    return layout.blocks
        .filter { it.hasName }
        .mapNotNull { block ->
            key(block.id) {
                viewModel.tile(block.id)?.let { tile ->
                    val label by
                        produceState(tile.currentState.label?.toString().orEmpty(), tile) {
                            tile.state.collect { value = it.label?.toString().orEmpty() }
                        }
                    val height =
                        remember(label, style, lines, width, measurer) {
                            val text =
                                measurer.measure(
                                    label,
                                    style,
                                    TextOverflow.Ellipsis,
                                    maxLines = lines,
                                    constraints = Constraints(maxWidth = width),
                                )
                            text.size.height + with(density) { NAME_TOP.toPx() }
                        }
                    block.id to height
                }
            }
        }
        .toMap()
}

/**
 * The blocks on as many pages as they need. All pages are one wide surface, so that a block can go
 * from one to another under the finger.
 *
 * @param isWide whether the large blocks are beside the tiles
 * @param side from the edge of the panel to the blocks. The pages slide below it.
 * @param empty the color of the dots at free places
 * @param kept a block that is drawn wherever it is, as a finger holds it
 * @param note shown below if there is room
 */
@Composable
internal fun ControlPages(
    viewModel: HenshinControlsViewModel,
    layout: ControlsLayout,
    glass: HenshinGlass,
    side: Dp,
    modifier: Modifier = Modifier,
    isWide: Boolean = false,
    state: PagesState = remember { PagesState() },
    held: HeldBlock? = null,
    kept: String? = null,
    empty: Color = Color.Unspecified,
    note: String? = null,
    pull: () -> Float = { 1f },
    expansion: ExpandedBlockController? = null,
    content: @Composable (ControlBlock, ControlPlace) -> Unit,
) {
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
            .padding(bottom = END)
    ) {
        val density = LocalDensity.current
        val width = constraints.maxWidth
        val high = constraints.maxHeight
        val layout =
            remember(layout, isWide, width, high, density) {
                if (isWide) layout.wide(density.leftOf(width, high)) else layout
            }
        val room =
            with(density) {
                val unit = unitOf(layout, width, high)
                val middle = width + GAP.toPx() - layout.columns * unit
                ControlRoom(high.toFloat(), unit, GAP.toPx(), middle, DOTS.toPx())
            }
        val names = rememberNames(viewModel, layout, ControlsLayout.CELL * room.unit - room.gap)
        val places = remember(layout, room, names) { ControlPlaces(layout, room, names) }
        val border = with(density) { side.roundToPx() }
        // A narrow grid with small units is in the middle.
        val inset = if (isWide) border else border + (room.middle / 2).roundToInt()
        val stride = width + 2 * border
        val count = places.pages.size
        val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        SideEffect {
            state.stride = stride
            state.count = count
            state.unit = room.unit
            state.inset = inset
            state.isRtl = isRtl
            state.placesOf = { ControlPlaces(it, room, names) }
        }
        fun left(page: Int) = (if (isRtl) count - 1 - page else page) * stride + inset.toFloat()

        Column {
            val dots = if (count > 1) room.dots else 0f
            // The dots stay on the screen, whatever happens.
            val most = places.height.coerceAtMost(high - dots)
            val height by animateFloatAsState(most, GLIDE, label = "height")
            Box(
                Modifier.layout { measurable, _ ->
                        val size = Constraints.fixed(stride, height.roundToInt())
                        val placeable = measurable.measure(size)
                        layout(width, placeable.height) { placeable.place(-border, 0) }
                    }
                    .horizontalScroll(
                        state.scroll,
                        overscrollEffect = null,
                        enabled = count > 1 && held == null,
                        flingBehavior = remember(state, density) { PageFling(state, density) },
                    )
            ) {
                Box(
                    contentAlignment = AbsoluteAlignment.TopLeft,
                    modifier =
                        Modifier.layout { measurable, constraints ->
                                val size = Constraints.fixed(stride * count, constraints.maxHeight)
                                val placeable = measurable.measure(size)
                                layout(placeable.width, placeable.height) { placeable.place(0, 0) }
                            }
                            .drawBehind {
                                if (!empty.isSpecified) return@drawBehind
                                for (it in places.empties) {
                                    val middle = Offset(it.width / 2, it.height / 2)
                                    val corner = Offset(left(it.page) + it.x, it.y)
                                    drawCircle(empty, 3.dp.toPx(), corner + middle)
                                }
                            },
                ) {
                    for (block in layout.blocks) key(block.id) {
                        val place = places.getValue(block.id)
                        PagedBlock(
                            place,
                            left(place.page) + place.x,
                            state,
                            held?.takeIf { it.id == block.id },
                            isKept = kept == block.id,
                            part = { PanelPull.part(pull(), it / places.height.coerceAtLeast(1f)) },
                            onPlaced = { expansion?.setSourceCoordinates("grid:${block.id}", it) },
                        ) {
                            content(block, place)
                        }
                    }
                }
            }
            if (count > 1) Dots(state, count, isRtl, glass) { PanelPull.part(pull(), 1f) }
            if (note != null && high - dots - places.height > with(density) { 56.dp.toPx() })
                Line(
                    note,
                    glass.soft,
                    12.sp,
                    modifier = Modifier.fillMaxWidth().padding(top = 18.dp),
                    lines = 2,
                    align = TextAlign.Center,
                )
        }
    }
}

/** A block glides to its place, or is where the finger holds it. */
@Composable
private fun PagedBlock(
    place: ControlPlace,
    left: Float,
    state: PagesState,
    held: HeldBlock?,
    isKept: Boolean,
    part: (Float) -> Float,
    onPlaced: (LayoutCoordinates?) -> Unit,
    content: @Composable () -> Unit,
) {
    val way = if (held != null) snap() else GLIDE
    val x by
        animateFloatAsState(if (held != null) held.x + state.offset else left, way, label = "x")
    val y by animateFloatAsState(held?.y ?: place.y, way, label = "y")
    val width by animateFloatAsState(place.width, GLIDE, label = "width")
    val height by animateFloatAsState(place.height, GLIDE, label = "height")
    val isHeld by rememberUpdatedState(held != null || isKept)
    // What lies on the other pages is neither drawn nor read out.
    val isSeen by
        remember(state) {
            derivedStateOf {
                val start = state.offset
                isHeld || state.stride == 0 || x + width > start && x < start + state.stride
            }
        }
    Box(
        propagateMinConstraints = true,
        modifier =
            Modifier.zIndex(if (held != null) 1f else 0f).layout { measurable, _ ->
                val size =
                    Constraints.fixed(
                        width.roundToInt().coerceAtLeast(0),
                        height.roundToInt().coerceAtLeast(0),
                    )
                val placeable = measurable.measure(size)
                layout(placeable.width, placeable.height) {
                    if (!isSeen) return@layout
                    placeable.placeWithLayer(x.roundToInt(), y.roundToInt()) {
                        val open = part(y)
                        if (open == 1f) return@placeWithLayer
                        // Those below come the farther way, out of the corner.
                        val scale = .86f + .14f * open
                        transformOrigin = TransformOrigin(1f, 0f)
                        scaleX = scale
                        scaleY = scale
                        alpha = (open * 1.5f).coerceIn(0f, 1f)
                        translationY = -(1f - open) * (32.dp.toPx() + y * .35f)
                    }
                }
            }
                // The expanded card grows out of where the block is seen.
                .onGloballyPositioned(onPlaced),
    ) {
        content()
    }
    val currentOnPlaced by rememberUpdatedState(onPlaced)
    DisposableEffect(Unit) { onDispose { currentOnPlaced(null) } }
}

/** One dot for each page. That of the page which is seen is longer. */
@Composable
private fun Dots(
    state: PagesState,
    count: Int,
    isRtl: Boolean,
    glass: HenshinGlass,
    part: () -> Float,
) {
    val page by remember(state) { derivedStateOf { state.page } }
    val label = stringResource(R.string.accessibility_quick_settings_page, page + 1, count)
    Canvas(
        Modifier.fillMaxWidth()
            .padding(top = DOTS - DOT)
            .height(DOT)
            .graphicsLayer { alpha = part().coerceIn(0f, 1f) }
            .clearAndSetSemantics { contentDescription = label }
    ) {
        val dot = size.height
        val more = dot * 2
        val now = if (state.stride == 0) 0f else state.scroll.value.toFloat() / state.stride
        var x = (size.width - (2 * count - 1) * dot - more) / 2
        for (i in 0 until count) {
            val near = (1f - abs((if (isRtl) count - 1 - i else i) - now)).coerceIn(0f, 1f)
            val long = dot + more * near
            drawRoundRect(
                glass.ink.copy(alpha = .28f + .62f * near),
                Offset(x, 0f),
                Size(long, dot),
                CornerRadius(dot / 2),
            )
            x += long + dot
        }
    }
}
