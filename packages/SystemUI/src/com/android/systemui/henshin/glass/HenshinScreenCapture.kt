/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.glass

import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.graphics.HardwareBufferRenderer
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.hardware.HardwareBuffer
import android.util.Log
import android.view.IWindowManager
import android.view.SurfaceControl
import android.window.ScreenCaptureInternal
import android.window.ScreenCaptureInternal.CaptureArgs
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.dagger.qualifiers.Background
import javax.inject.Inject
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/** Takes the pictures for [HenshinScreen]. They stay in memory for as long as the panel is open. */
@SysUISingleton
class HenshinScreenCapture
@Inject
constructor(
    private val windowManager: IWindowManager,
    @Background private val background: CoroutineDispatcher,
) {
    /**
     * The screen without [window] and with [effect], or null when that fails or when an app does
     * not allow pictures of it.
     */
    suspend fun take(displayId: Int, window: SurfaceControl, effect: RenderEffect): Bitmap? =
        withContext(background) {
            try {
                val listener = ScreenCaptureInternal.createSyncCaptureListener()
                val args =
                    CaptureArgs.Builder()
                        .setFrameScale(SCALE)
                        .setExcludeLayers(arrayOf(window))
                        .build()
                windowManager.captureDisplay(displayId, args, listener)
                val shot = listener.buffer ?: return@withContext null
                shot.hardwareBuffer.use {
                    if (shot.containsSecureLayers()) null
                    else shot.asBitmap()?.let { bitmap -> draw(bitmap, effect) }
                }
            } catch (e: Exception) {
                Log.w(TAG, "No picture of the screen", e)
                null
            }
        }

    private suspend fun draw(shot: Bitmap, effect: RenderEffect): Bitmap? {
        val width = shot.width
        val height = shot.height
        val colors = shot.colorSpace ?: ColorSpace.get(ColorSpace.Named.SRGB)
        val picture = RenderNode("HenshinScreen")
        picture.setPosition(0, 0, width, height)
        picture.setRenderEffect(effect)
        picture.beginRecording(width, height).drawBitmap(shot, 0f, 0f, null)
        picture.endRecording()
        val root = RenderNode("HenshinScreenRoot")
        root.setPosition(0, 0, width, height)
        root.beginRecording(width, height).drawRenderNode(picture)
        root.endRecording()

        val buffer =
            HardwareBuffer.create(
                width,
                height,
                HardwareBuffer.RGBA_8888,
                1,
                HardwareBuffer.USAGE_GPU_COLOR_OUTPUT or HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE,
            )
        return buffer.use {
            HardwareBufferRenderer(buffer).use { renderer ->
                renderer.setContentRoot(root)
                val isDone = suspendCancellableCoroutine { next ->
                    renderer.obtainRenderRequest().setColorSpace(colors).draw(Runnable::run) {
                        it.fence.use { fence -> fence.awaitForever() }
                        next.resume(it.status == HardwareBufferRenderer.RenderResult.SUCCESS)
                    }
                }
                if (isDone) Bitmap.wrapHardwareBuffer(buffer, colors) else null
            }
        }
    }

    companion object {
        private const val TAG = "HenshinScreenCapture"
        /** The blur hides that the picture is smaller. */
        const val SCALE = .5f
    }
}
