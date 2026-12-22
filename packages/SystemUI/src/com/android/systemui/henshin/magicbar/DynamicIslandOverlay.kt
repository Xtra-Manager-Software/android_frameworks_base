/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.magicbar

import android.content.Context
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Region
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.ViewTreeObserver
import android.view.WindowManager
import android.view.WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
import android.view.WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
import android.view.WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
import android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
import android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
import android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
import android.view.WindowManager.LayoutParams.TYPE_NAVIGATION_BAR_PANEL
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** Lightweight Lifecycle/SavedState/ViewModel host for standalone WindowManager ComposeViews. */
private class OverlayOwner : LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {
    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateController = SavedStateRegistryController.create(this)
    override val viewModelStore = ViewModelStore()

    override val lifecycle: Lifecycle
        get() = lifecycleRegistry

    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateController.savedStateRegistry

    fun start() {
        savedStateController.performRestore(Bundle())
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    fun destroy() {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        viewModelStore.clear()
    }
}

/**
 * Floating WindowManager overlay hosting:
 * 1) Pure OLED Dynamic Island with responsive edge-anchored length tuning and symmetric
 *    expand/collapse morphing around DisplayCutout.
 * 2) The expanded floating card when tapping the One UI-style Now Bar status chip.
 *
 * Delays detach by 340ms on hide/collapse so exit animations play out completely before removal.
 */
class DynamicIslandOverlay(private val context: Context) {
    private val windowManager = context.getSystemService(WindowManager::class.java)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val detachRunnable = Runnable { detach() }

    private var rootView: ComposeView? = null
    private var owner: OverlayOwner? = null
    private var attached = false

    private val touchRectPrimary = Rect()
    private val touchRectSplit = Rect()
    private var expandedFullTouch = false

    private val insetsListener =
        ViewTreeObserver.OnComputeInternalInsetsListener { info ->
            if (expandedFullTouch) {
                info.setTouchableInsets(ViewTreeObserver.InternalInsetsInfo.TOUCHABLE_INSETS_FRAME)
            } else {
                val region = Region()
                if (!touchRectPrimary.isEmpty) region.op(touchRectPrimary, Region.Op.UNION)
                if (!touchRectSplit.isEmpty) region.op(touchRectSplit, Region.Op.UNION)
                info.touchableRegion.set(region)
                info.setTouchableInsets(ViewTreeObserver.InternalInsetsInfo.TOUCHABLE_INSETS_REGION)
            }
        }

    fun syncVisibility(uiState: MagicBarUiState) {
        mainHandler.removeCallbacks(detachRunnable)
        val shouldHostOverlay =
            uiState.showDynamicIsland || (uiState.showNowBarStatusChip && uiState.isExpanded)
        expandedFullTouch = uiState.isExpanded && shouldHostOverlay
        if (!shouldHostOverlay) {
            touchRectPrimary.setEmpty()
            touchRectSplit.setEmpty()
            if (attached) {
                mainHandler.postDelayed(detachRunnable, 340L)
            }
            return
        }
        attach()
    }

    fun refreshLayout() {
        if (!attached) return
        rootView?.requestLayout()
    }

    private fun computeCutoutGeometry(): Pair<IslandCutoutGeometry, Int> {
        val metrics = windowManager.currentWindowMetrics
        val width = metrics.bounds.width()
        val cutoutRect = metrics.windowInsets.displayCutout?.boundingRectTop ?: Rect()
        val isLandscape =
            context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        return IslandCutoutGeometry.compute(
            screenWidthPx = width,
            cutoutLeft = cutoutRect.left,
            cutoutTop = cutoutRect.top,
            cutoutRight = cutoutRect.right,
            cutoutBottom = cutoutRect.bottom,
            density = context.resources.displayMetrics.density,
            isLandscape = isLandscape,
        ) to width
    }

