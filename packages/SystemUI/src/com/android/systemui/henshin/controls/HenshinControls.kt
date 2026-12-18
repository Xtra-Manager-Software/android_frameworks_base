/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.controls

import android.content.Context
import android.service.quicksettings.Tile
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.compose.animation.Expandable
import com.android.compose.animation.rememberExpandableController
import com.android.compose.ui.graphics.painter.rememberDrawablePainter
import com.android.systemui.animation.Expandable
import com.android.systemui.brightness.domain.model.GammaBrightness
import com.android.systemui.brightness.ui.viewmodel.BrightnessSliderViewModel
import com.android.systemui.brightness.ui.viewmodel.Drag
import com.android.systemui.common.shared.model.Icon
import com.android.systemui.common.ui.compose.Icon
import com.android.systemui.henshin.glass.HenshinScreen
import com.android.systemui.henshin.glass.rememberHenshinScreen
import com.android.systemui.henshin.volume.HenshinGlass
import com.android.systemui.henshin.volume.HenshinLevel
import com.android.systemui.henshin.volume.HenshinLevelTarget
import com.android.systemui.henshin.volume.HenshinTrack
import com.android.systemui.henshin.volume.Track
import com.android.systemui.henshin.volume.rememberHenshinTrack
import com.android.systemui.henshin.volume.trackSemantics
import com.android.systemui.lifecycle.rememberViewModel
import com.android.systemui.media.remedia.shared.model.MediaSessionState
import com.android.systemui.media.remedia.ui.viewmodel.MediaCardViewModel
import com.android.systemui.media.remedia.ui.viewmodel.MediaCarouselVisibility
import com.android.systemui.media.remedia.ui.viewmodel.MediaSecondaryActionViewModel
import com.android.systemui.qs.panels.ui.compose.TileListener
import com.android.systemui.qs.panels.ui.compose.infinitegrid.SmallTileContent
import com.android.systemui.qs.panels.ui.viewmodel.IconProvider
import com.android.systemui.qs.panels.ui.viewmodel.TileUiState
import com.android.systemui.qs.panels.ui.viewmodel.TileViewModel
import com.android.systemui.qs.panels.ui.viewmodel.toIconProvider
import com.android.systemui.qs.panels.ui.viewmodel.toUiState
import com.android.systemui.qs.tileimpl.QSTileImpl
import com.android.systemui.res.R
import com.android.systemui.shade.ui.composable.OverlayShade
import com.android.systemui.volume.panel.component.volume.slider.ui.viewmodel.AudioStreamSliderViewModel
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

internal val GAP = 16.dp
/** From the edge of the screen to the blocks, of which four are as wide as high this way. */
val HENSHIN_SIDE = 32.dp
/** Between a button and its name. */
internal val NAME_TOP = 4.dp
private val NIGHT_EDGE = Highlight(width = 1.dp, alpha = .8f)
private val DAY_EDGE = Highlight(width = 1.dp)
private val DAY_SHADOW = Shadow(radius = 14.dp, color = Color(0xFF0B1220).copy(alpha = .10f))
private val SUN_BRIGHT = Color(0xFFFFC65C)
private val SUN_DEEP = Color(0xFFE98A1F)

/** The colors of a panel of HenshinOS, whose blocks are of glass if the screen can be blurred. */
@Composable
fun rememberPanelGlass(
    repository: HenshinControlsRepository,
    isBlurred: Boolean,
    /** Each time a panel opens, it needs a new picture of what is behind it. */
    isOpen: Boolean = true,
): HenshinGlass {
    val intensity by repository.glassIntensity.collectAsStateWithLifecycle()
    val roundness by repository.corner.collectAsStateWithLifecycle()
    val isHenshin by repository.isHenshin.collectAsStateWithLifecycle()
    val isSolid = isPanelSolid(repository, isBlurred)
    val isNight = isSystemInDarkTheme()
    val screen =
        rememberHenshinScreen(
            repository.screenCapture,
            isWanted = isHenshin && !isSolid && isOpen,
            HenshinGlass.frost(intensity),
        )
    return remember(intensity, isNight, isBlurred, screen, roundness, isSolid) {
        val corner = HenshinGlass.corner(roundness)
        HenshinGlass.of(isNight, isBlurred, intensity, screen, corner, isSolid)
    }
}

/** Glass needs a blur, which Android takes away to save power. Until then it is solid too. */
@Composable
private fun isPanelSolid(repository: HenshinControlsRepository, isBlurred: Boolean): Boolean {
    val isSolid by repository.isSolid.collectAsStateWithLifecycle()
    return isSolid || !isBlurred
}

