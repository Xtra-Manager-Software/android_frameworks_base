/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.controls

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.dagger.qualifiers.Application
import com.android.systemui.dagger.qualifiers.Background
import com.android.systemui.henshin.glass.HenshinCards
import com.android.systemui.henshin.glass.HenshinScreenCapture
import com.android.systemui.henshin.volume.HenshinGlass
import com.android.systemui.settings.UserFileManager
import com.android.systemui.shared.settings.data.repository.SecureSettingsRepository
import com.android.systemui.user.data.repository.UserRepository
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** The style of the control center, and where its blocks are, for each user. */
@SysUISingleton
class HenshinControlsRepository
@Inject
constructor(
    @Application scope: CoroutineScope,
    @Background background: CoroutineDispatcher,
    settings: SecureSettingsRepository,
    private val files: UserFileManager,
    private val users: UserRepository,
    val screenCapture: HenshinScreenCapture,
) {
    /** Settings writes it. The other style is that of Android. */
    val isHenshin: StateFlow<Boolean> =
        settings
            .intSetting(STYLE, HENSHIN)
            .map { it == HENSHIN }
            .stateIn(scope, SharingStarted.Eagerly, true)

    val glassIntensity: StateFlow<Int> =
        settings
            .intSetting(GLASS_INTENSITY, HenshinGlass.DEFAULT_INTENSITY)
            .map { it.coerceIn(0, 100) }
            .stateIn(scope, SharingStarted.Eagerly, HenshinGlass.DEFAULT_INTENSITY)

    /**
     * The whole look of the glass. Older builds kept only [glassIntensity], so that is the
     * fallback until the style is saved once.
     */
    val glassStyle: StateFlow<GlassStyle> =
        combine(
                settings.stringSetting(GlassStyle.KEY),
                settings.intSetting(GLASS_INTENSITY, HenshinGlass.DEFAULT_INTENSITY),
            ) { text, intensity ->
                if (text.isNullOrBlank())
                    GlassStyle.Liquid.copy(blur = HenshinGlass.frost(intensity).value)
                else GlassStyle.parse(text)
            }
            .distinctUntilChanged()
            .stateIn(scope, SharingStarted.Eagerly, GlassStyle.Liquid)

    /** Whether the panels of HenshinOS are solid and not of glass. */
    val isSolid: StateFlow<Boolean> =
        settings
            .intSetting(HenshinGlass.MATERIAL, 0)
            .map { it == HenshinGlass.SOLID }
            .stateIn(scope, SharingStarted.Eagerly, false)

    private val current =
        ControlsPanel.entries.associateWith { MutableStateFlow<ControlsLayout?>(null) }

    /** Null until the user changes something. */
    fun layout(panel: ControlsPanel): StateFlow<ControlsLayout?> =
        current.getValue(panel).asStateFlow()

    init {
        // The notifications are cards of the same shape.
        scope.launch {
            combine(isHenshin, glassStyle, isSolid, ::Triple).collect {
                (isHenshin, glassStyle, isSolid) ->
                HenshinCards.setStyle(isHenshin, glassStyle, isSolid)
            }
        }
        scope.launch {
            users.selectedUserInfo
                .map { it.id }
                .distinctUntilChanged()
                .collectLatest { user ->
                    for ((panel, layout) in current) {
                        layout.value =
                            withContext(background) {
                                preferences(user).getString(panel.key, null)?.let(::parse)
                            }
                    }
                }
        }
    }

    fun save(panel: ControlsPanel, layout: ControlsLayout?) {
        current.getValue(panel).value = layout
        preferences(users.getSelectedUserInfo().id).edit {
            if (layout == null) remove(panel.key) else putString(panel.key, write(layout))
        }
    }

    private fun preferences(user: Int): SharedPreferences =
        files.getSharedPreferences(FILE, Context.MODE_PRIVATE, user)

    private fun write(layout: ControlsLayout) =
        JSONArray(
                layout.blocks.map {
                    JSONObject()
                        .put("id", it.id)
                        .put("x", it.x)
                        .put("y", it.y)
                        .put("w", it.size.width)
                        .put("h", it.size.height)
                }
            )
            .toString()

    private fun parse(text: String): ControlsLayout? =
        try {
            val array = JSONArray(text)
            val blocks =
                List(array.length()) { i ->
                    val block = array.getJSONObject(i)
                    ControlBlock(
                        block.getString("id"),
                        block.getInt("x"),
                        block.getInt("y"),
                        ControlSize(block.getInt("w"), block.getInt("h")),
                    )
                }
            ControlsLayout(blocks).withNames()
        } catch (_: JSONException) {
            null
        }

    private companion object {
        const val STYLE = "henshin_controls_style"
        const val HENSHIN = 0
        const val GLASS_INTENSITY = "henshin_glass_intensity"
        const val FILE = "henshin_controls"
    }
}