    private fun attach() {
        if (attached) return
        val newOwner = OverlayOwner().apply { start() }
        val view =
            ComposeView(context).apply {
                setViewTreeLifecycleOwner(newOwner)
                setViewTreeSavedStateRegistryOwner(newOwner)
                setViewTreeViewModelStoreOwner(newOwner)
                setContent {
                    val state by MagicBarHub.uiState.collectAsState()
                    val assets by MagicBarHub.assets.collectAsState()
                    val (geo, screenW) =
                        remember(state.isLandscape, state.settings.mode) { computeCutoutGeometry() }
                    DynamicIslandHostContent(
                        state = state,
                        assets = assets,
                        geo = geo,
                        screenWidthPx = screenW,
                        onPrimaryBounds = { r -> touchRectPrimary.set(r) },
                        onSplitBounds = { r -> touchRectSplit.set(r) },
                    )
                }
            }
        val lp =
            WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                    TYPE_NAVIGATION_BAR_PANEL,
                    FLAG_NOT_FOCUSABLE or
                        FLAG_NOT_TOUCH_MODAL or
                        FLAG_LAYOUT_IN_SCREEN or
                        FLAG_LAYOUT_NO_LIMITS or
                        FLAG_HARDWARE_ACCELERATED,
                    PixelFormat.TRANSLUCENT,
                )
                .apply {
                    gravity = Gravity.TOP or Gravity.START
                    layoutInDisplayCutoutMode = LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                    title = "HenshinMagicBar"
                }
        try {
            windowManager.addView(view, lp)
            view.viewTreeObserver.addOnComputeInternalInsetsListener(insetsListener)
            rootView = view
            owner = newOwner
            attached = true
        } catch (_: Throwable) {
            newOwner.destroy()
        }
    }

    fun detach() {
        mainHandler.removeCallbacks(detachRunnable)
        if (!attached) return
        val view = rootView
        rootView = null
        attached = false
        try {
            view?.viewTreeObserver?.removeOnComputeInternalInsetsListener(insetsListener)
            if (view != null) {
                windowManager.removeViewImmediate(view)
            }
        } catch (_: Throwable) {}
        owner?.destroy()
        owner = null
    }
}