/** Whether the shade over the screen is drawn, which solid panels need without a blur too. */
@Composable
fun hasHenshinScrim(repository: HenshinControlsRepository, isBlurred: Boolean): Boolean {
    val isHenshin by repository.isHenshin.collectAsStateWithLifecycle()
    return isBlurred || isHenshin
}

/**
 * The sheet of both panels, which slide past each other. Those of HenshinOS have none, so that the
 * screen is seen through the glass.
 */
@Composable
fun henshinPanelColor(repository: HenshinControlsRepository, isBlurred: Boolean): Color {
    val isHenshin by repository.isHenshin.collectAsStateWithLifecycle()
    return if (isHenshin) Color.Transparent else OverlayShade.Colors.panelBackground(isBlurred)
}

/** The shade over the whole screen while a panel is open. */
@Composable
fun henshinScrimColor(repository: HenshinControlsRepository, isBlurred: Boolean): Color {
    val isHenshin by repository.isHenshin.collectAsStateWithLifecycle()
    val intensity by repository.glassIntensity.collectAsStateWithLifecycle()
    val isSolid = isPanelSolid(repository, isBlurred)
    return if (isHenshin) HenshinGlass.veil(isSystemInDarkTheme(), intensity, isSolid)
    else OverlayShade.Colors.ScrimBackground
}

/** The ground of one block. */
internal fun Modifier.block(glass: HenshinGlass, color: () -> Color = { glass.block }): Modifier =
    if (glass.screen != null) glassBlock(glass, glass.screen, color) else plainBlock(glass, color)

private fun Modifier.glassBlock(glass: HenshinGlass, screen: HenshinScreen, color: () -> Color) =
    drawBackdrop(
        backdrop = screen,
        shape = { glass.shape },
        effects = { lens(16.dp.toPx(), 32.dp.toPx()) },
        highlight = { if (glass.isNight) NIGHT_EDGE else DAY_EDGE },
        shadow = { if (glass.isNight) null else DAY_SHADOW },
        onDrawSurface = { drawRect(color()) },
    )

private fun Modifier.plainBlock(glass: HenshinGlass, color: () -> Color) =
    drawWithContent {
            val radius = CornerRadius(glass.corner.toPx())
            val line = 1.dp.toPx()
            drawRoundRect(color(), cornerRadius = radius)
            // The edge is above the content, as some blocks have a ground of their own.
            drawContent()
            drawRoundRect(
                Brush.verticalGradient(listOf(glass.blockRim, Color.Transparent)),
                topLeft = Offset(line / 2, line / 2),
                size = Size(size.width - line, size.height - line),
                cornerRadius = radius,
                style = Stroke(line),
            )
        }
        .clip(glass.shape)

@Composable
fun HenshinControls(
    viewModel: HenshinControlsViewModel,
    glass: HenshinGlass,
    side: Dp,
    isListening: () -> Boolean,
    modifier: Modifier = Modifier,
    expansion: ExpandedBlockController,
    isWide: Boolean = false,
    pull: () -> Float = { 1f },
    hasOnlyTiles: Boolean = false,
) {
    val all = viewModel.layout
    val layout = remember(all, hasOnlyTiles) { if (hasOnlyTiles) all.onlyTiles() else all }
    val hasLinks = layout[ControlsLayout.LINKS] != null
    val shown =
        layout.blocks.mapNotNull { viewModel.tile(it.id) } +
            if (hasLinks) viewModel.links else emptyList()
    TileListener(shown, isListening)
    ControlPages(
        viewModel,
        layout,
        glass,
        side,
        modifier.expandedFade(expansion).then(
            // The card is all there is to read while it is open.
            if (expansion.state != ExpandedBlockState.Closed) {
                Modifier.semantics { hideFromAccessibility() }
            } else Modifier
        ),
        isWide,
        pull = pull,
        expansion = expansion,
    ) { block, _ ->
        val expandedId = "grid:${block.id}"
        val focusRequester = remember(expandedId) { FocusRequester() }
        // Focus goes back to the block when its card is closed.
        DisposableEffect(expandedId, expansion) {
            expansion.setFocusRestoreAction(expandedId) { focusRequester.requestFocus() }
            onDispose { expansion.setFocusRestoreAction(expandedId, null) }
        }
        Box(Modifier.fillMaxSize().focusRequester(focusRequester)) {
            ControlContent(viewModel, block, glass, expansion)
        }
    }
}

