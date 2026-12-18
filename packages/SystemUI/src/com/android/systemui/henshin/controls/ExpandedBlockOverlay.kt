/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.controls

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.android.systemui.henshin.glass.HenshinCards
import com.android.systemui.henshin.volume.HenshinGlass
import com.android.systemui.res.R
import kotlin.math.roundToInt

private const val ANIMATION_MILLIS = 220

/** State and source geometry shared by one Henshin panel composition. */
@Stable
class ExpandedBlockController {
    var state by mutableStateOf<ExpandedBlockState>(ExpandedBlockState.Closed)
        private set

    private val progress = mutableStateOf(0f)

    /** How far the expanded block is shown: 0 while closed, 1 when it is open. */
    val animationProgress: Float
        get() = progress.value

    /** Written by the overlay that animates [state]; read by the scenes in layout and draw. */
    internal fun setAnimationProgress(value: Float) {
        progress.value = value.coerceIn(0f, 1f)
    }

    private val sourceBounds = mutableStateMapOf<String, Rect>()
    private val sourceCoordinates = mutableStateMapOf<String, LayoutCoordinates>()
    private val focusRestoreActions = mutableMapOf<String, () -> Unit>()
    private var hostCoordinates: LayoutCoordinates? = null

    fun open(blockId: String) {
        val next = state.open(blockId)
        if (state == ExpandedBlockState.Closed && next is ExpandedBlockState.Opening) {
            setAnimationProgress(0f)
        }
        state = next
    }

    fun opened(blockId: String) {
        state = state.opened(blockId)
        if (state is ExpandedBlockState.Open) setAnimationProgress(1f)
    }

    fun close() {
        state = state.close()
    }

    fun closed(blockId: String) {
        state = state.closed(blockId)
        if (state == ExpandedBlockState.Closed) {
            setAnimationProgress(0f)
            restoreFocus(blockId)
        }
    }

    fun cancel() {
        val blockId = state.blockIdOrNull()
        state = state.cancel()
        setAnimationProgress(0f)
        restoreFocus(blockId)
    }

    fun setSourceBounds(blockId: String, bounds: Rect?) {
        if (bounds == null) {
            if (state.blockIdOrNull() == blockId) cancel()
            sourceBounds.remove(blockId)
            sourceCoordinates.remove(blockId)
            focusRestoreActions.remove(blockId)
        } else {
            sourceBounds[blockId] = bounds
        }
    }

    fun setSourceCoordinates(blockId: String, coordinates: LayoutCoordinates?) {
        if (coordinates == null) {
            setSourceBounds(blockId, null)
            return
        }
        sourceCoordinates[blockId] = coordinates
        updateBounds(blockId, coordinates)
    }

    fun setHostCoordinates(coordinates: LayoutCoordinates?) {
        hostCoordinates = coordinates
        sourceCoordinates.forEach { (id, source) -> updateBounds(id, source) }
    }

    private fun updateBounds(blockId: String, source: LayoutCoordinates) {
        val host = hostCoordinates
        if (host != null && host.isAttached && source.isAttached) {
            sourceBounds[blockId] = host.localBoundingBoxOf(source, clipBounds = false)
        }
    }

    fun boundsFor(blockId: String): Rect? = sourceBounds[blockId]

    fun setFocusRestoreAction(blockId: String, action: (() -> Unit)?) {
        if (action == null) focusRestoreActions.remove(blockId)
        else focusRestoreActions[blockId] = action
    }

    fun restoreFocus(blockId: String?) {
        blockId?.let { focusRestoreActions[it] }?.let { action -> runCatching { action() } }
    }

    fun cancelIfMissing(blockIds: Set<String>) {
        val activeId = state.blockIdOrNull()
        if (activeId != null && activeId !in blockIds) cancel()
    }
}

@Composable
fun rememberExpandedBlockController(): ExpandedBlockController =
    remember { ExpandedBlockController() }

