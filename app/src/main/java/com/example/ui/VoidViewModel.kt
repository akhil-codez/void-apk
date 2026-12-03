package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AlbumCameraStateEntity
import com.example.data.local.PreferencesRepository
import com.example.data.local.VoidDatabase
import com.example.data.media.MediaDiscoveryManager
import com.example.data.media.SpatialArrangementEngine
import com.example.data.media.ThumbnailPipeline
import com.example.model.AlbumUniverse
import com.example.model.BuiltInVoidThemes
import com.example.model.ExifMetadata
import com.example.model.FolderSource
import com.example.model.MediaType
import com.example.model.SpatialCluster
import com.example.model.SpatialMediaItem
import com.example.model.VoidSettings
import com.example.model.VoidThemePreset
import com.example.spatial.FocusPhase
import com.example.spatial.GyroParallaxController
import com.example.spatial.SpatialCamera
import com.example.spatial.VoidRenderer
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class VoidUiState(
    val isLoading: Boolean = true,
    val isIndexing: Boolean = false,
    val settings: VoidSettings = BuiltInVoidThemes.AbsoluteVoid.settings,
    val allItems: List<SpatialMediaItem> = emptyList(),
    val visibleAlbumItems: List<SpatialMediaItem> = emptyList(),
    val albums: List<AlbumUniverse> = emptyList(),
    val activeAlbum: AlbumUniverse = AlbumUniverse(VoidSettings.ALBUM_ALL_ID, "All memories", 0, isVirtual = true),
    val folderSources: List<FolderSource> = emptyList(),
    val customThemes: List<VoidThemePreset> = emptyList(),
    val focusedItem: SpatialMediaItem? = null,
    val focusPhase: FocusPhase = FocusPhase.IDLE,
    val focusedExif: ExifMetadata? = null,
    val isSettingsOpen: Boolean = false,
    val isSearchOpen: Boolean = false,
    val searchQuery: String = "",
    val searchResults: List<SpatialMediaItem> = emptyList(),
    val isAlbumSheetOpen: Boolean = false,
    val isCompactBrowserOpen: Boolean = false,
    val isInfoSheetOpen: Boolean = false,
    val selectedIds: Set<String> = emptySet(),
    val isHudVisible: Boolean = true,
    val showRecenter: Boolean = false,
    val isOverviewZoom: Boolean = false,
    val overviewClusters: List<SpatialCluster> = emptyList(),
    val statusMessage: String? = null
)

class VoidViewModel(application: Application) : AndroidViewModel(application) {

    private val database = VoidDatabase.getInstance(application)
    private val mediaDao = database.mediaDao()
    private val prefsRepo = PreferencesRepository(application)
    val discoveryManager = MediaDiscoveryManager(application, mediaDao)
    val thumbnailPipeline = ThumbnailPipeline(application)

    val camera = SpatialCamera()
    val gyroController = GyroParallaxController(application)
    val renderer = VoidRenderer(
        camera = camera,
        gyroController = gyroController,
        thumbnailPipeline = thumbnailPipeline,
        onCameraIdleReport = { _, _, _, movedFromHome, overviewZoom ->
            _uiState.update { state ->
                if (state.showRecenter == movedFromHome && state.isOverviewZoom == overviewZoom) {
                    state
                } else {
                    state.copy(showRecenter = movedFromHome, isOverviewZoom = overviewZoom)
                }
            }
        }
    )

    private val _uiState = MutableStateFlow(VoidUiState())
    val uiState: StateFlow<VoidUiState> = _uiState.asStateFlow()

    private var rearrangeJob: Job? = null
    private var hudAutoHideJob: Job? = null
    private var albumTransitionJob: Job? = null

