/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.volume

import android.graphics.Paint
import android.graphics.RuntimeShader
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import com.android.internal.graphics.drawable.BackgroundBlurDrawable
import com.android.systemui.henshin.controls.GlassStyle
import com.android.systemui.henshin.glass.HenshinScreen
import kotlin.math.min
import kotlin.math.roundToInt

/** The colors of HenshinOS on glass. The accents are those of the setup. */
@Immutable
class HenshinGlass(
    val tint: Color,
    val rimTop: Color,
    val rimBottom: Color,
    val ink: Color,
    val soft: Color,
    val well: Color,
    /** The ground and the edge of a block on a panel. */
    val block: Color,
    val blockRim: Color,
    val accent: Color,
    val bright: Color,
    val deep: Color,
    val shadow: Color,
    val isNight: Boolean,
    /** What the blocks of a panel bend, if they are of glass. */
    val screen: HenshinScreen? = null,
    /** The corners of the blocks. */
    val corner: Dp = corner(DEFAULT_CORNER),
    /** Nothing is seen through the blocks, and nothing behind them is blurred. */
    val isSolid: Boolean = false,
    /** How the glass looks and moves, as the user chose it. */
    val style: GlassStyle = GlassStyle.Liquid,
) {
    val shape = RoundedCornerShape(corner)
    val volumeGround: Color = Color(style.volumeSurface(tint.toArgb(), isNight))

    /** What lies in a block is as round or square as the block. */
    fun shapeOf(size: Dp, part: Float = .81f) = RoundedCornerShape(cornerOf(size, part))

    fun cornerOf(size: Dp, part: Float = .81f): Dp = minOf(size / 2, corner * part)

    companion object {
        const val DEFAULT_INTENSITY = 50
        const val DEFAULT_CORNER = 50
        /** The setting of what the panels are made of: glass, or [SOLID]. */
        const val MATERIAL = "henshin_panel_material"
        const val SOLID = 1
        val BLUR = 28.dp
        private val NIGHT_BLOCK = Color(0xFF222934)

        fun corner(roundness: Int): Dp =
            if (roundness < DEFAULT_CORNER) lerp(8.dp, 26.dp, roundness / 50f)
            else lerp(26.dp, 40.dp, (roundness - DEFAULT_CORNER) / 50f)

        /** How much the glass of a panel blurs: from nearly clear to frosted. */
        fun frost(intensity: Int): Dp =
            if (intensity < DEFAULT_INTENSITY) lerp(5.dp, 14.dp, intensity / 50f)
            else lerp(14.dp, 30.dp, (intensity - DEFAULT_INTENSITY) / 50f)

        /** The shade over the screen, on which the glass of a panel lies. */
        fun veil(isNight: Boolean, intensity: Int, isSolid: Boolean = false): Color =
            if (isSolid) if (isNight) Color(0xF207090D) else Color(0xF2E3E8F0)
            else if (isNight) Color(0xFF090C12).copy(alpha = .40f + .18f * intensity / 100)
            else Color(0xFFF1F5FB).copy(alpha = .48f + .20f * intensity / 100)

        fun of(
            isNight: Boolean,
            isBlurred: Boolean,
            intensity: Int,
            screen: HenshinScreen? = null,
            corner: Dp = corner(DEFAULT_CORNER),
            isSolid: Boolean = false,
            style: GlassStyle = GlassStyle.Liquid,
        ): HenshinGlass {
            // Without a blur the things behind would make it hard to read.
            fun alpha(original: Float, clear: Float, opaque: Float): Float {
                if (isSolid) return 1f
                if (!isBlurred) return .96f
                val delta = (intensity - DEFAULT_INTENSITY) / 50f
                return original + delta * (if (delta < 0) original - clear else opaque - original)
            }
            /** The user's color when chosen, and how much of it is drawn. */
            fun tint(theme: Color): Color {
                if (isSolid) return theme
                val chosenTint = style.tint
                val chosen =
                    if (chosenTint != null) Color(chosenTint.readableGround(isNight)) else theme
                return chosen.copy(alpha = (chosen.alpha * style.tintAlpha).coerceIn(0f, 1f))
            }
            return if (isNight)
                HenshinGlass(
                    tint =
                        if (isSolid) NIGHT_BLOCK
                        else tint(Color(0xFF11141B).copy(alpha = alpha(.58f, .36f, .92f))),
                    rimTop = Color.White.copy(alpha = if (isSolid) .14f else .30f),
                    rimBottom = Color.White.copy(alpha = .08f),
                    ink = Color(0xFFF2F4F8),
                    soft = Color(0xFFB4BCCB),
                    well = Color.White.copy(alpha = .10f),
                    block =
                        if (isSolid) NIGHT_BLOCK
                        else if (screen != null)
                            tint(Color(0xFF2B3342).copy(alpha = alpha(.34f, .10f, .84f)))
                        else tint(Color.White.copy(alpha = .11f)),
                    blockRim = Color.White.copy(alpha = if (isSolid) .09f else .16f),
                    accent = Color(0xFF2F7BE6),
                    bright = Color(0xFF63ACFF),
                    deep = Color(0xFF1D4FA6),
                    shadow = Color.Black.copy(alpha = .38f),
                    isNight = true,
                    screen = screen,
                    corner = corner,
                    isSolid = isSolid,
                    style = style,
                )
            else
                HenshinGlass(
                    tint = tint(Color(0xFFF7F9FD).copy(alpha = alpha(.62f, .40f, .94f))),
                    rimTop = Color.White.copy(alpha = .85f),
                    rimBottom = Color(0xFF0B1220).copy(alpha = .10f),
                    ink = Color(0xFF0B1220),
                    soft = Color(0xFF465066),
                    well = Color(0xFF0B1220).copy(alpha = .09f),
                    block =
                        if (isSolid) Color.White
                        else if (screen != null)
                            tint(Color.White.copy(alpha = alpha(.40f, .12f, .86f)))
                        else tint(Color.White.copy(alpha = .58f)),
                    blockRim = Color.White.copy(alpha = .80f),
                    accent = Color(0xFF1763CF),
                    bright = Color(0xFF4C98F7),
                    deep = Color(0xFF1763CF),
                    shadow = Color(0xFF0B1220).copy(alpha = .20f),
                    isNight = false,
                    screen = screen,
                    corner = corner,
                    isSolid = isSolid,
                    style = style,
                )
        }
    }
}