/**
 * Fades what lies beside the opened block while its card grows.
 *
 * The progress is read in the layer, so a frame of the animation does not recompose the scene.
 * [floor] is what is left when the block is fully open; 0 for what the card covers completely.
 */
fun Modifier.expandedFade(
    controller: ExpandedBlockController,
    floor: Float = .25f,
): Modifier = graphicsLayer { alpha = 1f - (1f - floor) * controller.animationProgress }

internal fun ExpandedBlockState.blockIdOrNull(): String? =
    when (this) {
        ExpandedBlockState.Closed -> null
        is ExpandedBlockState.Opening -> blockId
        is ExpandedBlockState.Open -> blockId
        is ExpandedBlockState.Closing -> blockId
    }

/**
 * The single expansion surface used by the separated and combined Henshin panels.
 *
 * The content slot remains owned by the caller so every block keeps its current SystemUI model.
 * The content is always measured at the final size of the card; while the card grows it is
 * clipped by the card and fades in, so nothing of it is laid out again on every frame.
 */
@Composable
fun ExpandedBlockOverlay(
    state: ExpandedBlockState,
    sourceBounds: Rect?,
    glass: HenshinGlass,
    onClose: () -> Unit,
    isContentAllowed: Boolean,
    paneTitle: String,
    onCancel: () -> Unit = onClose,
    onOpened: (String) -> Unit = {},
    onClosed: (String) -> Unit = {},
    isVisible: (Boolean) -> Unit = {},
    onProgress: (Float) -> Unit = {},
    controllerOwner: Any = Unit,
    content: @Composable () -> Unit,
) {
    val active = state.blockIdOrNull() != null
    val focusRequester = remember { FocusRequester() }
    val progress = remember { Animatable(if (state is ExpandedBlockState.Open) 1f else 0f) }
    val currentIsVisible by rememberUpdatedState(isVisible)
    val currentOnProgress by rememberUpdatedState(onProgress)

    BackHandler(enabled = active) { onClose() }

    DisposableEffect(active, controllerOwner) {
        HenshinCards.setExpandedOverlayActive(controllerOwner, active)
        currentIsVisible(active)
        onDispose {
            HenshinCards.setExpandedOverlayActive(controllerOwner, false)
            currentIsVisible(false)
        }
    }

    // The one place the animation lives: every frame goes to the controller and the cards.
    LaunchedEffect(progress) {
        snapshotFlow { progress.value }.collect { value ->
            currentOnProgress(value)
            HenshinCards.setExpandedProgress(controllerOwner, value)
        }
    }

    LaunchedEffect(state, isContentAllowed) {
        when (val current = state) {
            ExpandedBlockState.Closed -> progress.snapTo(0f)
            is ExpandedBlockState.Opening ->
                if (!isContentAllowed) {
                    // No empty card is animated.
                    onCancel()
                    progress.snapTo(0f)
                } else {
                    progress.animateTo(1f, tween(ANIMATION_MILLIS, easing = FastOutSlowInEasing))
                    onOpened(current.blockId)
                }
            is ExpandedBlockState.Open ->
                if (!isContentAllowed) onCancel() else progress.snapTo(1f)
            is ExpandedBlockState.Closing -> {
                progress.animateTo(0f, tween(ANIMATION_MILLIS, easing = FastOutSlowInEasing))
                onClosed(current.blockId)
            }
        }
    }

    LaunchedEffect(active, sourceBounds) {
        if (sourceBounds == null && active) onCancel()
    }

    LaunchedEffect(state) {
        if (state is ExpandedBlockState.Open) runCatching { focusRequester.requestFocus() }
    }

    if (!active || sourceBounds == null || !isContentAllowed) return

    val closeDescription = stringResource(R.string.accessibility_desc_close)
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val padding = WindowInsets.safeDrawing.asPaddingValues()

    BoxWithConstraints(Modifier.fillMaxSize().semantics { this.paneTitle = paneTitle }) {
        val hostWidth = maxWidth.takeIf { it.value.isFinite() } ?: 0.dp
        val hostHeight = maxHeight.takeIf { it.value.isFinite() } ?: 0.dp
        val start = padding.calculateStartPadding(layoutDirection)
        val end = padding.calculateEndPadding(layoutDirection)
        val left = if (layoutDirection == LayoutDirection.Rtl) end else start
        val top = padding.calculateTopPadding()
        val right = if (layoutDirection == LayoutDirection.Rtl) start else end
        val bottom = padding.calculateBottomPadding()
        val safeWidth = (hostWidth - left - right).coerceAtLeast(0.dp)
        val safeHeight = (hostHeight - top - bottom).coerceAtLeast(0.dp)
        val targetWidthDp = minOf(420.dp, (safeWidth - 32.dp).coerceAtLeast(0.dp))
        val targetHeightDp = minOf(520.dp, (safeHeight - 48.dp).coerceAtLeast(0.dp))
        val targetWidth = with(density) { targetWidthDp.toPx() }
        val targetHeight = with(density) { targetHeightDp.toPx() }
        val safeWidthPx = with(density) { safeWidth.toPx() }
        val safeHeightPx = with(density) { safeHeight.toPx() }
        val origin = with(density) { Offset(left.toPx(), top.toPx()) }
        val target =
            Rect(
                (safeWidthPx - targetWidth) / 2f,
                (safeHeightPx - targetHeight) / 2f,
                (safeWidthPx + targetWidth) / 2f,
                (safeHeightPx + targetHeight) / 2f,
            )
        val source =
            sourceBounds?.takeIf { it.isFinite }?.let {
                Rect(
                    it.left - origin.x,
                    it.top - origin.y,
                    it.right - origin.x,
                    it.bottom - origin.y,
                )
            } ?: Rect.Zero
        // Layout and draw read it, so a frame of the animation does not recompose the overlay.
        val animatedBounds = { lerp(source, target, progress.value.coerceIn(0f, 1f)) }
        val cardBounds = remember { CardBounds() }
        val swallowScroll = remember {
            object : NestedScrollConnection {
                override fun onPostScroll(
                    consumed: Offset,
                    available: Offset,
                    source: NestedScrollSource,
                ): Offset = available

                override suspend fun onPostFling(
                    consumed: Velocity,
                    available: Velocity,
                ): Velocity = available
            }
        }

        Box(Modifier.fillMaxSize().padding(start = left, top = top, end = right, bottom = bottom)) {
            Box(
                Modifier.fillMaxSize()
                    .testTag("henshin_expanded_scrim")
                    .drawBehind { drawRect(Color.Black.copy(alpha = .26f * progress.value)) }
                    .semantics {
                        contentDescription = closeDescription
                        onClick(label = closeDescription) {
                            onClose()
                            true
                        }
                    }
                    .pointerInput(cardBounds) {
                        closeScrimGestures(cardBounds = { cardBounds.value }, onClose = onClose)
                    }
            ) {
                Box(
                    Modifier.offset {
                            val bounds = animatedBounds()
                            IntOffset(bounds.left.roundToInt(), bounds.top.roundToInt())
                        }
                        .graphicsLayer {
                            clip = true
                            shape = glass.shape
                        }
                        .pointerInput(Unit) { swallowCardGestures() }
                        .nestedScroll(swallowScroll)
                        .focusRequester(focusRequester)
                        .focusable()
                        .testTag("henshin_expanded_content")
                        .block(glass)
                        .layout { measurable, constraints ->
                            val bounds = animatedBounds()
                            val width = bounds.width.roundToInt().coerceAtLeast(1)
                            val height = bounds.height.roundToInt().coerceAtLeast(1)
                            cardBounds.value = bounds
                            // The content is measured once at the final size, never per frame.
                            val contentWidth =
                                targetWidth.roundToInt().coerceIn(0, constraints.maxWidth)
                            val contentHeight =
                                targetHeight.roundToInt().coerceIn(0, constraints.maxHeight)
                            val placeable =
                                measurable.measure(Constraints.fixed(contentWidth, contentHeight))
                            layout(width, height) {
                                placeable.place(
                                    ((width - contentWidth) / 2f).roundToInt(),
                                    ((height - contentHeight) / 2f).roundToInt(),
                                )
                            }
                        }
                ) {
                    Box(Modifier.fillMaxSize().graphicsLayer { alpha = progress.value }) {
                        content()
                    }
                }
            }
        }
    }
}