    init {
        camera.onFocusSettled = { id ->
            viewModelScope.launch {
                prefsRepo.saveLastFocusedId(id)
                val item = _uiState.value.allItems.find { it.id == id }
                _uiState.update { it.copy(focusPhase = FocusPhase.FOCUSED, focusedItem = item) }
                if (item != null) {
                    val exif = discoveryManager.loadExifMetadata(item)
                    _uiState.update { cur ->
                        if (cur.focusedItem?.id == id) cur.copy(focusedExif = exif) else cur
                    }
                }
            }
        }
        camera.onFocusReturned = {
            viewModelScope.launch {
                prefsRepo.saveLastFocusedId(null)
                _uiState.update {
                    it.copy(
                        focusPhase = FocusPhase.IDLE,
                        focusedItem = null,
                        focusedExif = null,
                        isInfoSheetOpen = false
                    )
                }
            }
        }

        viewModelScope.launch {
            val initialSettings = prefsRepo.settingsFlow.first()
            gyroController.isEnabled = initialSettings.gyroEnabled && !initialSettings.reducedMotion
            mediaDao.getCameraState(initialSettings.activeAlbumId)?.let { savedCam ->
                camera.restorePosition(savedCam.camX, savedCam.camY, savedCam.camZ)
            }
        }

        viewModelScope.launch {
            combine(
                mediaDao.observeAllMedia(),
                mediaDao.observeFolderSources(),
                prefsRepo.settingsFlow,
                prefsRepo.customThemesFlow
            ) { entities, folders, settings, customThemes ->
                Tuple4(entities, folders, settings, customThemes)
            }.collect { (entities, folders, settings, customThemes) ->
                val enabledFolders = folders.filter { it.isEnabled }.map { it.treeUri }.toSet()
                val domainAll = entities
                    .map { it.toDomain() }
                    .filter { it.folderUri == null || enabledFolders.isEmpty() || enabledFolders.contains(it.folderUri) }

                val albums = buildAlbumList(domainAll)
                val activeAlbum = albums.find { it.id == settings.activeAlbumId } ?: albums.first()
                val albumItems = filterForAlbum(domainAll, activeAlbum.id)
                val clusters = SpatialArrangementEngine.computeOverviewClusters(albumItems)

                renderer.items = albumItems
                renderer.settings = settings
                gyroController.isEnabled = settings.gyroEnabled && !settings.reducedMotion

                val query = _uiState.value.searchQuery
                val searchRes = if (query.isBlank()) emptyList() else filterSearch(domainAll, query)
                renderer.searchMatchingIds = if (_uiState.value.isSearchOpen && query.isNotBlank()) {
                    searchRes.map { it.id }.toSet()
                } else {
                    null
                }

                val currentFocusedId = _uiState.value.focusedItem?.id
                val refreshedFocused = currentFocusedId?.let { fid -> domainAll.find { it.id == fid } }

                _uiState.update { state ->
                    state.copy(
                        isLoading = false,
                        settings = settings,
                        allItems = domainAll,
                        visibleAlbumItems = albumItems,
                        albums = albums,
                        activeAlbum = activeAlbum,
                        folderSources = folders.map { it.toDomain() },
                        customThemes = customThemes,
                        focusedItem = refreshedFocused ?: state.focusedItem,
                        searchResults = searchRes,
                        overviewClusters = clusters
                    )
                }
            }
        }
    }

    fun onTapMemory(item: SpatialMediaItem?) {
        val state = _uiState.value
        if (state.selectedIds.isNotEmpty()) {
            if (item != null) {
                toggleSelection(item.id)
            } else {
                clearSelection()
            }
            return
        }

        if (item == null) {
            toggleHudVisibility()
            return
        }

        openMemoryFocus(item)
    }

    fun onLongPressMemory(item: SpatialMediaItem) {
        toggleSelection(item.id)
    }

    fun openMemoryFocus(item: SpatialMediaItem) {
        val settings = _uiState.value.settings
        _uiState.update {
            it.copy(
                focusedItem = item,
                focusPhase = if (settings.reducedMotion) FocusPhase.FOCUSED else FocusPhase.APPROACHING,
                isSearchOpen = false,
                isAlbumSheetOpen = false,
                isCompactBrowserOpen = false,
                isSettingsOpen = false
            )
        }
        renderer.searchMatchingIds = null
        camera.beginFocus(item, settings)
    }

    fun dismissFocus() {
        val settings = _uiState.value.settings
        _uiState.update { it.copy(focusPhase = FocusPhase.RETURNING, isInfoSheetOpen = false) }
        camera.beginReturnFromFocus(settings.reducedMotion)
    }

