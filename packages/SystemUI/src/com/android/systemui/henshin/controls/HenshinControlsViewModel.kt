/*
 * SPDX-FileCopyrightText: 2026 Gustyx-Power
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.henshin.controls

import android.media.AudioManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import com.android.settingslib.volume.shared.model.AudioStream
import com.android.systemui.animation.Expandable
import com.android.systemui.brightness.ui.viewmodel.BrightnessSliderViewModel
import com.android.systemui.lifecycle.HydratedActivatable
import com.android.systemui.media.remedia.ui.viewmodel.MediaViewModel
import com.android.systemui.plugins.qs.QSTile
import com.android.systemui.qs.panels.ui.viewmodel.EditModeViewModel
import com.android.systemui.qs.panels.ui.viewmodel.TileViewModel
import com.android.systemui.qs.pipeline.domain.interactor.CurrentTilesInteractor
import com.android.systemui.qs.pipeline.domain.model.TileModel
import com.android.systemui.qs.pipeline.shared.TileSpec
import com.android.systemui.statusbar.NotificationShadeWindowController
import com.android.systemui.volume.panel.component.volume.slider.ui.viewmodel.AudioStreamSliderViewModel
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The blocks of the control center and what is in them. */
class HenshinControlsViewModel
@AssistedInject
constructor(
    @Assisted scope: CoroutineScope,
    @Assisted private val panel: ControlsPanel,
    private val repository: HenshinControlsRepository,
    private val tilesInteractor: CurrentTilesInteractor,
    brightnessFactory: BrightnessSliderViewModel.Factory,
    volumeFactory: AudioStreamSliderViewModel.Factory,
    val mediaFactory: MediaViewModel.Factory,
    val editMode: EditModeViewModel,
    private val window: NotificationShadeWindowController,
) : HydratedActivatable() {

    /** Tiles of the card with the connections, which the user does not have as a tile. */
    private val extra = mutableStateMapOf<String, QSTile>()
    private val extraExpandable = Expandable(mutableSetOf())

    private val tiles: Map<String, TileViewModel> by
        tilesInteractor.currentTiles
            .map { tiles ->
                tiles.associate { it.spec.spec to TileViewModel(it.tile, it.spec, it.expandable) }
            }
            .hydratedStateOf(
                initialValue =
                    tilesInteractor.currentTiles.value.associate {
                        it.spec.spec to TileViewModel(it.tile, it.spec, it.expandable)
                    }
            )

    /** Tiles, which the user removed here, until they are gone everywhere. */
    private val leaving = MutableStateFlow(emptySet<String>())

    val layout: ControlsLayout by
        combine(repository.layout(panel), tilesInteractor.currentTiles, leaving) {
                saved,
                tiles,
                leaving ->
                arrange(saved, tiles, leaving)
            }
            .hydratedStateOf(
                initialValue =
                    arrange(
                        repository.layout(panel).value,
                        tilesInteractor.currentTiles.value,
                        emptySet(),
                    )
            )

    val brightness = brightnessFactory.create(supportsMirroring = false)

    val volume =
        volumeFactory.create(
            AudioStreamSliderViewModel.FactoryAudioStreamWrapper(
                AudioStream(AudioManager.STREAM_MUSIC)
            ),
            scope,
        )

    fun tile(spec: String): TileViewModel? =
        tiles[spec]
            ?: extra[spec]?.let { TileViewModel(it, TileSpec.create(spec), extraExpandable) }

    /** What is in the card with the connections. The first two have a name. */
    val links: List<TileViewModel>
        get() = LINKS.mapNotNull { specs -> specs.firstNotNullOfOrNull(::tile) }

    val wifi: TileViewModel?
        get() = link(0)

    val bluetooth: TileViewModel?
        get() = link(1)

    val cellular: TileViewModel?
        get() = link(3)

    private fun link(index: Int) = LINKS[index].firstNotNullOfOrNull(::tile)

    /** The first tiles, for the small part of the one panel. */
    val firstTiles: List<TileViewModel>
        get() = layout.tiles.filter { it !in IN_LINKS }.mapNotNull(::tile).take(FIRST)

    override suspend fun onActivated() {
        coroutineScope {
            launch { brightness.activate() }
            launch {
                tilesInteractor.currentTiles.collect { current ->
                    val specs = current.map { it.spec.spec }
                    leaving.update { gone -> gone.filterTo(mutableSetOf()) { it in specs } }
                    for (choice in LINKS) {
                        if (choice.none { it in specs || it in extra }) create(choice)
                    }
                    for (spec in extra.keys.filter { it in specs }) extra.remove(spec)?.destroy()
                }
            }
        }
    }

    override suspend fun onDeactivated() {
        extra.values.forEach { it.destroy() }
        extra.clear()
    }

    private val history = mutableStateListOf<Pair<ControlsLayout, List<TileSpec>>>()

    val canUndo: Boolean
        get() = history.isNotEmpty()

    /** Takes effect at once, also behind the editor. */
    fun change(layout: ControlsLayout) {
        if (layout == this.layout) return
        record()
        repository.save(panel, layout)
    }

    fun remove(id: String) {
        record()
        val rest = layout.removed(id)
        if (id !in ControlsLayout.SPECIAL) {
            leaving.update { it + id }
            tilesInteractor.removeTiles(listOf(TileSpec.create(id)))
        }
        repository.save(panel, rest)
    }

    fun add(id: String) {
        record()
        repository.save(panel, layout.added(id))
        if (id !in ControlsLayout.SPECIAL) tilesInteractor.addTile(TileSpec.create(id))
    }

    fun undo() {
        val (layout, tiles) = history.removeLastOrNull() ?: return
        if (tiles != tilesInteractor.currentTilesSpecs) tilesInteractor.setTiles(tiles)
        repository.save(panel, layout)
    }

    /** The places of the beginning. The tiles stay. */
    fun reset() {
        record()
        repository.save(panel, null)
    }

    /** Whether the card with the connections already has this tile. */
    fun isInLinks(spec: String) = layout[ControlsLayout.LINKS] != null && spec in IN_LINKS

    /** The panels take no text otherwise. */
    fun setTyping(isTyping: Boolean) = window.onRemoteInputActive(isTyping)

    private fun record() {
        history += layout to tilesInteractor.currentTilesSpecs
    }

    private fun arrange(saved: ControlsLayout?, tiles: List<TileModel>, leaving: Set<String>) =
        (saved ?: panel.start).withTiles(tiles.map { it.spec.spec } - leaving, IN_LINKS)

    private fun create(choice: List<String>) {
        for (spec in choice) {
            val tile = tilesInteractor.createTileSync(TileSpec.create(spec)) ?: continue
            if (tile.isAvailable) {
                tile.tileSpec = spec
                extra[spec] = tile
                return
            }
            tile.destroy()
        }
    }

    @AssistedFactory
    interface Factory {
        fun create(scope: CoroutineScope, panel: ControlsPanel): HenshinControlsViewModel
    }

    companion object {
        private const val FIRST = 5

        /** The first of each line, which this phone has. */
        private val LINKS =
            listOf(
                listOf("wifi", "internet"),
                listOf("bt"),
                listOf("airplane"),
                listOf("cell"),
                listOf("hotspot"),
            )
        private val IN_LINKS = LINKS.flatten().toSet()
    }
}