/** A full-panel host that keeps the shared overlay outside scrolling panel content. */
@Composable
fun ExpandedBlockOverlayHost(
    controller: ExpandedBlockController,
    glass: HenshinGlass,
    isContentAllowed: (blockId: String) -> Boolean,
    paneTitle: @Composable (blockId: String) -> String,
    modifier: Modifier = Modifier,
    onVisibilityChanged: (Boolean) -> Unit = {},
    content: @Composable (blockId: String) -> Unit,
) {
    val activeId = controller.state.blockIdOrNull()
    DisposableEffect(controller) {
        onDispose {
            controller.setHostCoordinates(null)
            controller.cancel()
        }
    }
    BoxWithConstraints(
        modifier.fillMaxSize().onGloballyPositioned(controller::setHostCoordinates)
    ) {
        if (activeId != null) {
            ExpandedBlockOverlay(
                state = controller.state,
                sourceBounds = controller.boundsFor(activeId),
                glass = glass,
                onClose = controller::close,
                isContentAllowed = isContentAllowed(activeId),
                paneTitle = paneTitle(activeId),
                onCancel = controller::cancel,
                onOpened = controller::opened,
                onClosed = controller::closed,
                isVisible = onVisibilityChanged,
                onProgress = controller::setAnimationProgress,
                controllerOwner = controller,
                content = { content(activeId) },
            )
        }
    }
}