    fun navigateFocusedRelative(delta: Int) {
        val state = _uiState.value
        val current = state.focusedItem ?: return
        val list = state.visibleAlbumItems
        if (list.size <= 1) return
        val idx = list.indexOfFirst { it.id == current.id }
        if (idx < 0) return
        val nextIdx = (idx + delta + list.size) % list.size
        val nextItem = list[nextIdx]
        camera.switchFocusedTarget(nextItem, state.settings)
        _uiState.update { it.copy(focusedItem = nextItem, focusedExif = null) }
        viewModelScope.launch {
            prefsRepo.saveLastFocusedId(nextItem.id)
            val exif = discoveryManager.loadExifMetadata(nextItem)
            _uiState.update { cur ->
                if (cur.focusedItem?.id == nextItem.id) cur.copy(focusedExif = exif) else cur
            }
        }
    }

    fun recenterCamera() {
        gyroController.recenter()
        camera.recenter(_uiState.value.settings.reducedMotion)
    }

    fun travelToMemory(item: SpatialMediaItem) {
        _uiState.update { it.copy(isSearchOpen = false, isCompactBrowserOpen = false) }
        renderer.searchMatchingIds = null
        camera.travelTo(
            tx = item.worldX,
            ty = item.worldY,
            tz = item.worldZ + 3.2f,
            reducedMotion = _uiState.value.settings.reducedMotion
        )
    }

    fun travelToCluster(cluster: SpatialCluster) {
        camera.travelTo(
            tx = cluster.centerX,
            ty = cluster.centerY,
            tz = cluster.centerZ + 4.0f,
            reducedMotion = _uiState.value.settings.reducedMotion
        )
    }

    fun switchAlbum(albumId: String) {
        val currentId = _uiState.value.settings.activeAlbumId
        if (currentId == albumId) {
            _uiState.update { it.copy(isAlbumSheetOpen = false) }
            return
        }
        albumTransitionJob?.cancel()
        albumTransitionJob = viewModelScope.launch {
            mediaDao.saveCameraState(AlbumCameraStateEntity(currentId, camera.x, camera.y, camera.z))
            if (!_uiState.value.settings.reducedMotion) {
                for (step in 10 downTo 1) {
                    renderer.albumTransitionFade = step / 10f
                    delay(14)
                }
            }
            val updated = _uiState.value.settings.copy(activeAlbumId = albumId)
            prefsRepo.saveSettings(updated)
            val restored = mediaDao.getCameraState(albumId)
            if (restored != null) {
                camera.restorePosition(restored.camX, restored.camY, restored.camZ)
            } else {
                camera.restorePosition(0f, 0f, 1.6f)
            }
            _uiState.update { it.copy(isAlbumSheetOpen = false) }
            if (!_uiState.value.settings.reducedMotion) {
                for (step in 1..10) {
                    renderer.albumTransitionFade = step / 10f
                    delay(16)
                }
            } else {
                renderer.albumTransitionFade = 1f
            }
        }
    }

    fun authorizeFolderTree(treeUri: Uri) {
        viewModelScope.launch {
            val wasEmpty = _uiState.value.allItems.isEmpty()
            _uiState.update { it.copy(isIndexing = true, statusMessage = "Discovering memories…") }
            val count = discoveryManager.ingestFolderTree(treeUri, _uiState.value.settings)
            if (wasEmpty && count > 0) {
                camera.restorePosition(0f, 0f, 1.6f)
                if (_uiState.value.settings.activeAlbumId != VoidSettings.ALBUM_ALL_ID) {
                    prefsRepo.saveSettings(_uiState.value.settings.copy(activeAlbumId = VoidSettings.ALBUM_ALL_ID))
                }
            }
            _uiState.update {
                it.copy(
                    isIndexing = false,
                    statusMessage = if (count > 0) "Indexed $count memories" else "No supported media found in folder"
                )
            }
        }
    }