/** What a block shows, also while it is edited. */
@Composable
internal fun ControlContent(
    viewModel: HenshinControlsViewModel,
    block: ControlBlock,
    glass: HenshinGlass,
    expansion: ExpandedBlockController? = null,
) {
    val expand = expansion?.let { { id: String -> it.open(id) } }
    when (block.id) {
        ControlsLayout.BRIGHTNESS ->
            BrightnessBlock(
                viewModel.brightness,
                block.size,
                glass,
                onLongPress = expand?.let { { it("grid:${block.id}") } },
            )
        ControlsLayout.VOLUME ->
            VolumeBlock(
                viewModel.volume,
                block.size,
                glass,
                onLongPress = expand?.let { { it("grid:${block.id}") } },
            )
        ControlsLayout.LINKS ->
            LinksBlock(
                viewModel.links,
                block.size,
                glass,
                setOfNotNull(viewModel.wifi?.spec?.spec, viewModel.bluetooth?.spec?.spec),
                expansion,
            )
        ControlsLayout.MEDIA ->
            MediaBlock(
                viewModel,
                block.size,
                glass,
                onLongPress = expand?.let { { it("grid:${block.id}") } },
            )
        else ->
            viewModel.tile(block.id)?.let { tile ->
                val isLink =
                    block.id == viewModel.wifi?.spec?.spec ||
                        block.id == viewModel.bluetooth?.spec?.spec
                val open = if (isLink) expand?.let { { it("grid:${block.id}") } } else null
                TileBlock(tile, block.size, glass, open, open)
            }
    }
}

// Sliders

