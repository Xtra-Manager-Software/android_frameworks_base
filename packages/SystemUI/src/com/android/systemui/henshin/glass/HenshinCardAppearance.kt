/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.glass

import com.android.systemui.henshin.controls.GlassStyle

/** The style inputs which can make a notification card draw differently. */
internal data class HenshinCardAppearance(
    val isOn: Boolean = false,
    val style: GlassStyle = GlassStyle.Liquid,
    val isSolid: Boolean = false,
) {
    /** Returns this instance when a settings emission would not change any card. */
    fun update(isOn: Boolean, style: GlassStyle, isSolid: Boolean): HenshinCardAppearance {
        val solid = isOn && isSolid
        if (this.isOn == isOn && this.style == style && this.isSolid == solid) return this
        return copy(isOn = isOn, style = style, isSolid = solid)
    }
}