@Composable
fun rememberHenshinGlass(
    isBlurred: Boolean,
    intensity: Int,
    isSolid: Boolean,
    style: GlassStyle = GlassStyle.Liquid,
): HenshinGlass {
    val isNight = isSystemInDarkTheme()
    return remember(isNight, isBlurred, intensity, isSolid, style) {
        HenshinGlass.of(
            isNight,
            isBlurred,
            intensity,
            corner = HenshinGlass.corner(style.corner),
            isSolid = isSolid,
            style = style,
        )
    }
}

/** A part of the window, behind which the screen is blurred, or null when that is impossible. */
@Composable
fun rememberBackgroundBlur(isBlurred: Boolean, radius: Dp = HenshinGlass.BLUR): BackgroundBlurDrawable? {
    val view = LocalView.current
    val px = with(LocalDensity.current) { radius.roundToPx() }
    val blur =
        remember(view, isBlurred, px) {
            if (isBlurred && px > 0)
                view.viewRootImpl?.createBackgroundBlurDrawable()?.apply { setBlurRadius(px) }
            else null
        }
    DisposableEffect(blur) { onDispose { blur?.setVisible(false, false) } }
    return blur
}

private val shadow = Paint(Paint.ANTI_ALIAS_FLAG)

fun Modifier.henshinGlass(glass: HenshinGlass, blur: BackgroundBlurDrawable?) =
    drawBehind {
        val style = glass.style
        val radius = min(glass.corner.toPx(), size.minDimension / 2)
        // The shadow sets the glass off from a page of the same color. Nothing of it is below.
        style.volumeShadow(glass.isNight)?.let { cast ->
            shadow.setShadowLayer(cast.radius.dp.toPx(), 0f, cast.offset.dp.toPx(), cast.color)
            drawIntoCanvas {
                it.nativeCanvas.drawRoundRect(
                    0f,
                    0f,
                    size.width,
                    size.height,
                    radius,
                    radius,
                    shadow,
                )
            }
        }
        drawRoundRect(
            Color.Transparent,
            cornerRadius = CornerRadius(radius),
            blendMode = BlendMode.Src,
        )
        blur?.let {
            it.setCornerRadius(radius)
            it.setBounds(0, 0, size.width.roundToInt(), size.height.roundToInt())
            drawIntoCanvas { canvas -> it.draw(canvas.nativeCanvas) }
        }
        drawRoundRect(
            glass.volumeGround,
            cornerRadius = CornerRadius(radius),
        )
        val line = 1.dp.toPx()
        val border = style.volumeBorder(glass.rimTop.toArgb(), glass.rimBottom.toArgb())
        if (border != null && size.minDimension > line * 8)
            drawRoundRect(
                Brush.verticalGradient(listOf(Color(border.top), Color(border.bottom))),
                topLeft = Offset(line / 2, line / 2),
                size = Size(size.width - line, size.height - line),
                cornerRadius = CornerRadius(radius - line / 2),
                style = Stroke(line),
            )
    }