@Composable
internal fun BrightnessBlock(
    viewModel: BrightnessSliderViewModel,
    size: ControlSize,
    glass: HenshinGlass,
    onLongPress: (() -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val target =
        remember(viewModel) {
            object : HenshinLevelTarget {
                override fun onStart() = viewModel.emitBrightnessTouchForFalsing()

                override fun onChange(value: Float) {
                    val brightness = GammaBrightness(value.roundToInt())
                    scope.launch { viewModel.onDrag(Drag.Dragging(brightness)) }
                }

                override fun onFinish(value: Float) {
                    val brightness = GammaBrightness(value.roundToInt())
                    scope.launch { viewModel.onDrag(Drag.Stopped(brightness)) }
                }
            }
        }
    val range = viewModel.minBrightness.value.toFloat()..viewModel.maxBrightness.value.toFloat()
    val now = viewModel.currentBrightness.value.toFloat()
    val part = (now - range.start) / (range.endInclusive - range.start) * 100
    val icon = BrightnessSliderViewModel.getIconForPercentage(part.coerceIn(0f, 100f))
    val level =
        if (now < 0) null
        else
            HenshinLevel(
                now,
                range,
                false,
                stringResource(R.string.accessibility_brightness),
                Icon.Resource(
                    if (viewModel.autoMode) R.drawable.ic_qs_brightness_auto_on else icon,
                    null,
                ),
            )
    val track =
        rememberHenshinTrack(target, level, target, viewModel.hapticsViewModelFactory, stretch())
    SliderBlock(
        track,
        size,
        glass,
        SUN_BRIGHT,
        SUN_DEEP,
        viewModel::onIconClick,
        onLongPress,
    )
}

@Composable
internal fun VolumeBlock(
    viewModel: AudioStreamSliderViewModel,
    size: ControlSize,
    glass: HenshinGlass,
    onLongPress: (() -> Unit)? = null,
) {
    val state by viewModel.slider.collectAsStateWithLifecycle()
    val target =
        remember(viewModel) {
            object : HenshinLevelTarget {
                override fun onChange(value: Float) =
                    viewModel.onValueChanged(viewModel.slider.value, value)

                override fun onFinish(value: Float) = viewModel.onValueChangeFinished()
            }
        }
    val level =
        state.icon?.let {
            HenshinLevel(state.value, state.valueRange, !state.isEnabled, state.label, it)
        }
    val track =
        rememberHenshinTrack(
            target,
            level,
            target,
            viewModel.getSliderHapticsViewModelFactory(),
            stretch(),
        )
    SliderBlock(
        track,
        size,
        glass,
        glass.bright,
        glass.deep,
        { viewModel.toggleMuted(viewModel.slider.value) },
        onLongPress,
    )
}

@Composable private fun stretch() = with(LocalDensity.current) { 10.dp.toPx() }

/** A capsule. Along it the finger changes the level, across it the panels move as elsewhere. */
@Composable
private fun SliderBlock(
    track: HenshinTrack,
    size: ControlSize,
    glass: HenshinGlass,
    bright: Color,
    deep: Color,
    onIconTap: () -> Unit,
    onLongPress: (() -> Unit)? = null,
) {
    val isLying = size.width > size.height
    val haptics = LocalHapticFeedback.current
    val detailsLabel = onLongPress?.let { stringResource(R.string.henshin_show_details) }
    // A new lambda in each composition must not end a gesture that is under way.
    val currentOnLongPress by rememberUpdatedState(onLongPress)
    val hasLongPress = onLongPress != null
    Track(
        track,
        glass,
        icon = 1f,
        Modifier.fillMaxSize()
            .graphicsLayer {
                val length = if (isLying) this.size.width else this.size.height
                val pull = abs(track.stretch) / length.coerceAtLeast(1f)
                if (isLying) {
                    scaleX = 1f + pull
                    scaleY = 1f - pull * .6f
                } else {
                    scaleY = 1f + pull
                    scaleX = 1f - pull * .6f
                }
            }
            .block(glass)
            .then(if (isLying) Modifier.systemGestureExclusion() else Modifier)
            .trackSemantics(track)
            .then(
                if (onLongPress != null)
                    Modifier.semantics {
                        onLongClick(detailsLabel) {
                            onLongPress()
                            true
                        }
                    }
                else Modifier
            )
            .pointerInput(track, isLying, hasLongPress) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    var from: Float? = null
                    var isLongPressed = false
                    var time = down.uptimeMillis
                    try {
                        while (true) {
                            val left =
                                down.uptimeMillis +
                                    viewConfiguration.longPressTimeoutMillis -
                                    time
                            val isWaiting = hasLongPress && from == null && !isLongPressed
                            val event =
                                if (isWaiting)
                                    withTimeoutOrNull(left.coerceAtLeast(1)) {
                                        awaitPointerEvent()
                                    }
                                else awaitPointerEvent()
                            if (event == null) {
                                isLongPressed = true
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                currentOnLongPress?.invoke()
                                continue
                            }
                            val finger =
                                event.changes.firstOrNull { it.id == down.id } ?: break
                            time = finger.uptimeMillis
                            val way = finger.position - down.position
                            val along = if (isLying) way.x else -way.y
                            val across = if (isLying) way.y else way.x
                            val length = if (isLying) this.size.width else this.size.height
                            if (!finger.pressed) {
                                if (!isLongPressed && from == null && !finger.isConsumed) {
                                    val start =
                                        if (isLying) down.position.x
                                        else this.size.height - down.position.y
                                    if (start < 48.dp.toPx()) onIconTap()
                                    else track.moveTo(start / length)
                                }
                                break
                            }
                            // A long press holds the slider still until the finger is lifted.
                            if (isLongPressed) {
                                finger.consume()
                                continue
                            }
                            if (from == null) {
                                // Another gesture took it.
                                if (finger.isConsumed) break
                                if (abs(across) > viewConfiguration.touchSlop) break
                                if (abs(along) > viewConfiguration.touchSlop * .7f) {
                                    from = along
                                    track.hold()
                                }
                            }
                            from?.let {
                                track.drag((along - it) / length)
                                finger.consume()
                            }
                        }
                    } finally {
                        track.release()
                    }
                }
            },
        isLying = isLying,
        bright = bright,
        deep = deep,
    )
}

// Tiles

@Composable
internal fun rememberTileState(tile: TileViewModel): Pair<TileUiState, IconProvider> {
    val resources = LocalResources.current
    val state by
        produceState(
            tile.currentState.toUiState(resources) to tile.currentState.toIconProvider(),
            tile,
            resources,
        ) {
            tile.state.collect { value = it.toUiState(resources) to it.toIconProvider() }
        }
    return state
}

private fun Context.load(icon: IconProvider): Icon =
    icon.icon?.let {
        if (it is QSTileImpl.ResourceIcon) Icon.Resource(it.resId, null)
        else Icon.Loaded(it.getDrawable(this), null)
    } ?: Icon.Resource(R.drawable.ic_error_outline, null)

private val TileUiState.isOn
    get() = visualState == Tile.STATE_ACTIVE

internal val TileUiState.isOff
    get() = visualState == Tile.STATE_UNAVAILABLE

@Composable
private fun ink(state: TileUiState, isFilled: Boolean, glass: HenshinGlass): Color =
    when {
        state.isOff -> glass.ink.copy(alpha = .38f)
        isFilled -> Color.White
        else -> glass.ink
    }

