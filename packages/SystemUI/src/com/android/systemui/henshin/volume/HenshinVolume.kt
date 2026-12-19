/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.volume

import android.media.AudioManager
import android.view.accessibility.AccessibilityManager
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.settingslib.volume.shared.model.RingerMode
import com.android.systemui.common.ui.compose.Icon as LoadedIcon
import com.android.systemui.henshin.controls.glassPress
import com.android.systemui.res.R
import com.android.systemui.volume.dialog.ringer.shared.model.VolumeDialogRingerModel
import com.android.systemui.volume.dialog.shared.model.VolumeDialogVisibilityModel
import com.android.systemui.volume.dialog.sliders.domain.model.VolumeDialogSliderType
import java.text.NumberFormat
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** After this time without a touch or a key the capsule becomes a line. */
private const val SHRINK_MS = 1800L
/** The panel stays this many times longer than the capsule. */
private const val PANEL_PATIENCE = 2
private const val PATIENCE_MS = 2500L
private const val LEAVE_MS = 700L
private val TRACK_CORNER = 20.dp
private val STRETCH = 20.dp

@Composable
fun HenshinVolume(
    viewModel: HenshinVolumeViewModel,
    state: HenshinVolumeState,
    visibility: Flow<VolumeDialogVisibilityModel>,
    onHover: (Boolean) -> Unit,
    onShown: (VolumeDialogVisibilityModel) -> Unit,
    onGone: (VolumeDialogVisibilityModel) -> Unit,
) {
    LaunchedEffect(visibility) {
        visibility.conflate().collect { model ->
            when (model) {
                is VolumeDialogVisibilityModel.Visible -> {
                    onShown(model)
                    animate(state.shown, 1f, animationSpec = spring(.78f, 520f, .001f)) { it, _ ->
                        state.shown = it
                    }
                }
                is VolumeDialogVisibilityModel.Dismissed -> {
                    // The window has to go, even when no frame comes any more.
                    withTimeoutOrNull(LEAVE_MS) {
                        animate(state.shown, 0f, animationSpec = spring(1f, 700f, .01f)) { it, _ ->
                            state.shown = it
                        }
                    }
                    onGone(model)
                }
                else -> {}
            }
        }
    }
    val active by viewModel.active.collectAsStateWithLifecycle()
    val type = active ?: return
    BoxWithConstraints(
        contentAlignment = AbsoluteAlignment.TopLeft,
        modifier =
            Modifier.fillMaxSize().pointerInput(onHover) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.changes.any { it.type == PointerType.Touch }) continue
                        when (event.type) {
                            PointerEventType.Enter,
                            PointerEventType.Move -> onHover(true)
                            PointerEventType.Exit -> onHover(false)
                        }
                    }
                }
            },
    ) {
        Volume(viewModel, state, type, constraints)
    }
}

