package com.example.appdrawer.ui

import android.app.Application
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.appdrawer.data.AppRepository
import com.example.appdrawer.data.DrawerStorage
import com.example.appdrawer.model.AppEntry
import com.example.appdrawer.model.AppFolder
import com.example.appdrawer.model.DrawerItem
import com.example.appdrawer.model.DrawerSettings
import com.example.appdrawer.model.FolderPlacement
import com.example.appdrawer.model.LaunchRecord
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.Collator
import java.util.UUID

sealed interface DrawerDialog {
    data class CreateFolder(val initialAppKeys: Set<String> = emptySet()) : DrawerDialog
    data class EditFolderApps(val folderId: String) : DrawerDialog
    data class RenameFolder(val folderId: String) : DrawerDialog
    data class AppOptions(val app: AppEntry, val containingFolderId: String?) : DrawerDialog
    data class FolderOptions(val folder: AppFolder) : DrawerDialog
    data class PickFolderForApp(val app: AppEntry, val currentFolderId: String?) : DrawerDialog
    data object Settings : DrawerDialog
}

@Immutable
data class DrawerUiState(
    val isLoading: Boolean = true,
    val allApps: List<AppEntry> = emptyList(),
    val folders: List<AppFolder> = emptyList(),
    val settings: DrawerSettings = DrawerSettings(),
    val searchQuery: String = "",
    val suggestedApps: List<AppEntry> = emptyList(),
    val drawerItems: List<DrawerItem> = emptyList(),
    val searchResults: List<DrawerItem> = emptyList(),
    val letterIndexMap: Map<Char, Int> = emptyMap(),
    val openFolderId: String? = null,
    val activeDialog: DrawerDialog? = null
) {
    val isSearching: Boolean
        get() = searchQuery.isNotBlank()

    val openFolderItem: DrawerItem.Folder?
        get() {
            val id = openFolderId ?: return null
            val folder = folders.firstOrNull { it.id == id } ?: return null
            val appsByKey = allApps.associateBy { it.key }
            return DrawerItem.Folder(
                folder = folder,
                apps = folder.appKeys.mapNotNull { appsByKey[it] }
            )
        }
}

class DrawerViewModel(application: Application) : AndroidViewModel(application) {

    val repository = AppRepository(application)
    private val storage = DrawerStorage(application)

    private var launchRecords: MutableMap<String, LaunchRecord> =
        storage.loadLaunchRecords().toMutableMap()

    private val _uiState = MutableStateFlow(
        DrawerUiState(
            folders = storage.loadFolders(),
            settings = storage.loadSettings()
        )
    )
    val uiState: StateFlow<DrawerUiState> = _uiState.asStateFlow()

    init {
        refreshApps()
    }

    fun refreshApps(clearIcons: Boolean = false) {
        viewModelScope.launch {
            if (clearIcons) {
                repository.clearIconCache()
            }
            val apps = repository.loadInstalledApps()
            _uiState.update { state ->
                recompute(state.copy(isLoading = false, allApps = apps))
            }
        }
    }

    fun onSearchQueryChange(query: String) {
        _uiState.update { state ->
            recompute(state.copy(searchQuery = query, openFolderId = null))
        }
    }

    fun clearSearch() {
        onSearchQueryChange("")
    }

    fun launchApp(app: AppEntry) {
        if (repository.launchApp(app)) {
            val now = System.currentTimeMillis()
            val previous = launchRecords[app.key]
            launchRecords[app.key] = LaunchRecord(
                appKey = app.key,
                count = (previous?.count ?: 0) + 1,
                lastLaunchedAt = now
            )
            storage.saveLaunchRecords(launchRecords)
            _uiState.update { state ->
                recompute(
                    state.copy(
                        searchQuery = "",
                        openFolderId = null,
                        activeDialog = null
                    )
                )
            }
        }
    }

    fun launchTopSearchMatch() {
        val state = _uiState.value
        if (!state.isSearching) return
        val firstApp = state.searchResults.firstOrNull { it is DrawerItem.App } as? DrawerItem.App
        if (firstApp != null) {
            launchApp(firstApp.entry)
            return
        }
        val firstFolder =
            state.searchResults.firstOrNull { it is DrawerItem.Folder } as? DrawerItem.Folder
        if (firstFolder != null) {
            openFolder(firstFolder.folder.id)
        }
    }

