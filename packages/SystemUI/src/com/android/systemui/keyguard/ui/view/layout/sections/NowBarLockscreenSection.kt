/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.keyguard.ui.view.layout.sections

import android.content.Context
import android.view.View
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.platform.ComposeView
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.constraintlayout.widget.ConstraintSet
import androidx.constraintlayout.widget.ConstraintSet.BOTTOM
import androidx.constraintlayout.widget.ConstraintSet.END
import androidx.constraintlayout.widget.ConstraintSet.PARENT_ID
import androidx.constraintlayout.widget.ConstraintSet.START
import androidx.constraintlayout.widget.ConstraintSet.WRAP_CONTENT
import com.android.systemui.henshin.magicbar.NowBarLockscreenPill
import com.android.systemui.keyguard.shared.model.KeyguardSection
import com.android.systemui.shade.ShadeDisplayAware
import javax.inject.Inject

/**
 * Lightweight optional lockscreen section that injects a single bottom-center Now Bar pill
 * without modifying the lockscreen clock, wallpaper, shortcuts, or notification stack.
 */
class NowBarLockscreenSection
@Inject
constructor(
    @ShadeDisplayAware private val context: Context,
) : KeyguardSection() {
    private val sectionViewId = View.generateViewId()
    private var composeView: ComposeView? = null

    override fun addViews(constraintLayout: ConstraintLayout) {
        if (composeView != null) return
        composeView =
            ComposeView(constraintLayout.context).apply {
                id = sectionViewId
                setContent { NowBarLockscreenPill(isDark = isSystemInDarkTheme()) }
                constraintLayout.addView(this)
            }
    }

    override fun bindData(constraintLayout: ConstraintLayout) {
        // Bound directly to MagicBarHub.uiState in Compose.
    }

    override fun applyConstraints(constraintSet: ConstraintSet) {
        val bottomMarginPx = (88f * context.resources.displayMetrics.density).toInt()
        constraintSet.apply {
            constrainWidth(sectionViewId, ConstraintSet.MATCH_CONSTRAINT)
            constrainHeight(sectionViewId, WRAP_CONTENT)
            connect(sectionViewId, START, PARENT_ID, START, 0)
            connect(sectionViewId, END, PARENT_ID, END, 0)
            connect(sectionViewId, BOTTOM, PARENT_ID, BOTTOM, bottomMarginPx)
        }
    }

    override fun removeViews(constraintLayout: ConstraintLayout) {
        composeView?.let { constraintLayout.removeView(it) }
        composeView = null
    }
}
