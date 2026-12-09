package io.github.ghostedlol.ultilauncher.ui.surface

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.ghostedlol.ultilauncher.data.quick.QuickKind
import io.github.ghostedlol.ultilauncher.data.quick.QuickOutcome
import io.github.ghostedlol.ultilauncher.data.quick.QuickSettings
import io.github.ghostedlol.ultilauncher.data.quick.QuickState
import io.github.ghostedlol.ultilauncher.data.secrets.SecretKeys
import io.github.ghostedlol.ultilauncher.data.secrets.SecretStore
import io.github.ghostedlol.ultilauncher.data.surface.GridRect
import io.github.ghostedlol.ultilauncher.data.surface.SurfaceEngine
import io.github.ghostedlol.ultilauncher.data.surface.SurfaceId
import io.github.ghostedlol.ultilauncher.data.surface.SurfaceItem
import io.github.ghostedlol.ultilauncher.data.surface.SurfaceRepository
import io.github.ghostedlol.ultilauncher.data.surface.SurfaceSpec
import io.github.ghostedlol.ultilauncher.data.surface.WorkspaceEngine
import io.github.ghostedlol.ultilauncher.data.tiles.TileSize
import io.github.ghostedlol.ultilauncher.data.tiles.TileConfig
import io.github.ghostedlol.ultilauncher.data.tiles.TileType
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Edits any surface through the engine, plus the shade's live system state. Home keeps using
 * `HomeViewModel` for its list edits; this adds drag-and-drop drops, moves between surfaces
 * and everything the shade needs.
 */
@HiltViewModel
class SurfaceViewModel @Inject constructor(
    private val surfaces: SurfaceRepository,
    private val quickSettings: QuickSettings,
    secrets: SecretStore,
) : ViewModel() {

    /** Null while the layout loads. */
    val shade: StateFlow<List<SurfaceItem>?> = surfaces.layout(SurfaceId.SHADE).stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Null while the layout loads. */
    val workspace: StateFlow<List<SurfaceItem>?> = surfaces.layout(SurfaceId.WORKSPACE).stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val quick: StateFlow<QuickState> = quickSettings.state.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), QuickState())

    val hasClaudeKey: StateFlow<Boolean> = secrets.keys.map { SecretKeys.ANTHROPIC_API_KEY in it }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages

    private fun update(surface: SurfaceId, transform: (List<SurfaceItem>) -> List<SurfaceItem>) {
        viewModelScope.launch { surfaces.update(surface, transform) }
    }

    /** A drag-and-drop landed [id] on [target] (already snapped). */
    fun move(surface: SurfaceId, id: String, target: GridRect) =
        update(surface) { SurfaceEngine.moveTo(it, id, target, SurfaceSpec.forId(surface)) }

    fun shift(surface: SurfaceId, id: String, by: Int) =
        update(surface) { SurfaceEngine.shift(it, id, by, SurfaceSpec.forId(surface)) }

    fun cycleSize(surface: SurfaceId, id: String) =
        update(surface) { SurfaceEngine.cycleSize(it, id, SurfaceSpec.forId(surface)) }

    fun remove(surface: SurfaceId, id: String) =
        if (surface == SurfaceId.WORKSPACE) {
            update(surface) { WorkspaceEngine.remove(it, id) }
        } else {
            update(surface) { SurfaceEngine.remove(it, id, SurfaceSpec.forId(surface)) }
        }

    fun addTile(surface: SurfaceId, type: TileType) {
        update(surface) {
            val tile = TileConfig.new(type)
            if (surface == SurfaceId.WORKSPACE) WorkspaceEngine.addWithPairings(it, tile) else SurfaceEngine.add(it, tile, SurfaceSpec.forId(surface))
        }
        _messages.tryEmit("Added ${type.label} at the bottom")
    }

    fun setSettings(surface: SurfaceId, id: String, values: Map<String, String>) =
        update(surface) { items -> items.map { if (it.id == id) it.copy(tile = it.tile.copy(settings = it.tile.settings + values)) else it } }

    // Workspace windows

    fun resizeTo(surface: SurfaceId, id: String, size: TileSize) =
        update(surface) { SurfaceEngine.resize(it, id, size, SurfaceSpec.forId(surface)) }

    /** Any size in grid cells. */
    fun resizeTo(surface: SurfaceId, id: String, size: io.github.ghostedlol.ultilauncher.data.surface.TileFootprint) =
        update(surface) { SurfaceEngine.resizeTo(it, id, size.cols, size.rows, SurfaceSpec.forId(surface)) }

    fun minimiseWindow(id: String) = update(SurfaceId.WORKSPACE) { WorkspaceEngine.minimise(it, id) }

    /** Restores [id] (from its chip or menu) together with its related tiles. */
    fun openWindow(id: String) = update(SurfaceId.WORKSPACE) { WorkspaceEngine.open(it, id) }

    fun focusWindow(id: String) = update(SurfaceId.WORKSPACE) { SurfaceEngine.bringToFront(it, id) }

    fun setRelated(id: String, related: Collection<String>) =
        update(SurfaceId.WORKSPACE) { WorkspaceEngine.setRelated(it, id, related) }

    fun resetShade() {
        viewModelScope.launch { surfaces.reset(SurfaceId.SHADE) }
    }

    /** Hands a tile to another surface; it keeps its id and settings. */
    fun moveToSurface(from: SurfaceId, to: SurfaceId, id: String) {
        viewModelScope.launch {
            if (surfaces.moveToSurface(from, to, id)) _messages.tryEmit("Moved to ${to.label}")
        }
    }

    // Shade controls

    fun toggle(kind: QuickKind) {
        when (val outcome = quickSettings.toggle(kind)) {
            QuickOutcome.Toggled -> Unit
            is QuickOutcome.OpenedSettings -> _messages.tryEmit(outcome.message)
            is QuickOutcome.NeedsGrant -> _messages.tryEmit(outcome.message)
            is QuickOutcome.Unavailable -> _messages.tryEmit(outcome.message)
        }
    }

    /** Returns false if "Modify system settings" isn't granted (the caller falls back to the window). */
    fun setSystemBrightness(fraction: Float): Boolean = quickSettings.setSystemBrightness(fraction)

    fun canWriteSettings() = quickSettings.canWriteSettings()

    fun allowSystemBrightness() {
        quickSettings.requestWriteSettings()
        _messages.tryEmit("Allow \"Modify system settings\" for UltiLauncher to keep brightness after the shade closes")
    }

    fun message(text: String) {
        _messages.tryEmit(text)
    }
}