    fun ingestPickedMedia(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val wasEmpty = _uiState.value.allItems.isEmpty()
            _uiState.update { it.copy(isIndexing = true, statusMessage = "Placing memories in the void…") }
            val count = discoveryManager.ingestPickedUris(uris, _uiState.value.settings)
            if (wasEmpty && count > 0) {
                camera.restorePosition(0f, 0f, 1.6f)
                if (_uiState.value.settings.activeAlbumId != VoidSettings.ALBUM_ALL_ID) {
                    prefsRepo.saveSettings(_uiState.value.settings.copy(activeAlbumId = VoidSettings.ALBUM_ALL_ID))
                }
            }
            _uiState.update {
                it.copy(
                    isIndexing = false,
                    statusMessage = if (count > 0) "Added $count memories" else null
                )
            }
        }
    }

    fun refreshCollection() {
        viewModelScope.launch {
            _uiState.update { it.copy(isIndexing = true, statusMessage = "Refreshing media sources…") }
            discoveryManager.refreshFolderSources(_uiState.value.settings)
            discoveryManager.rearrangeAll(_uiState.value.settings)
            _uiState.update { it.copy(isIndexing = false, statusMessage = "Collection synchronized") }
        }
    }

    fun setFolderEnabled(treeUri: String, enabled: Boolean) {
        viewModelScope.launch {
            mediaDao.setFolderEnabled(treeUri, enabled)
        }
    }

    fun removeFolderSource(treeUri: String) {
        viewModelScope.launch {
            discoveryManager.removeFolderSource(treeUri)
        }
    }

    fun toggleFavorite(item: SpatialMediaItem) {
        viewModelScope.launch {
            mediaDao.updateFavorite(item.id, !item.isFavorite)
        }
    }

    fun setSelectedFavorite(favorite: Boolean) {
        val ids = _uiState.value.selectedIds.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            mediaDao.updateFavorites(ids, favorite)
            clearSelection()
        }
    }

    fun deleteItems(items: List<SpatialMediaItem>) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            val deleted = discoveryManager.deleteMediaItems(items)
            if (items.any { it.id == _uiState.value.focusedItem?.id }) {
                dismissFocus()
            }
            clearSelection()
            _uiState.update { it.copy(statusMessage = "Removed $deleted item(s)") }
        }
    }

    fun toggleSelection(id: String) {
        _uiState.update { state ->
            val next = if (state.selectedIds.contains(id)) state.selectedIds - id else state.selectedIds + id
            renderer.selectedIds = next
            state.copy(selectedIds = next)
        }
    }

    fun clearSelection() {
        renderer.selectedIds = emptySet()
        _uiState.update { it.copy(selectedIds = emptySet()) }
    }

    fun setSearchOpen(open: Boolean) {
        _uiState.update { state ->
            if (!open) {
                renderer.searchMatchingIds = null
                state.copy(isSearchOpen = false, searchQuery = "", searchResults = emptyList())
            } else {
                state.copy(isSearchOpen = true, isSettingsOpen = false, isAlbumSheetOpen = false)
            }
        }
    }

    fun updateSearchQuery(query: String) {
        val results = if (query.isBlank()) emptyList() else filterSearch(_uiState.value.allItems, query)
        renderer.searchMatchingIds = if (query.isBlank()) null else results.map { it.id }.toSet()
        _uiState.update { it.copy(searchQuery = query, searchResults = results) }
    }

    fun setSettingsOpen(open: Boolean) {
        _uiState.update {
            it.copy(
                isSettingsOpen = open,
                isSearchOpen = if (open) false else it.isSearchOpen,
                isAlbumSheetOpen = if (open) false else it.isAlbumSheetOpen
            )
        }
    }

    fun setAlbumSheetOpen(open: Boolean) {
        _uiState.update {
            it.copy(
                isAlbumSheetOpen = open,
                isSettingsOpen = if (open) false else it.isSettingsOpen,
                isSearchOpen = if (open) false else it.isSearchOpen
            )
        }
    }

    fun setCompactBrowserOpen(open: Boolean) {
        _uiState.update { it.copy(isCompactBrowserOpen = open, isAlbumSheetOpen = false) }
    }

    fun setInfoSheetOpen(open: Boolean) {
        _uiState.update { it.copy(isInfoSheetOpen = open) }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun toggleHudVisibility() {
        _uiState.update { it.copy(isHudVisible = !it.isHudVisible) }
        scheduleHudAutoHide()
    }

    fun revealHud() {
        _uiState.update { it.copy(isHudVisible = true) }
        scheduleHudAutoHide()
    }

    private fun scheduleHudAutoHide() {
        hudAutoHideJob?.cancel()
        if (_uiState.value.settings.autoHideInterface) {
            hudAutoHideJob = viewModelScope.launch {
                delay(4500L)
                val st = _uiState.value
                if (!st.isSettingsOpen && !st.isSearchOpen && !st.isAlbumSheetOpen &&
                    st.focusPhase == FocusPhase.IDLE && st.selectedIds.isEmpty()
                ) {
                    _uiState.update { it.copy(isHudVisible = false) }
                }
            }
        }
    }

    fun updateSettings(rearrangeRequired: Boolean = false, transform: (VoidSettings) -> VoidSettings) {
        val next = transform(_uiState.value.settings)
        renderer.settings = next
        gyroController.isEnabled = next.gyroEnabled && !next.reducedMotion
        _uiState.update { it.copy(settings = next) }
        viewModelScope.launch {
            prefsRepo.saveSettings(next)
        }
        if (rearrangeRequired) {
            rearrangeJob?.cancel()
            rearrangeJob = viewModelScope.launch {
                delay(180L)
                discoveryManager.rearrangeAll(next)
            }
        }
        scheduleHudAutoHide()
    }

    fun applyThemePreset(preset: VoidThemePreset) {
        val prev = _uiState.value.settings
        val merged = preset.settings.copy(
            activeAlbumId = prev.activeAlbumId,
            showBranding = prev.showBranding,
            showSignature = prev.showSignature,
            creatorSignature = prev.creatorSignature,
            reducedMotion = prev.reducedMotion
        )
        val arrangeChanged = merged.arrangementMode != prev.arrangementMode
        updateSettings(rearrangeRequired = arrangeChanged) { merged }
    }

    fun saveCustomTheme(name: String) {
        val cleanName = name.trim().ifBlank { "Custom Void" }
        val id = "custom_${System.currentTimeMillis()}"
        val current = _uiState.value.settings.copy(activeThemeId = id, activeThemeName = cleanName)
        val preset = VoidThemePreset(
            id = id,
            name = cleanName,
            subtitle = "Saved user universe",
            isBuiltIn = false,
            settings = current
        )
        val updatedList = _uiState.value.customThemes + preset
        viewModelScope.launch {
            prefsRepo.saveCustomThemes(updatedList)
            prefsRepo.saveSettings(current)
            _uiState.update { it.copy(statusMessage = "Saved theme \"$cleanName\"") }
        }
    }

    fun renameCustomTheme(id: String, newName: String) {
        val clean = newName.trim().ifBlank { return }
        val updated = _uiState.value.customThemes.map {
            if (it.id == id) it.copy(name = clean, settings = it.settings.copy(activeThemeName = clean))
            else it
        }
        viewModelScope.launch {
            prefsRepo.saveCustomThemes(updated)
            if (_uiState.value.settings.activeThemeId == id) {
                prefsRepo.saveSettings(_uiState.value.settings.copy(activeThemeName = clean))
            }
        }
    }

    fun duplicateTheme(preset: VoidThemePreset) {
        val id = "custom_${System.currentTimeMillis()}"
        val copyName = "${preset.name} Copy"
        val duplicated = preset.copy(
            id = id,
            name = copyName,
            subtitle = "Duplicated preset",
            isBuiltIn = false,
            settings = preset.settings.copy(activeThemeId = id, activeThemeName = copyName)
        )
        viewModelScope.launch {
            prefsRepo.saveCustomThemes(_uiState.value.customThemes + duplicated)
            _uiState.update { it.copy(statusMessage = "Duplicated \"$copyName\"") }
        }
    }

    fun deleteCustomTheme(id: String) {
        val updated = _uiState.value.customThemes.filterNot { it.id == id }
        viewModelScope.launch {
            prefsRepo.saveCustomThemes(updated)
            if (_uiState.value.settings.activeThemeId == id) {
                applyThemePreset(BuiltInVoidThemes.AbsoluteVoid)
            }
        }
    }

    fun resetToDefaultTheme() {
        val activeAlbum = _uiState.value.settings.activeAlbumId
        val def = BuiltInVoidThemes.AbsoluteVoid.settings.copy(activeAlbumId = activeAlbum)
        updateSettings(rearrangeRequired = true) { def }
        _uiState.update { it.copy(statusMessage = "Reset to Absolute Void") }
    }

    fun exportCurrentThemeJson(): String {
        val s = _uiState.value.settings
        val preset = VoidThemePreset(
            id = s.activeThemeId,
            name = s.activeThemeName,
            subtitle = "Exported VOID configuration",
            isBuiltIn = false,
            settings = s
        )
        return preset.toJsonString()
    }

    fun importThemeJson(rawJson: String): Boolean {
        val parsed = VoidThemePreset.fromJsonString(rawJson) ?: return false
        val uniqueId = "imported_${System.currentTimeMillis()}"
        val imported = parsed.copy(
            id = uniqueId,
            isBuiltIn = false,
            settings = parsed.settings.copy(activeThemeId = uniqueId)
        )
        viewModelScope.launch {
            prefsRepo.saveCustomThemes(_uiState.value.customThemes + imported)
            applyThemePreset(imported)
            _uiState.update { it.copy(statusMessage = "Imported \"${imported.name}\"") }
        }
        return true
    }

    fun persistActiveCameraPosition() {
        val albumId = _uiState.value.settings.activeAlbumId
        viewModelScope.launch {
            mediaDao.saveCameraState(AlbumCameraStateEntity(albumId, camera.x, camera.y, camera.z))
        }
    }

    fun clearThumbnailCache() {
        thumbnailPipeline.trimMemory()
        _uiState.update { it.copy(statusMessage = "Cleared thumbnail memory cache") }
    }

    private fun buildAlbumList(items: List<SpatialMediaItem>): List<AlbumUniverse> {
        val all = AlbumUniverse(VoidSettings.ALBUM_ALL_ID, "All memories", items.size, isVirtual = true)
        val favCount = items.count { it.isFavorite }
        val vidCount = items.count { it.mediaType == MediaType.VIDEO }

        val dynamicAlbums = items
            .groupBy { it.albumId to it.albumName }
            .map { (key, list) ->
                AlbumUniverse(
                    id = key.first,
                    name = key.second,
                    count = list.size,
                    folderUri = list.firstOrNull()?.folderUri,
                    isVirtual = false
                )
            }
            .sortedByDescending { it.count }

        return buildList {
            add(all)
            if (favCount > 0) {
                add(AlbumUniverse(VoidSettings.ALBUM_FAVORITES_ID, "Favorites", favCount, isVirtual = true))
            }
            if (vidCount > 0) {
                add(AlbumUniverse(VoidSettings.ALBUM_VIDEOS_ID, "Videos", vidCount, isVirtual = true))
            }
            addAll(dynamicAlbums)
        }
    }

    private fun filterForAlbum(items: List<SpatialMediaItem>, albumId: String): List<SpatialMediaItem> =
        when (albumId) {
            VoidSettings.ALBUM_ALL_ID -> items
            VoidSettings.ALBUM_FAVORITES_ID -> items.filter { it.isFavorite }
            VoidSettings.ALBUM_VIDEOS_ID -> items.filter { it.mediaType == MediaType.VIDEO }
            else -> items.filter { it.albumId == albumId }
        }

    private fun filterSearch(items: List<SpatialMediaItem>, query: String): List<SpatialMediaItem> {
        val q = query.trim().lowercase(Locale.getDefault())
        if (q.isEmpty()) return emptyList()
        val dateFmt = SimpleDateFormat("yyyy MMM MMMM dd", Locale.getDefault())
        return items.filter { item ->
            item.displayName.lowercase(Locale.getDefault()).contains(q) ||
                item.albumName.lowercase(Locale.getDefault()).contains(q) ||
                item.mimeType.lowercase(Locale.getDefault()).contains(q) ||
                (q == "video" || q == "videos") && item.mediaType == MediaType.VIDEO ||
                (q == "photo" || q == "image") && item.mediaType == MediaType.IMAGE ||
                (q == "favorite" || q == "favorites" || q == "fav") && item.isFavorite ||
                dateFmt.format(Date(item.dateTakenMs)).lowercase(Locale.getDefault()).contains(q)
        }
    }

    private data class Tuple4<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
}
