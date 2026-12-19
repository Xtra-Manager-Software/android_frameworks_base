/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.statusbar

import com.android.systemui.kosmos.Kosmos
import com.android.systemui.kosmos.applicationCoroutineScope
import com.android.systemui.shared.settings.data.repository.fakeSecureSettingsRepository

val Kosmos.henshinStatusBarRepository by
    Kosmos.Fixture { HenshinStatusBarRepository(applicationCoroutineScope, fakeSecureSettingsRepository) }