/** What can be tapped of a tile. It grows into the dialog or the app, which it opens. */
@Composable
private fun TileButton(
    tile: TileViewModel,
    state: TileUiState,
    isSmall: Boolean,
    color: () -> Color,
    corner: Dp,
    modifier: Modifier,
    onLongPress: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val expandable = remember { Expandable(mutableSetOf()) }
    val detailsLabel = onLongPress?.let { stringResource(R.string.henshin_show_details) }
    Expandable(
        expandable = expandable,
        controller =
            rememberExpandableController(color = color, shape = RoundedCornerShape(corner)),
        modifier = modifier,
        useModifierBasedImplementation = true,
        defaultMinSize = false,
    ) { source ->
        // Small tiles with two functions switch with a tap and show more with a long one.
        val isSwitch = isSmall && state.handlesToggleClick
        Box(
            Modifier.fillMaxSize()
                .combinedClickable(
                    enabled = true,
                    onClick = {
                        if (!state.handlesMainClick) return@combinedClickable
                        haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                        if (isSwitch) tile.toggleClick() else tile.mainClick(source)
                    },
                    onLongClickLabel = detailsLabel,
                    onLongClick = {
                        if (onLongPress != null) {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onLongPress()
                        } else if (isSwitch && state.handlesMainClick) tile.mainClick(source)
                        else if (state.handlesSettingsClick) tile.settingsClick(source)
                    },
                )
                .semantics {
                    val voice = state.accessibilityUiState
                    contentDescription = voice.contentDescription
                    stateDescription = voice.stateDescription
                    role = if (isSwitch) Role.Switch else voice.accessibilityRole
                    voice.toggleableState?.let { toggleableState = it }
                },
            content = content,
        )
    }
}

@Composable
internal fun TileBlock(
    tile: TileViewModel,
    size: ControlSize,
    glass: HenshinGlass,
    onNameClick: (() -> Unit)? = null,
    onLongPress: (() -> Unit)? = null,
) {
    val (state, icon) = rememberTileState(tile)
    val isWide = size.width > ControlsLayout.CELL
    // A wide tile with two functions shows its state on the icon only.
    val isFilled = state.isOn && !(isWide && state.handlesToggleClick)
    val ground by animateColorAsState(if (isFilled) glass.accent else glass.block, label = "ground")
    if (size.height > ControlsLayout.CELL) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            TileButton(
                tile,
                state,
                isSmall = true,
                color = { ground },
                corner = glass.corner,
                Modifier.fillMaxWidth().aspectRatio(1f).block(glass) { ground },
                onLongPress,
            ) {
                SmallTileContent(
                    iconProvider = { load(icon) },
                    color = ink(state, isFilled, glass),
                    modifier = Modifier.align(Alignment.Center),
                    size = { 27.dp },
                )
            }
            TileName(state.label, if (state.isOff) glass.soft else glass.ink)
        }
        return
    }
    TileButton(
        tile,
        state,
        isSmall = !isWide,
        color = { ground },
        corner = glass.corner,
        Modifier.fillMaxSize().block(glass) { ground },
        onLongPress,
    ) {
        if (isWide) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxSize().padding(start = 14.dp, end = 12.dp),
            ) {
                TileDot(tile, state, icon, glass, 44.dp, isFilled)
                Spacer(Modifier.width(11.dp))
                TileText(
                    state,
                    ink(state, isFilled, glass),
                    Modifier.weight(1f),
                    onNameClick,
                )
            }
        } else {
            SmallTileContent(
                iconProvider = { load(icon) },
                color = ink(state, isFilled, glass),
                modifier = Modifier.align(Alignment.Center),
                size = { 27.dp },
            )
        }
    }
}

/** Huge text has one line. */
@Composable internal fun nameLines() = if (LocalDensity.current.fontScale > 1.35f) 1 else 2

@Composable internal fun nameStyle() = lineStyle(11.sp, FontWeight.Medium, TextAlign.Center)

/** A name may use a part of the gaps beside its button. */
internal fun Density.nameWidth(button: Int): Int = button + (GAP * .75f).roundToPx()

/** The name below a button. */
@Composable
internal fun TileName(name: String, color: Color) {
    Line(
        name,
        color,
        11.sp,
        FontWeight.Medium,
        Modifier.padding(top = NAME_TOP)
            .layout { measurable, constraints ->
                val width = nameWidth(constraints.maxWidth)
                val placeable = measurable.measure(Constraints(maxWidth = width))
                layout(constraints.maxWidth, placeable.height) {
                    placeable.place((constraints.maxWidth - placeable.width) / 2, 0)
                }
            }
            .clearAndSetSemantics {},
        nameLines(),
        TextAlign.Center,
    )
}

