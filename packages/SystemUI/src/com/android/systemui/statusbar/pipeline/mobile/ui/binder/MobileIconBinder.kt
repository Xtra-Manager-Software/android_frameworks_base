/*
 * Copyright (C) 2022 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.systemui.statusbar.pipeline.mobile.ui.binder

import android.annotation.ColorInt
import android.content.res.ColorStateList
import android.util.TypedValue
import android.view.View
import android.view.View.GONE
import android.view.View.VISIBLE
import android.view.ViewGroup
import android.view.ViewGroup.MarginLayoutParams
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.Space
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.android.app.tracing.coroutines.launchTraced as launch
import com.android.settingslib.R as settingsLibR
import com.android.settingslib.graph.SignalDrawable
import com.android.systemui.common.shared.model.Icon
import com.android.systemui.common.ui.binder.ContentDescriptionViewBinder
import com.android.systemui.common.ui.binder.IconViewBinder
import com.android.systemui.henshin.statusbar.HenshinCellularDrawable
import com.android.systemui.henshin.statusbar.HenshinStatusBarStyle
import com.android.systemui.henshin.statusbar.HenshinUnifiedStatusState
import com.android.systemui.henshin.statusbar.IosCellularDrawable
import com.android.systemui.henshin.statusbar.IosCellularSpec
import com.android.systemui.henshin.statusbar.IosNetworkTypeDrawable
import com.android.systemui.henshin.statusbar.IosNetworkTypeLabels
import com.android.systemui.henshin.statusbar.StatusBarStyle
import com.android.systemui.henshin.statusbar.UnifiedCellState
import com.android.systemui.henshin.statusbar.iosShouldShowSosForSignal
import com.android.systemui.henshin.statusbar.mobileGroupOrderForStyle
import com.android.systemui.henshin.statusbar.mobileTypeMarginsForStyle
import com.android.systemui.lifecycle.repeatWhenAttached
import com.android.systemui.plugins.DarkIconDispatcher
import com.android.systemui.res.R
import com.android.systemui.statusbar.StatusBarIconView
import com.android.systemui.statusbar.StatusBarIconView.STATE_HIDDEN
import com.android.systemui.statusbar.core.NewStatusBarIcons
import com.android.systemui.statusbar.pipeline.mobile.domain.model.SignalIconModel
import com.android.systemui.statusbar.pipeline.mobile.ui.MobileViewLogger
import com.android.systemui.statusbar.pipeline.mobile.ui.viewmodel.LocationBasedMobileViewModel
import com.android.systemui.statusbar.pipeline.shared.ui.binder.ModernStatusBarViewBinding
import com.android.systemui.statusbar.pipeline.shared.ui.binder.ModernStatusBarViewVisibilityHelper
import com.android.systemui.util.kotlin.pairwiseBy
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

data class MobileIconColors(@ColorInt val tint: Int, @ColorInt val contrast: Int)

internal val iosNetworkTypeLabels =
    IosNetworkTypeLabels(
        twoGIcons =
            intArrayOf(
                settingsLibR.drawable.ic_g_mobiledata_updated,
                settingsLibR.drawable.ic_g_mobiledata,
                settingsLibR.drawable.ic_e_mobiledata_updated,
                settingsLibR.drawable.ic_e_mobiledata,
                settingsLibR.drawable.ic_1x_mobiledata_updated,
                settingsLibR.drawable.ic_1x_mobiledata,
            ),
        threeGIcons =
            intArrayOf(
                settingsLibR.drawable.ic_3g_mobiledata_updated,
                settingsLibR.drawable.ic_3g_mobiledata,
                settingsLibR.drawable.ic_h_mobiledata_updated,
                settingsLibR.drawable.ic_h_mobiledata,
                settingsLibR.drawable.ic_h_plus_mobiledata_updated,
                settingsLibR.drawable.ic_h_plus_mobiledata,
            ),
        lteIcons =
            intArrayOf(
                settingsLibR.drawable.ic_lte_mobiledata_updated,
                settingsLibR.drawable.ic_lte_mobiledata,
                settingsLibR.drawable.ic_4g_mobiledata_updated,
                settingsLibR.drawable.ic_4g_mobiledata,
                settingsLibR.drawable.ic_4g_lte_mobiledata_updated,
                settingsLibR.drawable.ic_4g_lte_mobiledata,
            ),
        ltePlusIcons =
            intArrayOf(
                settingsLibR.drawable.ic_lte_plus_mobiledata_updated,
                settingsLibR.drawable.ic_lte_plus_mobiledata,
                settingsLibR.drawable.ic_4g_plus_mobiledata_updated,
                settingsLibR.drawable.ic_4g_plus_mobiledata,
                settingsLibR.drawable.ic_4g_lte_plus_mobiledata_updated,
                settingsLibR.drawable.ic_4g_lte_plus_mobiledata,
            ),
        fiveGIcons =
            intArrayOf(
                settingsLibR.drawable.ic_5g_mobiledata_updated,
                settingsLibR.drawable.ic_5g_mobiledata,
                settingsLibR.drawable.ic_5g_e_mobiledata_updated,
                settingsLibR.drawable.ic_5g_e_mobiledata,
            ),
        fiveGPlusIcons =
            intArrayOf(
                settingsLibR.drawable.ic_5g_plus_mobiledata_updated,
                settingsLibR.drawable.ic_5g_plus_mobiledata,
                settingsLibR.drawable.ic_5g_plus_mobiledata_default_updated,
                settingsLibR.drawable.ic_5g_plus_mobiledata_default,
            ),
    )

internal fun bindNetworkTypeView(
    view: ImageView,
    icon: Icon.Resource?,
    style: StatusBarStyle,
    iosDrawable: IosNetworkTypeDrawable,
) {
    if (icon == null) return
    val label = if (style == StatusBarStyle.Ios) iosNetworkTypeLabels.labelFor(icon.resId) else null
    if (label == null) {
        IconViewBinder.bind(icon, view)
    } else {
        val widthChanged = iosDrawable.setLabel(label)
        val alreadyBound = view.drawable === iosDrawable
        view.setImageDrawable(iosDrawable)
        if (!alreadyBound || widthChanged) {
            view.requestLayout()
        }
        ContentDescriptionViewBinder.bind(icon.contentDescription, view)
    }
}

internal fun arrangeMobileGroup(
    mobileGroupView: ViewGroup,
    originalChildren: List<View>,
    networkTypeContainer: View,
    signalGroupView: View,
    originalTypeMarginStart: Int,
    originalTypeMarginEnd: Int,
    iosTypeStartGapPx: Int,
    style: StatusBarStyle,
) {
    val (marginStart, marginEnd) =
        mobileTypeMarginsForStyle(
            originalStartPx = originalTypeMarginStart,
            originalEndPx = originalTypeMarginEnd,
            iosStartGapPx = iosTypeStartGapPx,
            style = style,
        )
    val typeLp = networkTypeContainer.layoutParams as? MarginLayoutParams
    if (typeLp != null && (typeLp.marginStart != marginStart || typeLp.marginEnd != marginEnd)) {
        typeLp.marginStart = marginStart
        typeLp.marginEnd = marginEnd
        networkTypeContainer.layoutParams = typeLp
    }

    val desired =
        mobileGroupOrderForStyle(
            originalChildren,
            networkTypeContainer,
            signalGroupView,
            style,
        )
    val unchanged =
        desired.size == mobileGroupView.childCount &&
            desired.indices.all { mobileGroupView.getChildAt(it) === desired[it] }
    if (unchanged) return
    mobileGroupView.removeAllViews()
    desired.forEach { mobileGroupView.addView(it) }
}

object MobileIconBinder {
    /** Binds the view to the view-model, continuing to update the former based on the latter */
    @JvmStatic
    fun bind(
        view: ViewGroup,
        viewModel: LocationBasedMobileViewModel,
        @StatusBarIconView.VisibleState initialVisibilityState: Int = STATE_HIDDEN,
        logger: MobileViewLogger,
    ): ModernStatusBarViewBinding {
        val mobileGroupView = view.requireViewById<ViewGroup>(R.id.mobile_group)
        val activityContainer = view.requireViewById<View>(R.id.inout_container)
        val activityIn = view.requireViewById<ImageView>(R.id.mobile_in)
        val activityOut = view.requireViewById<ImageView>(R.id.mobile_out)
        val networkTypeView = view.requireViewById<ImageView>(R.id.mobile_type)
        val networkTypeContainer = view.requireViewById<FrameLayout>(R.id.mobile_type_container)
        val iconView = view.requireViewById<ImageView>(R.id.mobile_signal)
        val signalGroupView = iconView.parent as View
        val originalMobileGroupChildren = mobileGroupView.children.toList()
        val initialTypeLp = networkTypeContainer.layoutParams as? MarginLayoutParams
        val originalTypeMarginStart =
            if (NewStatusBarIcons.isEnabled) 0 else (initialTypeLp?.marginStart ?: 0)
        val originalTypeMarginEnd =
            if (NewStatusBarIcons.isEnabled) {
                view.resources.getDimensionPixelSize(
                    R.dimen.status_bar_mobile_type_container_margin_end
                )
            } else {
                initialTypeLp?.marginEnd ?: 0
            }
        val iosTypeStartGapPx =
            TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_DIP,
                    4.5f,
                    view.resources.displayMetrics,
                )
                .toInt()
        val mobileDrawable = SignalDrawable(view.context)
        val henshinCellularDrawable = HenshinCellularDrawable(view.context)
        val iosCellularDrawable = IosCellularDrawable(view.context)
        val iosNetworkTypeDrawable = IosNetworkTypeDrawable(view.context)
        val iosSosDrawable = IosNetworkTypeDrawable(view.context).apply { setLabel("SOS") }
        val roamingView = view.requireViewById<ImageView>(R.id.mobile_roaming)
        val roamingSpace = view.requireViewById<Space>(R.id.mobile_roaming_space)
        val endSideRoamingView = view.requireViewById<ImageView>(R.id.mobile_roaming_updated)
        val dotView = view.requireViewById<StatusBarIconView>(R.id.status_bar_dot)

        view.isVisible = viewModel.isVisible.value
        iconView.isVisible = true

        // TODO(b/238425913): We should log this visibility state.
        @StatusBarIconView.VisibleState
        val visibilityState: MutableStateFlow<Int> = MutableStateFlow(initialVisibilityState)

        val iconTint: MutableStateFlow<MobileIconColors> =
            MutableStateFlow(
                MobileIconColors(
                    tint = DarkIconDispatcher.DEFAULT_ICON_TINT,
                    contrast = DarkIconDispatcher.DEFAULT_INVERSE_ICON_TINT,
                )
            )
        val decorTint: MutableStateFlow<Int> = MutableStateFlow(viewModel.defaultColor)

        var isCollecting = false

        view.repeatWhenAttached {
            lifecycleScope.launch {
                repeatOnLifecycle(Lifecycle.State.CREATED) {
                    // isVisible controls the visibility state of the outer group, and thus it needs
                    // to run in the CREATED lifecycle so it can continue to watch while invisible
                    // See (b/291031862) for details
                    launch {
                        viewModel.isVisible.collect { isVisible ->
                            viewModel.verboseLogger?.logBinderReceivedVisibility(
                                view,
                                viewModel.subscriptionId,
                                isVisible,
                            )
                            view.isVisible = isVisible
                            // [StatusIconContainer] can get out of sync sometimes. Make sure to
                            // request another layout when this changes.
                            view.requestLayout()
                        }
                    }
                }
            }

            lifecycleScope.launch {
                repeatOnLifecycle(Lifecycle.State.STARTED) {
                    logger.logCollectionStarted(view, viewModel)
                    isCollecting = true

                    launch {
                        visibilityState.collect { state ->
                            ModernStatusBarViewVisibilityHelper.setVisibilityState(
                                state,
                                mobileGroupView,
                                dotView,
                            )

                            view.requestLayout()
                        }
                    }

                    // Set the icon for the triangle (or custom Henshin/iOS drawables and SOS)
                    launch {
                        combine(
                                viewModel.icon,
                                viewModel.networkTypeIcon,
                                HenshinStatusBarStyle.style,
                            ) { icon, dataTypeId, style ->
                                Triple(icon, dataTypeId, style)
                            }
                            .pairwiseBy(initialValue = null) { oldTriple, newTriple ->
                                val oldIcon = oldTriple?.first
                                val newIcon = newTriple.first
                                // Make sure we requestLayout if the number of levels changes
                                val shouldRequestLayout =
                                    when {
                                        oldIcon == null -> true
                                        oldIcon::class != newIcon::class &&
                                            (oldIcon is SignalIconModel.Satellite ||
                                                newIcon is SignalIconModel.Satellite) -> true
                                        oldIcon is SignalIconModel.CellularTypeIconModel &&
                                            newIcon is SignalIconModel.CellularTypeIconModel -> {
                                            oldIcon.numberOfLevels != newIcon.numberOfLevels
                                        }
                                        else -> false
                                    }
                                Triple(
                                    shouldRequestLayout,
                                    newIcon,
                                    newTriple.second to newTriple.third,
                                )
                            }
                            .collect { (shouldRequestLayout, newIcon, typeAndStyle) ->
                                val (dataTypeId, style) = typeAndStyle
                                val hasNetworkType = dataTypeId != null
                                var drawableSwitched = false
                                if (newIcon is SignalIconModel.CellularTypeIconModel) {
                                    val packedSignalDrawableState = newIcon.toSignalDrawableState()
                                    val unifiedSpec =
                                        IosCellularSpec.fromPackedState(packedSignalDrawableState)
                                    val unifiedLabel =
                                        dataTypeId?.let {
                                            iosNetworkTypeLabels.labelFor(it.resId)
                                        } ?: ""
                                    HenshinUnifiedStatusState.updateCell(
                                        UnifiedCellState(
                                            subId = viewModel.subscriptionId,
                                            filledBars = unifiedSpec.filledBars,
                                            networkLabel = unifiedLabel,
                                            isSos =
                                                iosShouldShowSosForSignal(
                                                    unifiedSpec,
                                                    hasNetworkType,
                                                ),
                                            carrierChange = unifiedSpec.carrierChange,
                                        )
                                    )
                                    viewModel.verboseLogger
                                        ?.logBinderReceivedSignalCellularTypeIcon(
                                            parentView = view,
                                            subId = viewModel.subscriptionId,
                                            icon = newIcon,
                                            packedSignalDrawableState = packedSignalDrawableState,
                                            shouldRequestLayout = shouldRequestLayout,
                                        )
                                    if (style == StatusBarStyle.Ios) {
                                        mobileDrawable.level = packedSignalDrawableState
                                        val spec =
                                            IosCellularSpec.fromPackedState(
                                                packedSignalDrawableState
                                            )
                                        if (iosShouldShowSosForSignal(spec, hasNetworkType)) {
                                            drawableSwitched = iconView.drawable !== iosSosDrawable
                                            iconView.setImageDrawable(iosSosDrawable)
                                        } else {
                                            drawableSwitched =
                                                iconView.drawable !== iosCellularDrawable
                                            iosCellularDrawable.setSpec(spec)
                                            iconView.setImageDrawable(iosCellularDrawable)
                                        }
                                    } else if (style == StatusBarStyle.Henshin) {
                                        mobileDrawable.level = packedSignalDrawableState
                                        val spec =
                                            IosCellularSpec.fromPackedState(
                                                packedSignalDrawableState
                                            )
                                        val tuckedLabel =
                                            dataTypeId?.let {
                                                iosNetworkTypeLabels.labelFor(it.resId)
                                            } ?: ""
                                        if (iosShouldShowSosForSignal(spec, hasNetworkType)) {
                                            drawableSwitched = iconView.drawable !== iosSosDrawable
                                            iconView.setImageDrawable(iosSosDrawable)
                                        } else {
                                            val widthChanged =
                                                henshinCellularDrawable.setLabel(tuckedLabel)
                                            drawableSwitched =
                                                iconView.drawable !== henshinCellularDrawable ||
                                                    widthChanged
                                            henshinCellularDrawable.setSpec(spec)
                                            iconView.setImageDrawable(henshinCellularDrawable)
                                        }
                                    } else {
                                        drawableSwitched = iconView.drawable !== mobileDrawable
                                        iconView.setImageDrawable(mobileDrawable)
                                        mobileDrawable.level = packedSignalDrawableState
                                    }
                                    viewModel.verboseLogger?.logBinderSignalIconResult(
                                        parentView = view,
                                        subId = viewModel.subscriptionId,
                                        unpackedLevel = mobileDrawable.unpackLevel(),
                                    )
                                } else if (newIcon is SignalIconModel.Satellite) {
                                    viewModel.verboseLogger?.logBinderReceivedSignalSatelliteIcon(
                                        parentView = view,
                                        subId = viewModel.subscriptionId,
                                        icon = newIcon,
                                    )
                                    IconViewBinder.bind(newIcon.icon, iconView)
                                }

                                if (shouldRequestLayout || drawableSwitched) {
                                    iconView.requestLayout()
                                }
                            }
                    }

                    launch {
                        viewModel.contentDescription.distinctUntilChanged().collect {
                            MobileContentDescriptionViewBinder.bind(it, view)
                        }
                    }

                    // Put the network type to the right of the bars on iOS
                    launch {
                        HenshinStatusBarStyle.style.collect { style ->
                            arrangeMobileGroup(
                                mobileGroupView = mobileGroupView,
                                originalChildren = originalMobileGroupChildren,
                                networkTypeContainer = networkTypeContainer,
                                signalGroupView = signalGroupView,
                                originalTypeMarginStart = originalTypeMarginStart,
                                originalTypeMarginEnd = originalTypeMarginEnd,
                                iosTypeStartGapPx = iosTypeStartGapPx,
                                style = style,
                            )
                        }
                    }

                    // Set the network type icon
                    launch {
                        viewModel.networkTypeIcon
                            .combine(HenshinStatusBarStyle.style) { dataTypeId, style ->
                                dataTypeId to style
                            }
                            .distinctUntilChanged()
                            .collect { (dataTypeId, style) ->
                                viewModel.verboseLogger?.logBinderReceivedNetworkTypeIcon(
                                    view,
                                    viewModel.subscriptionId,
                                    dataTypeId,
                                )
                                bindNetworkTypeView(
                                    networkTypeView,
                                    dataTypeId,
                                    style,
                                    iosNetworkTypeDrawable,
                                )
                                val tuckedInHenshin =
                                    style == StatusBarStyle.Henshin &&
                                        dataTypeId != null &&
                                        iosNetworkTypeLabels.labelFor(dataTypeId.resId) != null
                                val prevVis = networkTypeContainer.visibility
                                networkTypeContainer.visibility =
                                    if (dataTypeId != null && !tuckedInHenshin) VISIBLE else GONE

                                if (prevVis != networkTypeContainer.visibility) {
                                    view.requestLayout()
                                }
                            }
                    }

                    // Set the network type background
                    launch {
                        viewModel.networkTypeBackground.collect { background ->
                            networkTypeContainer.setBackgroundResource(background?.resId ?: 0)

                            // Tint will invert when this bit changes
                            if (background?.resId != null) {
                                networkTypeContainer.backgroundTintList =
                                    ColorStateList.valueOf(iconTint.value.tint)
                                networkTypeView.imageTintList =
                                    ColorStateList.valueOf(iconTint.value.contrast)
                            } else {
                                networkTypeView.imageTintList =
                                    ColorStateList.valueOf(iconTint.value.tint)
                            }
                        }
                    }

                    // Set the roaming indicator
                    launch {
                        viewModel.roaming.distinctUntilChanged().collect { isRoaming ->
                            if (NewStatusBarIcons.isEnabled) {
                                endSideRoamingView.isVisible = isRoaming
                            } else {
                                roamingView.isVisible = isRoaming
                                roamingSpace.isVisible = isRoaming
                            }
                        }
                    }

                    // Set the activity indicators
                    launch { viewModel.activityInVisible.collect { activityIn.isVisible = it } }

                    launch { viewModel.activityOutVisible.collect { activityOut.isVisible = it } }

                    launch {
                        viewModel.activityContainerVisible.collect {
                            activityContainer.isVisible = it
                        }
                    }

                    // Set the tint
                    launch {
                        iconTint.collect { colors ->
                            val tint = ColorStateList.valueOf(colors.tint)
                            val contrast = ColorStateList.valueOf(colors.contrast)

                            iconView.imageTintList = tint

                            // If the bg is visible, tint it and use the contrast for the fg
                            if (viewModel.networkTypeBackground.value != null) {
                                networkTypeContainer.backgroundTintList = tint
                                networkTypeView.imageTintList = contrast
                            } else {
                                networkTypeView.imageTintList = tint
                            }

                            roamingView.imageTintList = tint
                            endSideRoamingView.imageTintList = tint
                            activityIn.imageTintList = tint
                            activityOut.imageTintList = tint
                            dotView.setDecorColor(colors.tint)
                        }
                    }

                    launch { decorTint.collect { tint -> dotView.setDecorColor(tint) } }

                    try {
                        awaitCancellation()
                    } finally {
                        isCollecting = false
                        logger.logCollectionStopped(view, viewModel)
                    }
                }
            }
        }

        return object : ModernStatusBarViewBinding {
            override fun getShouldIconBeVisible(): Boolean {
                return viewModel.isVisible.value
            }

            override fun onVisibilityStateChanged(@StatusBarIconView.VisibleState state: Int) {
                visibilityState.value = state
            }

            override fun onIconTintChanged(newTint: Int, contrastTint: Int) {
                iconTint.value = MobileIconColors(tint = newTint, contrast = contrastTint)
            }

            override fun onDecorTintChanged(newTint: Int) {
                decorTint.value = newTint
            }

            override fun isCollecting(): Boolean {
                return isCollecting
            }
        }
    }
}