@Composable
private fun Volume(
    viewModel: HenshinVolumeViewModel,
    state: HenshinVolumeState,
    type: VolumeDialogSliderType,
    constraints: Constraints,
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val intensity by viewModel.glassIntensity.collectAsStateWithLifecycle()
    val style by viewModel.glassStyle.collectAsStateWithLifecycle()
    val isSolid by viewModel.isSolid.collectAsStateWithLifecycle()
    val isBlurSupported by viewModel.isBlurSupported.collectAsStateWithLifecycle()
    val isBlurred = isBlurSupported && !isSolid && style.blur > 0f
    val sounds by viewModel.all.collectAsStateWithLifecycle()
    val ringerModel by viewModel.ringer.collectAsStateWithLifecycle()
    val hasCaptions by viewModel.areCaptionsVisible.collectAsStateWithLifecycle()
    val hasSettings by viewModel.areSettingsVisible.collectAsStateWithLifecycle()
    val savedOnLeft by viewModel.isOnLeft.collectAsStateWithLifecycle()
    val ringer = ringerModel?.takeIf { !it.isSingleVolume }
    val hasRinger = ringer != null
    val hasActions = hasCaptions || hasSettings
    val glass = rememberHenshinGlass(isBlurred, intensity, isSolid, style)
    val insets = state.insets
    val place =
        remember(density, constraints, insets, sounds.size, hasRinger, hasActions) {
            HenshinVolumeLayout(
                density,
                constraints.maxWidth,
                constraints.maxHeight,
                insets,
                sounds.size,
                hasRinger,
                hasActions,
            )
        }
    val track = rememberHenshinTrack(viewModel, type, with(density) { STRETCH.toPx() })
    val capsuleInteraction = remember { MutableInteractionSource() }

    LaunchedEffect(savedOnLeft) { if (!state.isTouched) state.isOnLeft = savedOnLeft }

    val mode = state.mode
    val touchable = place.touchable(mode, state.isOnLeft, hasRinger)
    SideEffect {
        if (state.touchable != touchable) {
            state.touchable = touchable
            view.systemGestureExclusionRects = touchable
            // The window asks for the new places while it is laid out.
            view.post { view.requestLayout() }
        }
    }

    Behavior(viewModel, state, track)

    val change = updateTransition(mode, label = "volume")
    val morph = spring<Float>(.82f, 430f, .5f)
    val width by change.animateFloat({ morph }, "width") { place.width(it) }
    val height by change.animateFloat({ morph }, "height") { place.height(it) }
    val margin by change.animateFloat({ morph }, "margin") { place.margin(it) }
    val middle by change.animateFloat({ morph }, "middle") { place.middle(it) }
    val buttons by
        change.animateFloat({ spring(.7f, 600f, .005f) }, "buttons") {
            if (it == HenshinVolumeMode.Capsule) 1f else 0f
        }
    val open by
        change.animateFloat({ tween(if (mode == HenshinVolumeMode.Panel) 220 else 90) }, "open") {
            if (it == HenshinVolumeMode.Panel) 1f else 0f
        }

    fun shift(): Float {
        val away = (1f - state.shown) * (width + 2 * margin)
        return state.slide + if (state.isOnLeft) -away else away
    }

    fun glassNow(): Rect {
        val rest = place.glass(width, height, margin, middle, state.isOnLeft)
        val pull = track.stretch
        val slim = abs(pull) * .07f
        return Rect(
            rest.left + slim + shift(),
            rest.top - maxOf(pull, 0f),
            rest.right - slim + shift(),
            rest.bottom + maxOf(-pull, 0f),
        )
    }

    val isPanel = mode == HenshinVolumeMode.Panel
    if (!isPanel)
        Box(
            Modifier.fillMaxSize()
                .volumeGestures(viewModel, state, track, place, capsuleInteraction)
        )

    Box(
        contentAlignment =
            if (state.isOnLeft) AbsoluteAlignment.CenterLeft else AbsoluteAlignment.CenterRight,
        modifier =
            Modifier.placeAt { glassNow() }
                .glassPress(glass.style, capsuleInteraction, glass.shape)
                .henshinGlass(glass, rememberBackgroundBlur(isBlurred, style.blur.dp))
                .clip(glass.shape),
    ) {
        if (open < 1f) {
            Track(
                track,
                glass,
                icon = buttons,
                Modifier.fillMaxSize()
                    .graphicsLayer { alpha = 1f - open }
                    .then(
                        if (isPanel) Modifier.clearAndSetSemantics {}
                        else Modifier.trackSemantics(track, sideAction(viewModel, state))
                    ),
            )
        }
        if (isPanel || open > 0f) {
            Panel(
                viewModel,
                state,
                sounds,
                ringer,
                hasCaptions,
                hasSettings,
                glass,
                Modifier.wrapContentSize(
                        if (state.isOnLeft) AbsoluteAlignment.CenterLeft
                        else AbsoluteAlignment.CenterRight,
                        unbounded = true,
                    )
                    .size(
                        with(density) { place.panelWidth.toDp() },
                        with(density) { place.panelHeight.toDp() },
                    )
                    .graphicsLayer { alpha = open },
                with(density) { place.panelTrack.toDp() },
            )
        }
    }

    if (buttons > 0f) {
        if (ringer != null) {
            val look = ringer.look()
            GlassButton(
                glass,
                isBlurred,
                look.icon,
                stringResource(look.label),
                { place.ringer(state.isOnLeft).translate(shift(), -maxOf(track.stretch, 0f)) },
                { buttons },
            ) {
                state.uses++
                viewModel.nextRingerMode()
            }
        }
        GlassButton(
            glass,
            isBlurred,
            R.drawable.horizontal_ellipsis,
            stringResource(R.string.henshin_volume_more),
            { place.more(state.isOnLeft).translate(shift(), maxOf(-track.stretch, 0f)) },
            { buttons },
        ) {
            state.uses++
            viewModel.keepOpen()
            viewModel.tick()
            state.mode = HenshinVolumeMode.Panel
        }
    }
}