/** The icon of a tile in a circle, which can be tapped by itself if the tile has two functions. */
@Composable
private fun TileDot(
    tile: TileViewModel,
    state: TileUiState,
    icon: IconProvider,
    glass: HenshinGlass,
    size: Dp,
    isOnAccent: Boolean,
) {
    val haptics = LocalHapticFeedback.current
    val ground by
        animateColorAsState(
            when {
                isOnAccent -> Color.White.copy(alpha = .20f)
                state.isOn -> glass.accent
                else -> glass.well
            },
            label = "dot",
        )
    val isButton = state.handlesToggleClick && state.handlesMainClick
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier.size(size)
                .clip(glass.shapeOf(size))
                .drawBehind { drawRect(ground) }
                .then(
                    if (isButton)
                        Modifier.clickable(role = Role.Switch) {
                                haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                                tile.toggleClick()
                            }
                            .semantics { contentDescription = state.label }
                    else Modifier
                ),
    ) {
        SmallTileContent(
            iconProvider = { load(icon) },
            color = ink(state, state.isOn, glass),
            size = { size * .52f },
        )
    }
}

@Composable
private fun TileText(
    state: TileUiState,
    color: Color,
    modifier: Modifier,
    onClick: (() -> Unit)? = null,
) {
    val nameModifier =
        if (onClick == null) modifier.clearAndSetSemantics {}
        else
            modifier
                .clickable(
                    onClickLabel = stringResource(R.string.henshin_show_details),
                    role = Role.Button,
                    onClick = onClick,
                )
                .semantics { contentDescription = state.label }
    Column(nameModifier) {
        Line(state.label, color, 14.sp, FontWeight.SemiBold)
        if (state.secondaryLabel.isNotBlank())
            Line(state.secondaryLabel, color.copy(alpha = color.alpha * .72f), 12.sp)
    }
}

@Composable
private fun lineStyle(size: TextUnit, weight: FontWeight, align: TextAlign): TextStyle =
    MaterialTheme.typography.labelLarge.copy(
        fontSize = size,
        lineHeight = size * if (align == TextAlign.Center) 1.15f else 1.25f,
        fontWeight = weight,
        textAlign = align,
    )

@Composable
internal fun Line(
    text: String,
    color: Color,
    size: TextUnit,
    weight: FontWeight = FontWeight.Normal,
    modifier: Modifier = Modifier,
    lines: Int = 1,
    align: TextAlign = TextAlign.Unspecified,
) {
    BasicText(
        text,
        modifier,
        style = lineStyle(size, weight, align),
        color = { color },
        maxLines = lines,
        overflow = TextOverflow.Ellipsis,
    )
}

/** The connections. As many as there is room for have their name, the others are circles. */
@Composable
private fun LinksBlock(
    links: List<TileViewModel>,
    size: ControlSize,
    glass: HenshinGlass,
    expandable: Set<String>,
    expansion: ExpandedBlockController?,
) {
    // Wi-Fi and Bluetooth open their card from the name and with a long press.
    val open: (TileViewModel) -> String? = { tile ->
        tile.spec.spec.takeIf { expansion != null && it in expandable }?.let { "grid:links:$it" }
    }
    val cells = size.width / ControlsLayout.CELL
    if (size.height <= ControlsLayout.CELL) {
        val dots = links.take(if (cells >= 3) 5 else size.width / 2)
        Row(
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxSize().block(glass).padding(horizontal = 6.dp),
        ) {
            for (tile in dots) key(tile.spec) {
                LinkDot(tile, glass, if (cells > 3) 50.dp else 42.dp, expansion, open(tile))
            }
        }
        return
    }
    val lines = size.height / ControlsLayout.CELL + 1
    if (cells > 3) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize().block(glass).padding(10.dp),
        ) {
            for (part in links.chunked(lines)) {
                Column(
                    verticalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                ) {
                    for (tile in part) key(tile.spec) {
                        LinkLine(tile, glass, expansion, open(tile))
                    }
                    repeat(lines - part.size) { Spacer(Modifier.height(42.dp)) }
                }
            }
        }
        return
    }
    Column(
        verticalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxSize().block(glass).padding(10.dp),
    ) {
        for (tile in links.take(lines - 1)) key(tile.spec) {
            LinkLine(tile, glass, expansion, open(tile))
        }
        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            for (tile in links.drop(lines - 1)) key(tile.spec) {
                LinkDot(tile, glass, 42.dp, expansion, open(tile))
            }
        }
    }
}