/** The bounds of the card as it was last placed, for the scrim to leave the card alone. */
private class CardBounds {
    var value: Rect = Rect.Zero
}

/**
 * Takes the drag that no block inside the card wanted, after the touch slop only.
 *
 * Consuming before the slop would cancel the slop check of a slider, pager, or list inside the
 * card, which looks at the Final pass.
 */
private suspend fun PointerInputScope.swallowCardGestures() {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        var passedSlop = false
        var up: PointerInputChange? = null
        var anyPressed = true
        while (anyPressed) {
            val event = awaitPointerEvent()
            anyPressed = event.changes.any { it.pressed }
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) {
                up = change
            } else if (!change.isConsumed) {
                if (!passedSlop &&
                    (change.position - down.position).getDistance() > viewConfiguration.touchSlop
                ) {
                    passedSlop = true
                }
                if (passedSlop) change.consume()
            }
        }
        // A tap that nothing inside took belongs to the card, not to the scrim behind it.
        if (!passedSlop) up?.let { if (!it.isConsumed) it.consume() }
    }
}

/** Closes the overlay on a tap outside the card, and keeps every other gesture away. */
private suspend fun PointerInputScope.closeScrimGestures(
    cardBounds: () -> Rect,
    onClose: () -> Unit,
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        // Inside the card the card itself takes the gesture, and nothing here may cancel the
        // slop check of its sliders or lists.
        if (cardBounds().contains(down.position)) return@awaitEachGesture
        down.consume()
        var moved = false
        var anyPressed = true
        while (anyPressed) {
            val event = awaitPointerEvent()
            anyPressed = event.changes.any { it.pressed }
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) break
            if (!moved &&
                (change.position - down.position).getDistance() > viewConfiguration.touchSlop
            ) {
                moved = true
            }
            if (moved) change.consume()
        }
        if (!moved) onClose()
    }
}

private fun lerp(start: Rect, end: Rect, fraction: Float): Rect =
    Rect(
        start.left + (end.left - start.left) * fraction,
        start.top + (end.top - start.top) * fraction,
        start.right + (end.right - start.right) * fraction,
        start.bottom + (end.bottom - start.bottom) * fraction,
    )

private val Rect.isFinite: Boolean
    get() = left.isFinite() && top.isFinite() && right.isFinite() && bottom.isFinite()