/** The time, after which things become small or leave, and the keys. */
@Composable
private fun Behavior(
    viewModel: HenshinVolumeViewModel,
    state: HenshinVolumeState,
    track: HenshinTrack,
) {
    val context = LocalContext.current
    val services = remember(context) { context.getSystemService(AccessibilityManager::class.java) }
    LaunchedEffect(state.mode, state.isTouched, state.uses) {
        when {
            state.isTouched ->
                while (true) {
                    viewModel.keepOpen()
                    delay(1000)
                }
            state.mode == HenshinVolumeMode.Panel ->
                repeat(PANEL_PATIENCE) {
                    delay(PATIENCE_MS)
                    viewModel.keepOpen()
                }
            state.mode == HenshinVolumeMode.Capsule &&
                services?.isTouchExplorationEnabled != true -> {
                delay(SHRINK_MS)
                state.mode = HenshinVolumeMode.Thin
            }
        }
    }
    LaunchedEffect(viewModel, track) {
        viewModel.keys.collectLatest {
            if (state.mode != HenshinVolumeMode.Thin) state.uses++
            // The new level comes a little later than the key.
            delay(70)
            track.bump()
        }
    }
}

/** Up and down for the sound, sideways to move the capsule, and a tap for a level. */
@Composable
private fun Modifier.volumeGestures(
    viewModel: HenshinVolumeViewModel,
    state: HenshinVolumeState,
    track: HenshinTrack,
    place: HenshinVolumeLayout,
    interaction: MutableInteractionSource,
): Modifier {
    val scope = rememberCoroutineScope()
    val nowTrack by rememberUpdatedState(track)
    val nowPlace by rememberUpdatedState(place)
    return pointerInput(viewModel, state, interaction) {
        awaitEachGesture {
            val down = awaitFirstDown()
            val held = nowTrack
            val area = nowPlace
            val before = state.mode
            if (down.position !in area.grab(area.glass(before, state.isOnLeft)))
                return@awaitEachGesture
            down.consume()
            state.isTouched = true
            state.mode = HenshinVolumeMode.Capsule
            val capsule = area.glass(HenshinVolumeMode.Capsule, state.isOnLeft)
            val speed = VelocityTracker().apply { addPosition(down.uptimeMillis, down.position) }
            val press = PressInteraction.Press(down.position)
            interaction.tryEmit(press)
            var isSideways: Boolean? = null
            var isLifted = false
            var from = down.position
            try {
                while (true) {
                    val event = awaitPointerEvent()
                    val finger = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!finger.pressed) {
                        if (isSideways == null && before == HenshinVolumeMode.Capsule)
                            held.moveTo((capsule.bottom - down.position.y) / capsule.height)
                        isLifted = true
                        break
                    }
                    speed.addPosition(finger.uptimeMillis, finger.position)
                    val way = finger.position - down.position
                    if (isSideways == null && way.getDistance() > viewConfiguration.touchSlop) {
                        isSideways = abs(way.x) > abs(way.y) * 1.2f
                        from = finger.position
                        if (isSideways == false) held.hold()
                    }
                    when (isSideways) {
                        true -> {
                            // Outwards there is nowhere to go.
                            val inwards = if (state.isOnLeft) way.x else -way.x
                            val x = finger.positionChange().x
                            state.slide += if (inwards > 0f) x else x * .15f
                        }
                        false -> held.drag((from.y - finger.position.y) / capsule.height)
                        null -> {}
                    }
                    finger.consume()
                }
            } finally {
                interaction.tryEmit(
                    if (isLifted) PressInteraction.Release(press)
                    else PressInteraction.Cancel(press)
                )
                held.release()
                state.isTouched = false
                state.uses++
                if (isSideways == true) {
                    val x = speed.calculateVelocity().x
                    val inwards = if (state.isOnLeft) 1f else -1f
                    if (
                        state.slide * inwards > area.travel * .35f ||
                            state.slide * inwards > 0f && x * inwards > 900 * density
                    ) {
                        state.slide -= inwards * area.travel
                        state.isOnLeft = !state.isOnLeft
                        viewModel.setOnLeft(state.isOnLeft)
                        viewModel.tick()
                    }
                    scope.launch {
                        animate(
                            state.slide,
                            0f,
                            initialVelocity = x,
                            animationSpec = spring(.74f, 380f, .5f),
                        ) { value, _ ->
                            state.slide = value
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun sideAction(
    viewModel: HenshinVolumeViewModel,
    state: HenshinVolumeState,
): CustomAccessibilityAction {
    val label =
        stringResource(
            if (state.isOnLeft) R.string.henshin_volume_move_right
            else R.string.henshin_volume_move_left
        )
    return CustomAccessibilityAction(label) {
        state.isOnLeft = !state.isOnLeft
        viewModel.setOnLeft(state.isOnLeft)
        true
    }
}

@Composable
internal fun Modifier.trackSemantics(
    track: HenshinTrack,
    action: CustomAccessibilityAction? = null,
): Modifier {
    val model = track.model
    return clearAndSetSemantics {
        if (model == null) return@clearAndSetSemantics
        contentDescription = model.label
        stateDescription = NumberFormat.getPercentInstance().format(track.target)
        progressBarRangeInfo = ProgressBarRangeInfo(model.value, model.range)
        if (model.isDisabled) disabled()
        setProgress { wanted ->
            // One step of the sound each time, or a part of a finer range.
            val step = ((model.range.endInclusive - model.range.start) / 20).coerceAtLeast(1f)
            track.moveToValue(model.value + step * sign(wanted - model.value))
            true
        }
        if (action != null) customActions = listOf(action)
    }
}

/** The planet, and the icon on it. A lying track fills from the left. */
@Composable
internal fun Track(
    track: HenshinTrack,
    glass: HenshinGlass,
    icon: Float,
    modifier: Modifier,
    isLying: Boolean = false,
    bright: Color = glass.bright,
    deep: Color = glass.deep,
) {
    val horizon = remember { HenshinHorizon() }
    val model = track.model
    Box(
        contentAlignment = if (isLying) AbsoluteAlignment.CenterLeft else Alignment.BottomCenter,
        modifier = modifier,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            with(horizon) {
                draw(track.level, glass, model?.isDisabled == true, isLying, bright, deep)
            }
        }
        if (model == null || icon <= 0f) return@Box
        // White on the planet, dark in front of a bright sky.
        val isCovered by remember(track) { derivedStateOf { track.level > .17f } }
        val color by
            animateColorAsState(
                when {
                    model.isDisabled -> glass.soft
                    isCovered -> Color.White
                    else -> glass.ink
                },
                label = "icon",
            )
        val shownIcon = model.icon ?: return@Box
        AnimatedContent(
            shownIcon,
            contentKey = { it.resId ?: it },
            transitionSpec = {
                (fadeIn(tween(140)) + scaleIn(spring(.6f, 700f), .6f)) togetherWith
                    (fadeOut(tween(90)) + scaleOut(tween(90), .8f))
            },
            contentAlignment = Alignment.Center,
            label = "sound",
            modifier =
                (if (isLying) Modifier.absolutePadding(left = 18.dp)
                    else Modifier.padding(bottom = 18.dp))
                    .size(24.dp)
                    .graphicsLayer {
                        alpha = icon.coerceIn(0f, 1f)
                        val size = .9f + .16f * track.level.coerceIn(0f, 1f)
                        scaleX = size
                        scaleY = size
                    },
        ) {
            LoadedIcon(it, Modifier.size(24.dp), color)
        }
    }
}

/** A round button of glass, which grows out of its middle. */
@Composable
private fun GlassButton(
    glass: HenshinGlass,
    isBlurred: Boolean,
    @DrawableRes icon: Int,
    label: String,
    bounds: () -> Rect,
    part: () -> Float,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier.placeAt {
                    val rest = bounds()
                    val half = rest.width / 2 * part().coerceAtLeast(0f)
                    val middle = rest.center
                    Rect(middle.x - half, middle.y - half, middle.x + half, middle.y + half)
                }
                .glassPress(glass.style, interaction, glass.shape)
                .henshinGlass(glass, rememberBackgroundBlur(isBlurred, glass.style.blur.dp))
                .clip(glass.shape)
                .clickable(
                    interactionSource = interaction,
                    indication = LocalIndication.current,
                    role = Role.Button,
                    onClick = onClick,
                )
                .semantics { contentDescription = label },
    ) {
        AnimatedContent(
            icon,
            transitionSpec = {
                (fadeIn(tween(140)) + scaleIn(spring(.55f, 700f), .5f)) togetherWith
                    fadeOut(tween(80))
            },
            contentAlignment = Alignment.Center,
            label = "button",
            modifier =
                Modifier.wrapContentSize(unbounded = true).graphicsLayer {
                    alpha = part().coerceIn(0f, 1f)
                },
        ) {
            Icon(painterResource(it), null, Modifier.size(22.dp), glass.ink)
        }
    }
}

@Composable
private fun Panel(
    viewModel: HenshinVolumeViewModel,
    state: HenshinVolumeState,
    sounds: List<VolumeDialogSliderType>,
    ringer: VolumeDialogRingerModel?,
    hasCaptions: Boolean,
    hasSettings: Boolean,
    glass: HenshinGlass,
    modifier: Modifier,
    trackHeight: Dp,
) {
    Column(modifier.padding(HenshinVolumeLayout.PAD)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            modifier = Modifier.fillMaxWidth(),
        ) {
            for (sound in sounds) {
                key(sound) {
                    Sound(viewModel, state, sound, glass, trackHeight, Modifier.weight(1f))
                }
            }
        }
        if (ringer != null) {
            Spacer(Modifier.height(HenshinVolumeLayout.RINGER_GAP))
            RingerModes(ringer, glass) {
                state.uses++
                viewModel.setRingerMode(it)
            }
        }
        if (hasCaptions || hasSettings) {
            Spacer(Modifier.height(HenshinVolumeLayout.ACTION_GAP))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().height(HenshinVolumeLayout.ACTION),
            ) {
                if (hasCaptions) {
                    val isOn by viewModel.areCaptionsOn.collectAsStateWithLifecycle()
                    Action(
                        if (isOn) R.drawable.ic_volume_odi_captions
                        else R.drawable.ic_volume_odi_captions_disabled,
                        R.string.volume_panel_captioning_title,
                        glass,
                        isOn,
                        Modifier.weight(1f).clip(CircleShape).toggleable(isOn, role = Role.Switch) {
                            state.uses++
                            viewModel.toggleCaptions()
                        },
                    )
                }
                if (hasSettings) {
                    Action(
                        R.drawable.ic_tuner,
                        R.string.volume_panel_dialog_settings_button,
                        glass,
                        false,
                        Modifier.weight(1f).clip(CircleShape).clickable(role = Role.Button) {
                            viewModel.openSettings()
                        },
                    )
                }
            }
        }
    }
}

/** One sound in the panel. */
@Composable
private fun Sound(
    viewModel: HenshinVolumeViewModel,
    state: HenshinVolumeState,
    type: VolumeDialogSliderType,
    glass: HenshinGlass,
    height: Dp,
    modifier: Modifier,
) {
    val track = rememberHenshinTrack(viewModel, type, with(LocalDensity.current) { 10.dp.toPx() })
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier) {
        Track(
            track,
            glass,
            icon = 1f,
            Modifier.widthIn(max = 56.dp)
                .fillMaxWidth()
                .height(height)
                .graphicsLayer {
                    // The end of the track, at which it is pulled, moves.
                    val pull = abs(track.stretch) / size.height
                    transformOrigin = TransformOrigin(.5f, if (track.stretch > 0f) 1f else 0f)
                    scaleY = 1f + pull
                    scaleX = 1f - pull * .8f
                }
                .clip(RoundedCornerShape(TRACK_CORNER))
                .background(glass.well)
                .trackSemantics(track)
                .trackGestures(state, track),
        )
        Spacer(Modifier.height(HenshinVolumeLayout.LABEL_GAP))
        Label(
            track.model?.label.orEmpty(),
            glass.soft,
            11,
            Modifier.fillMaxWidth()
                .height(with(LocalDensity.current) { HenshinVolumeLayout.LABEL.toDp() })
                .clearAndSetSemantics {},
        )
    }
}

@Composable
private fun Modifier.trackGestures(state: HenshinVolumeState, track: HenshinTrack): Modifier =
    pointerInput(state, track) {
        awaitEachGesture {
            val down = awaitFirstDown()
            down.consume()
            state.isTouched = true
            var from: Float? = null
            try {
                while (true) {
                    val finger =
                        awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (!finger.pressed) {
                        if (from == null) track.moveTo(1f - down.position.y / size.height)
                        break
                    }
                    val y = finger.position.y
                    if (from == null && abs(y - down.position.y) > viewConfiguration.touchSlop) {
                        from = y
                        track.hold()
                    }
                    from?.let { track.drag((it - y) / size.height) }
                    finger.consume()
                }
            } finally {
                track.release()
                state.isTouched = false
                state.uses++
            }
        }
    }

private class RingerLook(val mode: Int, @DrawableRes val icon: Int, @StringRes val label: Int)

private val RINGER_LOOKS =
    listOf(
        RingerLook(
            AudioManager.RINGER_MODE_NORMAL,
            R.drawable.ic_notifications_active,
            R.string.volume_ringer_status_normal,
        ),
        RingerLook(
            AudioManager.RINGER_MODE_VIBRATE,
            R.drawable.ic_mobile_vibrate,
            R.string.volume_ringer_status_vibrate,
        ),
        RingerLook(
            AudioManager.RINGER_MODE_SILENT,
            R.drawable.ic_notifications_off,
            R.string.volume_ringer_status_silent,
        ),
    )

private fun VolumeDialogRingerModel.look() =
    RINGER_LOOKS.firstOrNull { it.mode == currentRingerMode.value } ?: RINGER_LOOKS.first()

/** Ring, vibrate or mute. The light below the chosen one slides. */
@Composable
private fun RingerModes(
    ringer: VolumeDialogRingerModel,
    glass: HenshinGlass,
    onSelect: (RingerMode) -> Unit,
) {
    val looks = RINGER_LOOKS.filter { RingerMode(it.mode) in ringer.availableModes }
    val index = looks.indexOfFirst { it.mode == ringer.currentRingerMode.value }
    val place by
        animateFloatAsState(
            index.coerceAtLeast(0).toFloat(),
            spring(.8f, Spring.StiffnessMediumLow, .001f),
            label = "ringer",
        )
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Row(
        Modifier.fillMaxWidth()
            .height(HenshinVolumeLayout.RINGER)
            .clip(CircleShape)
            .background(glass.well)
            .drawBehind {
                if (index < 0) return@drawBehind
                val inset = 4.dp.toPx()
                val cell = (size.width - 2 * inset) / looks.size
                val at = if (isRtl) looks.size - 1 - place else place
                drawRoundRect(
                    glass.accent,
                    Offset(inset + at * cell, inset),
                    Size(cell, size.height - 2 * inset),
                    CornerRadius(size.height / 2),
                )
            }
            .padding(4.dp)
            .selectableGroup()
    ) {
        looks.forEachIndexed { at, look ->
            val color by
                animateColorAsState(if (at == index) Color.White else glass.ink, label = "mode")
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
                modifier =
                    Modifier.weight(1f)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .selectable(at == index, role = Role.RadioButton) {
                            onSelect(RingerMode(look.mode))
                        }
                        .padding(horizontal = 8.dp),
            ) {
                Icon(painterResource(look.icon), null, Modifier.size(17.dp), color)
                Spacer(Modifier.size(5.dp))
                Label(stringResource(look.label), color, 13, Modifier.weight(1f, fill = false))
            }
        }
    }
}

