/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.volume

import android.app.Dialog
import android.graphics.Region
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver.InternalInsetsInfo
import android.view.WindowInsets
import android.view.accessibility.AccessibilityEvent
import androidx.compose.ui.platform.ComposeView
import com.android.app.tracing.coroutines.launchInTraced
import com.android.app.tracing.coroutines.launchTraced
import com.android.compose.theme.PlatformTheme
import com.android.systemui.common.ui.view.onApplyWindowInsets
import com.android.systemui.res.R
import com.android.systemui.util.kotlin.awaitCancellationThenDispose
import com.android.systemui.util.view.listenToComputeInternalInsets
import com.android.systemui.volume.dialog.dagger.scope.VolumeDialogScope
import com.android.systemui.volume.dialog.shared.model.VolumeDialogVisibilityModel
import com.android.systemui.volume.dialog.ui.viewmodel.VolumeDialogViewModel
import com.android.systemui.volume.dialog.utils.VolumeTracer
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.onEach

/** Puts the volume of HenshinOS into the window of the volume dialog. */
@VolumeDialogScope
class HenshinVolumeBinder
@Inject
constructor(
    private val viewModel: HenshinVolumeViewModel,
    private val dialogViewModel: VolumeDialogViewModel,
    private val tracer: VolumeTracer,
) {
    fun CoroutineScope.bind(dialog: Dialog) {
        val root: ComposeView = dialog.requireViewById(R.id.volume_dialog)
        val state = HenshinVolumeState(viewModel.isOnLeft.value)
        root.accessibilityDelegate = Accessibility(dialogViewModel)

        dialogViewModel.dialogTitle
            .filter { it.isNotEmpty() }
            .onEach { dialog.window?.setTitle(it) }
            .launchInTraced("HVB#dialogTitle", this)

        launchTraced("HVB#touchableRegion") {
            root.viewTreeObserver.listenToComputeInternalInsets {
                setTouchableInsets(InternalInsetsInfo.TOUCHABLE_INSETS_REGION)
                touchableRegion.setEmpty()
                val corner = IntArray(2)
                root.getLocationInWindow(corner)
                for (bounds in state.touchable) {
                    touchableRegion.op(
                        bounds.left + corner[0],
                        bounds.top + corner[1],
                        bounds.right + corner[0],
                        bounds.bottom + corner[1],
                        Region.Op.UNION,
                    )
                }
            }
        }

        launchTraced("HVB#insets") {
            root
                .onApplyWindowInsets { _, insets ->
                    state.insets =
                        insets.getInsets(
                            WindowInsets.Type.displayCutout() or
                                WindowInsets.Type.navigationBars() or
                                WindowInsets.Type.statusBars()
                        )
                    WindowInsets.CONSUMED
                }
                .awaitCancellationThenDispose()
        }

        root.setContent {
            PlatformTheme {
                HenshinVolume(
                    viewModel = viewModel,
                    state = state,
                    visibility = dialogViewModel.dialogVisibilityModel,
                    onHover = dialogViewModel::onHover,
                    onShown = { tracer.traceVisibilityEnd(it) },
                    onGone = { model: VolumeDialogVisibilityModel ->
                        tracer.traceVisibilityEnd(model)
                        dialog.dismiss()
                    },
                )
            }
        }
    }

    private class Accessibility(private val viewModel: VolumeDialogViewModel) :
        View.AccessibilityDelegate() {

        override fun dispatchPopulateAccessibilityEvent(
            host: View,
            event: AccessibilityEvent,
        ): Boolean {
            val title = viewModel.dialogTitle.value
            if (title.isNotEmpty()) event.text.add(title)
            return true
        }

        override fun onRequestSendAccessibilityEvent(
            host: ViewGroup,
            child: View,
            event: AccessibilityEvent,
        ): Boolean {
            viewModel.resetDialogTimeout()
            return super.onRequestSendAccessibilityEvent(host, child, event)
        }
    }
}
