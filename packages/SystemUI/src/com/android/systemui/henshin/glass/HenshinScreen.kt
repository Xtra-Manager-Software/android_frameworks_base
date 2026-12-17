/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.glass

import android.content.res.Configuration
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.graphics.Shader
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import com.kyant.backdrop.Backdrop
import kotlinx.coroutines.delay

/**
 * What lies behind the window, for the glass of Backdrop to bend.
 *
 * Other processes draw it, so it is a picture of the moment when the panel opened. It is blurred
 * once here and not by each block, which leaves only the edges to calculate while blocks move.
 */
@Stable
class HenshinScreen : Backdrop {
    internal var picture: ImageBitmap? by mutableStateOf(null)
    /** The width of the window in pixels of the picture. */
    internal var scale = 1f
    private val shown = Animatable(0f)
    internal val alpha
        get() = shown.value

    override val isCoordinatesDependent = true

    internal suspend fun show() = shown.animateTo(1f, tween(120))

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
    ) {
        val picture = picture ?: return
        if (coordinates?.isAttached != true) return
        val place = coordinates.positionInWindow()
        withTransform({
            translate(-place.x, -place.y)
            scale(scale, scale, Offset.Zero)
        }) {
            drawImage(picture, alpha = shown.value)
        }
    }
}

/** The screen behind this window, or null where no glass is wanted. */
@Composable
fun rememberHenshinScreen(
    capture: HenshinScreenCapture,
    isWanted: Boolean,
    blur: Dp,
): HenshinScreen? {
    if (!isWanted) return null
    val view = LocalView.current
    val configuration = LocalConfiguration.current
    val isLying = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val isNight = isSystemInDarkTheme()
    val radius = with(LocalDensity.current) { blur.toPx() }
    val screen = remember { HenshinScreen() }
    LaunchedEffect(view, isLying, isNight, radius) {
        // The apps need a moment until they have turned or changed their colors.
        if (screen.picture != null) delay(600)
        val window = view.viewRootImpl?.surfaceControl?.takeIf { it.isValid }
        val picture =
            window?.let { capture.take(view.display.displayId, it, frost(radius, isNight)) }
        if (picture != null) screen.scale = view.rootView.width.toFloat() / picture.width
        screen.picture = picture?.asImageBitmap()
        screen.show()
    }
    return screen
}

/** Blur, more color, and as much shade or light as the text on the glass needs. */
private fun frost(radius: Float, isNight: Boolean): RenderEffect {
    val size = radius * HenshinScreenCapture.SCALE
    val blur = RenderEffect.createBlurEffect(size, size, Shader.TileMode.CLAMP)
    val colors = ColorMatrix().apply { setSaturation(1.5f) }
    val gain = if (isNight) .48f else .5f
    val lift = if (isNight) 20f else 124f
    colors.postConcat(
        ColorMatrix(
            floatArrayOf(
                gain,
                0f,
                0f,
                0f,
                lift, //
                0f,
                gain,
                0f,
                0f,
                lift, //
                0f,
                0f,
                gain,
                0f,
                lift, //
                0f,
                0f,
                0f,
                1f,
                0f,
            )
        )
    )
    return RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(colors), blur)
}