/**
 * Makes the element the place where the card of [blockId] grows out of, and the one that has the
 * focus again when the card is closed. Nothing happens without a card to open.
 */
@Composable
internal fun Modifier.expandedSource(
    expansion: ExpandedBlockController?,
    blockId: String?,
): Modifier {
    if (expansion == null || blockId == null) return this
    val focusRequester = remember(blockId) { FocusRequester() }
    DisposableEffect(expansion, blockId) {
        expansion.setFocusRestoreAction(blockId) { focusRequester.requestFocus() }
        onDispose { expansion.setSourceCoordinates(blockId, null) }
    }
    return onGloballyPositioned { expansion.setSourceCoordinates(blockId, it) }
        .focusRequester(focusRequester)
}

@Composable
private fun LinkLine(
    tile: TileViewModel,
    glass: HenshinGlass,
    expansion: ExpandedBlockController?,
    blockId: String?,
) {
    val (state, icon) = rememberTileState(tile)
    val open = blockId?.let { id -> expansion?.let { { it.open(id) } } }
    TileButton(
        tile,
        state,
        isSmall = false,
        color = { Color.Transparent },
        corner = glass.cornerOf(42.dp),
        Modifier.fillMaxWidth()
            .height(42.dp)
            .expandedSource(expansion, blockId)
            .clip(glass.shapeOf(42.dp)),
        open,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxSize()) {
            TileDot(tile, state, icon, glass, 42.dp, isOnAccent = false)
            Spacer(Modifier.width(9.dp))
            TileText(state, ink(state, false, glass), Modifier.weight(1f), open)
        }
    }
}

@Composable
private fun LinkDot(
    tile: TileViewModel,
    glass: HenshinGlass,
    size: Dp,
    expansion: ExpandedBlockController?,
    blockId: String?,
) {
    val (state, icon) = rememberTileState(tile)
    val ground by animateColorAsState(if (state.isOn) glass.accent else glass.well, label = "dot")
    val open = blockId?.let { id -> expansion?.let { { it.open(id) } } }
    TileButton(
        tile,
        state,
        isSmall = true,
        color = { ground },
        corner = glass.cornerOf(size),
        Modifier.size(size)
            .expandedSource(expansion, blockId)
            .clip(glass.shapeOf(size))
            .drawBehind { drawRect(ground) },
        open,
    ) {
        SmallTileContent(
            iconProvider = { load(icon) },
            color = ink(state, state.isOn, glass),
            modifier = Modifier.align(Alignment.Center),
            size = { size * .52f },
        )
    }
}

// Media