    fun openAppInfo(app: AppEntry) {
        dismissDialog()
        repository.openAppInfo(app.packageName)
    }

    fun uninstallApp(app: AppEntry) {
        dismissDialog()
        repository.uninstallApp(app.packageName)
    }

    fun openFolder(folderId: String) {
        _uiState.update { it.copy(openFolderId = folderId, activeDialog = null) }
    }

    fun closeFolder() {
        _uiState.update { it.copy(openFolderId = null) }
    }

    fun showDialog(dialog: DrawerDialog) {
        _uiState.update { it.copy(activeDialog = dialog) }
    }

    fun dismissDialog() {
        _uiState.update { it.copy(activeDialog = null) }
    }

    fun createFolder(name: String, appKeys: List<String>) {
        val trimmed = name.trim().ifEmpty { "Folder" }
        val newFolder = AppFolder(
            id = UUID.randomUUID().toString(),
            name = trimmed,
            appKeys = appKeys.distinct()
        )
        val updatedFolders = _uiState.value.folders + newFolder
        persistFolders(updatedFolders)
        _uiState.update { state ->
            recompute(
                state.copy(
                    folders = updatedFolders,
                    activeDialog = null
                )
            )
        }
    }

    fun renameFolder(folderId: String, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        val updatedFolders = _uiState.value.folders.map { folder ->
            if (folder.id == folderId) folder.copy(name = trimmed) else folder
        }
        persistFolders(updatedFolders)
        _uiState.update { state ->
            recompute(
                state.copy(
                    folders = updatedFolders,
                    activeDialog = null
                )
            )
        }
    }

    fun updateFolderApps(folderId: String, appKeys: List<String>) {
        val updatedFolders = _uiState.value.folders.map { folder ->
            if (folder.id == folderId) folder.copy(appKeys = appKeys.distinct()) else folder
        }
        persistFolders(updatedFolders)
        _uiState.update { state ->
            recompute(
                state.copy(
                    folders = updatedFolders,
                    activeDialog = null
                )
            )
        }
    }

    fun addOrMoveAppToFolder(
        appKey: String,
        targetFolderId: String,
        sourceFolderId: String? = null
    ) {
        val updatedFolders = _uiState.value.folders.map { folder ->
            when {
                folder.id == targetFolderId -> {
                    if (appKey in folder.appKeys) folder
                    else folder.copy(appKeys = folder.appKeys + appKey)
                }

                sourceFolderId != null && folder.id == sourceFolderId -> {
                    folder.copy(appKeys = folder.appKeys.filterNot { it == appKey })
                }

                else -> folder
            }
        }
        persistFolders(updatedFolders)
        _uiState.update { state ->
            recompute(
                state.copy(
                    folders = updatedFolders,
                    activeDialog = null
                )
            )
        }
    }

    fun removeAppFromFolder(appKey: String, folderId: String) {
        val updatedFolders = _uiState.value.folders.map { folder ->
            if (folder.id == folderId) {
                folder.copy(appKeys = folder.appKeys.filterNot { it == appKey })
            } else {
                folder
            }
        }
        persistFolders(updatedFolders)
        _uiState.update { state ->
            recompute(
                state.copy(
                    folders = updatedFolders,
                    activeDialog = null
                )
            )
        }
    }

    fun deleteFolder(folderId: String) {
        val updatedFolders = _uiState.value.folders.filterNot { it.id == folderId }
        persistFolders(updatedFolders)
        _uiState.update { state ->
            recompute(
                state.copy(
                    folders = updatedFolders,
                    openFolderId = if (state.openFolderId == folderId) null else state.openFolderId,
                    activeDialog = null
                )
            )
        }
    }

    fun updateSettings(transform: (DrawerSettings) -> DrawerSettings) {
        val updated = transform(_uiState.value.settings)
        storage.saveSettings(updated)
        _uiState.update { state ->
            recompute(state.copy(settings = updated))
        }
    }

