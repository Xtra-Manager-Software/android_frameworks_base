/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.controls

/** The panels with blocks. The user arranges each of them by itself. */
enum class ControlsPanel(
    /** The name, under which the layout is saved. */
    val key: String,
    /** The layout until the user changes it. */
    val start: ControlsLayout,
) {
    /** The control center beside the panel with the notifications. */
    SEPARATE("grid", ControlsLayout.START),
    /** The one panel, which has the notifications too. */
    COMBINED("combined", ControlsLayout.LIST),
}