/** The sound as a planet, whose horizon rises with the level, like in the setup. */
class HenshinHorizon {
    private val shader = RuntimeShader(PLANET)
    private val paint = Paint()

    fun DrawScope.draw(
        level: Float,
        glass: HenshinGlass,
        isDisabled: Boolean,
        isLying: Boolean = false,
        bright: Color = glass.bright,
        deep: Color = glass.deep,
    ) {
        if (size.minDimension <= 0f) return
        // A lying track is drawn standing, and turned to the right.
        val size = if (isLying) Size(size.height, size.width) else size
        // The rim is hidden at both ends, so that empty is empty and full is full.
        val top = -size.width / (8 * CURVE) - 3.dp.toPx()
        val bottom = size.height + 2.dp.toPx()
        shader.setFloatUniform("size", size.width, size.height)
        shader.setFloatUniform("dp", density)
        shader.setFloatUniform("curve", CURVE)
        shader.setFloatUniform("horizon", bottom + (top - bottom) * level.coerceIn(0f, 1f))
        shader.setFloatUniform("shown", (level / .03f).coerceIn(0f, 1f))
        shader.setFloatUniform("strength", if (isDisabled) .4f else 1f)
        shader.setFloatUniform("halo", if (glass.isNight) .55f else .34f)
        shader.setFloatUniform("bright", bright.red, bright.green, bright.blue)
        shader.setFloatUniform("deep", deep.red, deep.green, deep.blue)
        paint.shader = shader
        drawIntoCanvas {
            val canvas = it.nativeCanvas
            val saved = canvas.save()
            if (isLying) {
                canvas.translate(size.height, 0f)
                canvas.rotate(90f)
            }
            canvas.drawRect(0f, 0f, size.width, size.height, paint)
            canvas.restoreToCount(saved)
        }
    }

    private companion object {
        /** The radius of the planet in widths of the track. */
        const val CURVE = 1.35f
        const val PLANET =
            """
uniform float2 size;
uniform float dp;
uniform float curve;
uniform float horizon;
uniform float shown;
uniform float strength;
uniform float halo;
uniform float3 bright;
uniform float3 deep;

half4 main(float2 p) {
    // Distance from the rim in dp, positive in the sky.
    float radius = size.x * curve;
    float2 way = p - float2(size.x * 0.5, horizon + radius);
    // Only the upper half of the planet is round, the rest fills the track.
    way.y = min(way.y, 0.0);
    float d = (length(way) - radius) / dp;
    float side = (p.x / size.x - 0.5) / 0.66;
    float lit = exp(-side * side);

    float3 ground = mix(bright, deep, clamp((p.y - horizon) / dp / 150.0, 0.0, 1.0));
    ground += (1.0 - ground) * exp(min(d, 0.0) / 9.0) * 0.34 * lit;
    float cover = clamp(0.5 - d * dp, 0.0, 1.0);
    float sky = exp(-max(d, 0.0) / 10.0) * halo * lit;
    float4 color = mix(float4(bright * sky, sky), float4(ground, 1.0), cover);
    float rim = clamp(exp(-d * d / 1.1) * 0.92 * lit, 0.0, 1.0);
    color = mix(color, float4(1.0), rim);
    // Interleaved gradient noise, against bands.
    color.rgb += color.a * (fract(52.9829 * fract(dot(p, float2(0.06711, 0.00584)))) - 0.5) / 255.0;
    return half4(clamp(color, 0.0, 1.0) * shown * strength);
}
"""
    }
}