@Composable
private fun Action(
    @DrawableRes icon: Int,
    @StringRes label: Int,
    glass: HenshinGlass,
    isOn: Boolean,
    modifier: Modifier,
) {
    val ground by animateColorAsState(if (isOn) glass.accent else glass.well, label = "action")
    val color = if (isOn) Color.White else glass.ink
    Row(
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier.drawBehind { drawRect(ground) }.fillMaxHeight().padding(horizontal = 12.dp),
    ) {
        Icon(painterResource(icon), null, Modifier.size(18.dp), color)
        Spacer(Modifier.size(7.dp))
        Label(stringResource(label), color, 13, Modifier.weight(1f, fill = false))
    }
}

/** One line, which becomes smaller before it is cut. */
@Composable
internal fun Label(text: String, color: Color, size: Int, modifier: Modifier) {
    BasicText(
        text,
        modifier,
        style =
            MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
            ),
        color = { color },
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        autoSize = TextAutoSize.StepBased((size - 4).sp, size.sp, .5.sp),
    )
}

/** Measures and places it in [bounds] of the window, without a new composition. */
internal fun Modifier.placeAt(bounds: () -> Rect) = layout { measurable, constraints ->
    val now = bounds()
    val width = now.width.roundToInt().coerceAtLeast(0)
    val height = now.height.roundToInt().coerceAtLeast(0)
    val placeable = measurable.measure(Constraints.fixed(width, height))
    layout(constraints.maxWidth, constraints.maxHeight) {
        placeable.place(now.left.roundToInt(), now.top.roundToInt())
    }
}