@Composable
private fun DynamicIslandHostContent(
    state: MagicBarUiState,
    assets: Map<String, MagicBarAsset>,
    geo: IslandCutoutGeometry,
    screenWidthPx: Int,
    onPrimaryBounds: (Rect) -> Unit,
    onSplitBounds: (Rect) -> Unit,
) {
    // Cache last active item & mode so exit animations render content during the 340ms detach window.
    var lastPrimary by remember { mutableStateOf<MagicBarItem?>(null) }
    var lastShowIsland by remember { mutableStateOf(state.showDynamicIsland) }
    if (state.primaryItem != null) {
        lastPrimary = state.primaryItem
        lastShowIsland = state.showDynamicIsland
    }
    val islandVisible = state.showDynamicIsland
    val isIdle = islandVisible && state.primaryItem == null
    val primary = state.primaryItem ?: lastPrimary
    if (primary == null && !islandVisible) return

    val isExp = state.isExpanded && state.primaryItem != null && (islandVisible || state.showNowBarStatusChip)
    val secondary = if (islandVisible && !isIdle && !state.isExpanded) state.secondaryItem else null

    val density = LocalDensity.current
    val screenWidthDp = with(density) { (screenWidthPx / density.density).dp }
    val lenDp =
        state.settings.islandLengthDp.coerceIn(
            MagicBarSettings.MIN_ISLAND_LENGTH_DP,
            MagicBarSettings.MAX_ISLAND_LENGTH_DP,
        )
    val accentColor =
        if (isIdle || primary == null) Color.White else MagicPalette.colorFor(primary.accent)

    val cutoutWidthDp =
        with(density) { (geo.cutoutWidthPx / density.density).dp.coerceIn(18.dp, 26.dp) }
    val compactHeightDp =
        if (geo.hasCutout) {
            with(density) { (geo.cutoutHeightPx / density.density).dp.coerceIn(30.dp, 36.dp) }
        } else {
            30.dp
        }
    val compactHeightPx = with(density) { compactHeightDp.roundToPx() }
    val compactTopY = geo.topY

    // Edge padding keeps icons anchored close to the left and right curves of the capsule.
    val edgePadDp = (10f + if (lenDp < 0) lenDp * 0.3f else 0f).coerceIn(6f, 10f).dp
    val centerGapDp = cutoutWidthDp + if (lenDp < 0) 4.dp else 10.dp
    val maxSafeWidthDp = (screenWidthDp - 24.dp).coerceAtLeast(140.dp)

    var leadingWidthPx by remember { mutableIntStateOf(0) }
    var trailingWidthPx by remember { mutableIntStateOf(0) }
    var expandedHeightPx by remember { mutableIntStateOf(0) }

    val leadingWidthDp = with(density) { leadingWidthPx.toDp() }
    val trailingWidthDp = with(density) { trailingWidthPx.toDp() }

    val expandedWidthDp =
        with(density) { ((screenWidthPx / density.density) - 32f).coerceIn(280f, 396f).dp }
    val expandedHeightDp =
        if (expandedHeightPx > 0) with(density) { expandedHeightPx.toDp() } else 180.dp

    // Direct width calculation: extra length grows strictly BETWEEN the left icon and right visual,
    // so both ride outward symmetrically to the pill edges (zero empty black wings, zero feedback loop).
    val targetCompactWidthDp =
        if (isIdle) {
            (cutoutWidthDp + 40.dp + lenDp.dp).coerceIn(cutoutWidthDp + 20.dp, maxSafeWidthDp)
        } else {
            val measuredSumDp =
                if (leadingWidthPx > 0 && trailingWidthPx > 0) {
                    leadingWidthDp + trailingWidthDp
                } else {
                    82.dp
                }
            val naturalDp = measuredSumDp + centerGapDp + (edgePadDp * 2)
            val addedDp = if (lenDp > 0) lenDp.dp else 0.dp
            val minSafeDp = (measuredSumDp + cutoutWidthDp + 16.dp).coerceAtLeast(cutoutWidthDp + 32.dp)
            (naturalDp + addedDp).coerceIn(minSafeDp, maxSafeWidthDp)
        }

    // Track expand/collapse vs live length slider dragging so slider feels 1:1 instantaneous.
    var prevExpanded by remember { mutableStateOf(isExp) }
    val widthStiffness =
        if (prevExpanded != isExp) Spring.StiffnessMediumLow else Spring.StiffnessHigh
    LaunchedEffect(isExp) { prevExpanded = isExp }

    val islandWidthDp by
        animateDpAsState(
            targetValue = if (isExp) expandedWidthDp else targetCompactWidthDp,
            animationSpec =
                spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = widthStiffness,
                ),
            label = "islandW",
        )
    val islandHeightDp by
        animateDpAsState(
            targetValue = if (isExp) expandedHeightDp else compactHeightDp,
            animationSpec =
                spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            label = "islandH",
        )
    val cornerDp by
        animateDpAsState(
            targetValue = if (isExp) 30.dp else compactHeightDp / 2,
            animationSpec =
                spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            label = "islandCorner",
        )

    // Always dead-centered on the punch hole so lengthening and collapsing remain 100% symmetric.
    val centerOffsetX = geo.centerX - (screenWidthPx / 2)

    // Absorb-into-island spring entrance + brief rim pulse when leaving an app.
    val absorbProgress = remember { Animatable(if (islandVisible) 1f else 0f) }
    val rimBurst = remember { Animatable(0f) }
    val idleTapScale = remember { Animatable(1f) }
    val uiScope = rememberCoroutineScope()

    LaunchedEffect(state.absorbPulseToken, islandVisible, isIdle) {
        if (islandVisible && !isIdle) {
            absorbProgress.snapTo(0f)
            rimBurst.snapTo(1f)
            coroutineScope {
                launch {
                    absorbProgress.animateTo(
                        1f,
                        spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMediumLow),
                    )
                }
                launch { rimBurst.animateTo(0f, tween(420)) }
            }
        } else if (islandVisible) {
            absorbProgress.snapTo(1f)
            rimBurst.snapTo(0f)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Outside-tap scrim when expanded.
        AnimatedVisibility(
            visible = isExp,
            enter = fadeIn(tween(170)),
            exit = fadeOut(tween(240)),
        ) {
            Box(
                modifier =
                    Modifier.fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.44f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            MagicBarHub.setExpanded(false)
                        }
            )
        }

        // Now Bar status chip floating expanded card (separate path when Dynamic Island is off).
        if (primary != null && (!lastShowIsland || (!islandVisible && state.showNowBarStatusChip))) {
            AnimatedVisibility(
                visible = state.isExpanded && state.showNowBarStatusChip && !islandVisible,
                enter =
                    expandHorizontally(
                        animationSpec =
                            spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
                        expandFrom = Alignment.CenterHorizontally,
                    ) +
                        scaleIn(
                            initialScale = 0.88f,
                            animationSpec =
                                spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
                        ) +
                        fadeIn(tween(160)),
                exit =
                    shrinkHorizontally(
                        animationSpec =
                            spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
                        shrinkTowards = Alignment.CenterHorizontally,
                    ) +
                        scaleOut(targetScale = 0.88f, animationSpec = tween(180)) +
                        fadeOut(tween(200)),
                modifier =
                    Modifier.align(Alignment.TopCenter)
                        .padding(top = 42.dp)
                        .padding(horizontal = 16.dp)
                        .widthIn(max = 396.dp)
                        .pointerInput(Unit) {
                            var totalDy = 0f
                            detectVerticalDragGestures(
                                onDragEnd = {
                                    if (totalDy < -48f) MagicBarHub.setExpanded(false)
                                    totalDy = 0f
                                },
                                onVerticalDrag = { _, dragAmount -> totalDy += dragAmount },
                            )
                        },
            ) {
                MagicBarRichCard(
                    item = primary,
                    artwork = assets[primary.id]?.artwork,
                    isIsland = false,
                    isDark = true,
                    onAction = { MagicBarHub.performAction(primary, it) },
                    onOpen = {
                        MagicBarHub.setExpanded(false)
                        MagicBarHub.openItem(primary)
                    },
                    onCollapse = { MagicBarHub.setExpanded(false) },
                    modifier =
                        Modifier.onGloballyPositioned { coords ->
                            val b = coords.boundsInWindow()
                            onPrimaryBounds(
                                Rect(
                                    b.left.toInt(),
                                    b.top.toInt(),
                                    b.right.toInt(),
                                    b.bottom.toInt(),
                                )
                            )
                        },
                )
            }
        }

        // Single-surface pure OLED Dynamic Island capsule locked symmetrically to geo.centerX.
        AnimatedVisibility(
            visible = islandVisible,
            enter = fadeIn(tween(110)),
            exit = fadeOut(tween(210)) + scaleOut(targetScale = 0.70f, animationSpec = tween(210)),
            modifier =
                Modifier.align(Alignment.TopCenter)
                    .offset { IntOffset(centerOffsetX, compactTopY) },
        ) {
            val borderColor =
                if (rimBurst.value > 0.01f && !isIdle) {
                    accentColor.copy(alpha = 0.12f + 0.42f * rimBurst.value)
                } else {
                    MagicPalette.HairlineDark
                }
            val shape = RoundedCornerShape(cornerDp.coerceAtLeast(0.dp))
            Box(
                modifier =
                    Modifier.width(islandWidthDp.coerceAtLeast(compactHeightDp))
                        .height(islandHeightDp.coerceAtLeast(compactHeightDp))
                        .graphicsLayer {
                            if (!isExp) {
                                val p = absorbProgress.value
                                translationY = (1f - p) * 24.dp.toPx()
                                scaleX = (0.70f + 0.30f * p) * idleTapScale.value
                                scaleY = (0.64f + 0.36f * p) * idleTapScale.value
                                alpha = p.coerceIn(0f, 1f)
                            }
                        }
                        .clip(shape)
                        .background(MagicPalette.IslandBlack)
                        .border(if (isExp) 0.dp else 0.5.dp, borderColor, shape)
                        .onGloballyPositioned { coords ->
                            val b = coords.boundsInWindow()
                            onPrimaryBounds(
                                Rect(
                                    b.left.toInt(),
                                    b.top.toInt(),
                                    b.right.toInt(),
                                    b.bottom.toInt(),
                                )
                            )
                        },
                contentAlignment = Alignment.Center,
            ) {
                // Expanded rich card
                if (primary != null) {
                    AnimatedVisibility(
                        visible = isExp,
                        enter = fadeIn(tween(160, delayMillis = 45)),
                        exit = fadeOut(tween(80)),
                    ) {
                        Box(
                            modifier =
                                Modifier.requiredWidth(expandedWidthDp)
                                    .wrapContentHeight(unbounded = true)
                                    .onGloballyPositioned { c ->
                                        if (c.size.height > 0) expandedHeightPx = c.size.height
                                    }
                                    .pointerInput(Unit) {
                                        var totalDy = 0f
                                        detectVerticalDragGestures(
                                            onDragEnd = {
                                                if (totalDy < -48f) MagicBarHub.setExpanded(false)
                                                totalDy = 0f
                                            },
                                            onVerticalDrag = { _, dragAmount -> totalDy += dragAmount },
                                        )
                                    }
                        ) {
                            MagicBarRichCard(
                                item = primary,
                                artwork = assets[primary.id]?.artwork,
                                isIsland = true,
                                isDark = true,
                                onAction = { MagicBarHub.performAction(primary, it) },
                                onOpen = {
                                    MagicBarHub.setExpanded(false)
                                    MagicBarHub.openItem(primary)
                                },
                                onCollapse = { MagicBarHub.setExpanded(false) },
                            )
                        }
                    }
                }

                // Option A: Ultra-clean pure OLED black pill when idle (no dots).
                if (isIdle) {
                    Box(
                        modifier =
                            Modifier.fillMaxSize()
                                .pointerInput(Unit) {
                                    detectTapGestures(
                                        onTap = {
                                            uiScope.launch {
                                                idleTapScale.snapTo(0.94f)
                                                idleTapScale.animateTo(
                                                    1f,
                                                    spring(
                                                        dampingRatio = 0.58f,
                                                        stiffness = Spring.StiffnessMedium,
                                                    ),
                                                )
                                            }
                                        }
                                    )
                                }
                    )
                } else if (primary != null) {
                    // Active compact pill: SpaceBetween locks leading icon to LEFT edge and trailing
                    // indicator to RIGHT edge so both track island length 1:1.
                    AnimatedVisibility(
                        visible = !isExp,
                        enter = fadeIn(tween(140, delayMillis = 45)),
                        exit = fadeOut(tween(70)),
                    ) {
                        Box(
                            modifier =
                                Modifier.fillMaxSize()
                                    .pointerInput(primary.id) {
                                        detectTapGestures(
                                            onTap = { MagicBarHub.toggleExpanded() },
                                            onLongPress = { MagicBarHub.openItem(primary) },
                                        )
                                    }
                                    .pointerInput(primary.id) {
                                        var dragX = 0f
                                        detectHorizontalDragGestures(
                                            onDragEnd = {
                                                if (abs(dragX) > 42f) {
                                                    MagicBarHub.cycleNext(if (dragX < 0) 1 else -1)
                                                }
                                                dragX = 0f
                                            },
                                            onHorizontalDrag = { _, delta -> dragX += delta },
                                        )
                                    }
                                    .padding(horizontal = edgePadDp),
                            contentAlignment = Alignment.Center,
                        ) {
                            AnimatedContent(
                                targetState = primary,
                                contentKey = { it.compactVisualKey() },
                                transitionSpec = {
                                    fadeIn(tween(140)) togetherWith fadeOut(tween(110))
                                },
                                label = "islandCompactItem",
                            ) { item ->
                                Row(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Box(
                                        modifier =
                                            Modifier.wrapContentWidth()
                                                .onGloballyPositioned { c ->
                                                    if (c.size.width > 0) leadingWidthPx = c.size.width
                                                },
                                        contentAlignment = Alignment.CenterStart,
                                    ) {
                                        IslandLeadingVisual(item, assets[item.id]?.artwork)
                                    }
                                    Box(
                                        modifier =
                                            Modifier.wrapContentWidth()
                                                .onGloballyPositioned { c ->
                                                    if (c.size.width > 0) trailingWidthPx = c.size.width
                                                },
                                        contentAlignment = Alignment.CenterEnd,
                                    ) {
                                        IslandTrailingVisual(item)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Dual Split detached bubble sits strictly to the LEFT of the centered pill.
        if (islandVisible && !isIdle && !state.isExpanded && secondary != null) {
            val secColor = MagicPalette.colorFor(secondary.accent)
            val splitGapPx = with(density) { 6.dp.roundToPx() }
            val currentWidthPx = with(density) { islandWidthDp.roundToPx() }
            val splitOffsetX =
                centerOffsetX - (currentWidthPx / 2) - splitGapPx - (compactHeightPx / 2)
            Box(
                modifier =
                    Modifier.align(Alignment.TopCenter)
                        .offset { IntOffset(splitOffsetX, compactTopY) }
                        .size(compactHeightDp)
                        .graphicsLayer {
                            val p = absorbProgress.value
                            scaleX = 0.72f + 0.28f * p
                            scaleY = 0.72f + 0.28f * p
                            alpha = p.coerceIn(0f, 1f)
                        }
                        .clip(CircleShape)
                        .background(MagicPalette.IslandBlack)
                        .border(0.5.dp, MagicPalette.HairlineDark, CircleShape)
                        .clickable { MagicBarHub.cycleNext(1) }
                        .onGloballyPositioned { coords ->
                            val b = coords.boundsInWindow()
                            onSplitBounds(
                                Rect(
                                    b.left.toInt(),
                                    b.top.toInt(),
                                    b.right.toInt(),
                                    b.bottom.toInt(),
                                )
                            )
                        },
                contentAlignment = Alignment.Center,
            ) {
                if (secondary.category == MagicBarCategory.Timer && secondary.progress != null) {
                    MiniProgressRing(
                        secondary.progress,
                        secColor,
                        size = 16.dp,
                        strokeWidth = 2.dp,
                    )
                } else if (
                    secondary.category == MagicBarCategory.Charging && secondary.level != null
                ) {
                    AnimatedRing(
                        progress = secondary.level / 100f,
                        color = MagicPalette.Emerald,
                        size = 17.dp,
                        strokeWidth = 2.dp,
                    ) {
                        MagicCategoryIcon(MagicBarCategory.Charging, MagicPalette.Emerald, size = 9.dp)
                    }
                } else {
                    MagicCategoryIcon(
                        secondary.category,
                        secColor,
                        size = 14.dp,
                        privacyFlags = secondary.privacyFlags,
                    )
                }
            }
        } else {
            onSplitBounds(Rect())
        }
    }
}

@Composable
private fun IslandLeadingVisual(item: MagicBarItem, artwork: android.graphics.Bitmap?) {
    val accent = MagicPalette.colorFor(item.accent)
    val timer = rememberChronometerText(item)
    when {
        // Screen Recording: chronometer time on the LEFT, REC dot on the RIGHT.
        item.category == MagicBarCategory.ScreenRecord ->
            BasicText(
                text = if (item.isChronometer) timer else item.compactText.ifEmpty { "00:00" },
                style =
                    TextStyle(
                        color = MagicPalette.Red,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum",
                    ),
                maxLines = 1,
            )
        artwork != null && item.category == MagicBarCategory.Media -> {
            val imageBitmap = remember(artwork) { artwork.asImageBitmap() }
            Image(
                bitmap = imageBitmap,
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(18.dp).clip(RoundedCornerShape(5.dp)),
            )
        }
        item.category == MagicBarCategory.Charging && item.level != null ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                AnimatedRing(
                    progress = item.level / 100f,
                    color = MagicPalette.Emerald,
                    size = 17.dp,
                    strokeWidth = 2.dp,
                ) {
                    MagicCategoryIcon(MagicBarCategory.Charging, MagicPalette.Emerald, size = 9.dp)
                }
                if (item.wattageText.isNotEmpty()) {
                    BasicText(
                        text = item.wattageText,
                        style =
                            TextStyle(
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                fontFeatureSettings = "tnum",
                            ),
                        maxLines = 1,
                    )
                }
            }
        else ->
            MagicCategoryIcon(
                item.category,
                accent,
                size = 15.dp,
                privacyFlags = item.privacyFlags,
            )
    }
}

@Composable
private fun IslandTrailingVisual(item: MagicBarItem) {
    val accent = MagicPalette.colorFor(item.accent)
    val timer = rememberChronometerText(item)
    val maxTextWidth =
        when (item.category) {
            MagicBarCategory.Hotspot -> 120.dp
            MagicBarCategory.Charging -> 60.dp
            else -> 72.dp
        }
    when {
        // Screen Recording: REC pulsing dot on the RIGHT.
        item.category == MagicBarCategory.ScreenRecord ->
            PulsingDot(MagicPalette.Red, size = 8.dp)
        item.category == MagicBarCategory.Charging && item.level != null -> {
            val pctText =
                item.decimalPercentText.ifEmpty { "${rememberCountUp(item.level, durationMs = 750)}%" }
            BasicText(
                text = pctText,
                style =
                    TextStyle(
                        color = MagicPalette.Emerald,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum",
                    ),
                maxLines = 1,
                modifier = Modifier.widthIn(max = maxTextWidth),
            )
        }
        item.category == MagicBarCategory.Media ->
            MagicWaveform(
                active = item.isPlaying,
                accent = item.accent,
                barCount = 4,
                barWidth = 2.dp,
                maxHeight = 13.dp,
            )
        item.isChronometer ->
            BasicText(
                text = timer,
                style =
                    TextStyle(
                        color = accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum",
                    ),
                maxLines = 1,
            )
        item.badgeText.isNotEmpty() ->
            BasicText(
                text = item.badgeText,
                style = TextStyle(color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Medium),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = maxTextWidth),
            )
        item.compactText.isNotEmpty() ->
            BasicText(
                text = item.compactText,
                style =
                    TextStyle(
                        color = Color.White,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = maxTextWidth),
            )
        else -> PulsingDot(accent, size = 7.dp)
    }
}