    private fun persistFolders(folders: List<AppFolder>) {
        storage.saveFolders(folders)
    }

    private fun recompute(state: DrawerUiState): DrawerUiState {
        val appsByKey = state.allApps.associateBy { it.key }
        val collator = Collator.getInstance().apply {
            strength = Collator.PRIMARY
        }

        // Suggested apps: top N recently/frequently launched apps
        val suggested = if (state.settings.showSuggestions) {
            launchRecords.values
                .asSequence()
                .filter { it.appKey in appsByKey }
                .sortedWith(
                    compareByDescending<LaunchRecord> { recencyFrequencyScore(it) }
                        .thenByDescending { it.lastLaunchedAt }
                )
                .take(state.settings.columns)
                .mapNotNull { appsByKey[it.appKey] }
                .toList()
        } else {
            emptyList()
        }

        // Folder items with their resolved installed apps (sorted alphabetically inside folder)
        val folderItems = state.folders.map { folder ->
            val resolvedApps = folder.appKeys
                .mapNotNull { appsByKey[it] }
                .sortedWith { a, b -> collator.compare(a.label, b.label) }
            DrawerItem.Folder(folder = folder, apps = resolvedApps)
        }.sortedWith { a, b -> collator.compare(a.displayLabel, b.displayLabel) }

        val folderedKeys = if (state.settings.hideAppsInFolders) {
            state.folders.flatMap { it.appKeys }.toHashSet()
        } else {
            emptySet()
        }

        val standaloneAppItems = state.allApps
            .filterNot { it.key in folderedKeys }
            .map { DrawerItem.App(it) }

        val mainItems: List<DrawerItem> = when (state.settings.folderPlacement) {
            FolderPlacement.TOP -> folderItems + standaloneAppItems
            FolderPlacement.ALPHABETICAL -> (folderItems + standaloneAppItems).sortedWith { a, b ->
                val cmp = collator.compare(a.displayLabel, b.displayLabel)
                if (cmp != 0) cmp else a.itemKey.compareTo(b.itemKey)
            }
        }

        // Compute letter -> index map for the alphabetical fast scroller.
        // If folders are pinned at top, map '★' to index 0 and A-Z to the alphabetical section.
        val letterMap = LinkedHashMap<Char, Int>()
        val hasTopFolders =
            state.settings.folderPlacement == FolderPlacement.TOP && folderItems.isNotEmpty()
        if (hasTopFolders) {
            letterMap['★'] = 0
        }
        val alphaStartIndex = if (hasTopFolders) folderItems.size else 0
        for (index in alphaStartIndex until mainItems.size) {
            val letter = mainItems[index].sortLetter
            letterMap.putIfAbsent(letter, index)
        }

        // Search results: search ALL apps (even those in folders) and folders
        val query = state.searchQuery.trim()
        val searchResults = if (query.isEmpty()) {
            emptyList()
        } else {
            val matchingFolders = folderItems.filter {
                it.displayLabel.contains(query, ignoreCase = true)
            }
            val matchingApps = state.allApps
                .filter {
                    it.label.contains(query, ignoreCase = true) ||
                        it.packageName.contains(query, ignoreCase = true)
                }
                .sortedWith(
                    compareByDescending<AppEntry> { it.label.startsWith(query, ignoreCase = true) }
                        .thenComparator { a, b -> collator.compare(a.label, b.label) }
                )
                .map { DrawerItem.App(it) }
            // Put matching apps first so pressing Enter/Search launches the top app immediately
            matchingApps + matchingFolders
        }

        return state.copy(
            suggestedApps = suggested,
            drawerItems = mainItems,
            searchResults = searchResults,
            letterIndexMap = letterMap
        )
    }

    private fun recencyFrequencyScore(record: LaunchRecord): Double {
        val ageHours =
            ((System.currentTimeMillis() - record.lastLaunchedAt).coerceAtLeast(0L)) / 3_600_000.0
        val recencyBoost = 10.0 / (1.0 + ageHours / 12.0)
        return recencyBoost + kotlin.math.ln(record.count.toDouble() + 1.0) * 3.0
    }
}