@Composable
private fun MediaBlock(
    viewModel: HenshinControlsViewModel,
    size: ControlSize,
    glass: HenshinGlass,
    onLongPress: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val detailsLabel = onLongPress?.let { stringResource(R.string.henshin_show_details) }
    val isLow = size.height <= ControlsLayout.CELL
    val media =
        rememberViewModel("HenshinControls#media") {
            viewModel.mediaFactory.create(context, MediaCarouselVisibility.WhenNotEmpty)
        }
    val card = if (media.isCarouselVisible) media.cards.getOrNull(media.currentIndex) else null
    if (card == null && !isLow && size.width <= 2 * ControlsLayout.CELL) {
        Column(
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxSize().block(glass).padding(16.dp),
        ) {
            Cover(null, glass, 50.dp)
            Line(stringResource(R.string.henshin_media_idle), glass.soft, 14.sp, lines = 2)
        }
        return
    }
    if (card == null) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxSize().block(glass).padding(horizontal = 14.dp),
        ) {
            Cover(null, glass, 46.dp)
            Spacer(Modifier.width(12.dp))
            Line(stringResource(R.string.henshin_media_idle), glass.soft, 14.sp, lines = 2)
        }
        return
    }
    val open = remember { Expandable(mutableSetOf()) }
    Expandable(
        expandable = open,
        controller = rememberExpandableController(color = { glass.block }, shape = glass.shape),
        modifier = Modifier.fillMaxSize().block(glass),
        useModifierBasedImplementation = true,
        defaultMinSize = false,
    ) { source ->
        Box(
            Modifier.fillMaxSize()
                // Only a player opens its card: without one there is nothing more to show. A tap
                // opens it as well, and the app is opened from the card.
                .combinedClickable(
                    onClickLabel = detailsLabel,
                    onLongClickLabel = detailsLabel,
                    onLongClick =
                        onLongPress?.let {
                            {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                it()
                            }
                        },
                    onClick = { onLongPress?.invoke() ?: card.onClick(source) },
                )
                .semantics { contentDescription = card.contentDescription }
        ) {
            if (isLow) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxSize().padding(start = 14.dp, end = 8.dp),
                ) {
                    Cover(card.background, glass, 46.dp)
                    Spacer(Modifier.width(12.dp))
                    MediaText(card, glass, Modifier.weight(1f))
                    // In a narrow one the name needs the room.
                    MediaButtons(card, glass, 40.dp, Arrangement.End, isFull = size.width >= 10)
                }
            } else {
                val isBroad = size.width > 2 * ControlsLayout.CELL
                Column(
                    verticalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxSize().padding(14.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val isTall = size.height >= 3 * ControlsLayout.CELL
                        Cover(card.background, glass, if (isTall) 96.dp else 44.dp)
                        if (isBroad) {
                            Spacer(Modifier.width(12.dp))
                            MediaText(card, glass, Modifier.weight(1f))
                        }
                    }
                    if (!isBroad) MediaText(card, glass, Modifier.fillMaxWidth())
                    MediaButtons(
                        card,
                        glass,
                        42.dp,
                        Arrangement.SpaceEvenly,
                        Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
internal fun Cover(art: Icon?, glass: HenshinGlass, size: Dp) {
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier.size(size)
                .clip(RoundedCornerShape(minOf(size * .28f, glass.corner * .5f)))
                .background(glass.well),
    ) {
        if (art is Icon.Loaded)
            Image(
                rememberDrawablePainter(art.drawable),
                null,
                Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        else
            androidx.compose.material3.Icon(
                painterResource(R.drawable.ic_music_note),
                null,
                Modifier.size(size * .48f),
                glass.soft,
            )
    }
}

@Composable
internal fun MediaText(card: MediaCardViewModel, glass: HenshinGlass, modifier: Modifier) {
    Column(modifier.clearAndSetSemantics {}) {
        Line(card.title, glass.ink, 14.sp, FontWeight.SemiBold)
        Line(card.subtitle, glass.soft, 12.sp)
    }
}

@Composable
internal fun MediaButtons(
    card: MediaCardViewModel,
    glass: HenshinGlass,
    size: Dp,
    arrangement: Arrangement.Horizontal,
    modifier: Modifier = Modifier,
    isFull: Boolean = true,
) {
    Row(
        horizontalArrangement = arrangement,
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier,
    ) {
        if (isFull) MediaButton(card.navigation.left, glass, size)
        val play = card.playPauseAction
        if (play != null) {
            Box(
                contentAlignment = Alignment.Center,
                modifier =
                    Modifier.size(size).clip(CircleShape).clickable(
                        enabled = play.onClick != null,
                        role = Role.Button,
                    ) {
                        play.onClick?.invoke()
                    },
            ) {
                val icon = play.icon
                if (icon != null) Icon(rememberOwn(icon), Modifier.size(size * .68f), glass.ink)
                else
                    androidx.compose.material3.Icon(
                        painterResource(
                            if (play.state == MediaSessionState.Paused)
                                R.drawable.ic_media_play_button
                            else R.drawable.ic_media_pause_button
                        ),
                        null,
                        Modifier.size(size * .68f),
                        glass.ink,
                    )
            }
        }
        if (isFull) MediaButton(card.navigation.right, glass, size)
    }
}

@Composable
internal fun MediaButton(action: MediaSecondaryActionViewModel, glass: HenshinGlass, size: Dp) {
    if (action !is MediaSecondaryActionViewModel.Action) {
        Spacer(Modifier.size(size))
        return
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier.size(size).clip(CircleShape).clickable(
                enabled = action.onClick != null,
                role = Role.Button,
            ) {
                action.onClick?.invoke()
            },
    ) {
        Icon(rememberOwn(action.icon), Modifier.size(size * .56f), glass.ink)
    }
}

/**
 * The player of the lock screen draws the same picture in a color of its own. Whichever is last
 * would give it to both.
 */
@Composable
private fun rememberOwn(icon: Icon): Icon =
    remember(icon) {
        val loaded = icon as? Icon.Loaded ?: return@remember icon
        val own = loaded.drawable.constantState?.newDrawable()?.mutate()
        if (own == null) icon else loaded.copy(drawable = own)
    }
