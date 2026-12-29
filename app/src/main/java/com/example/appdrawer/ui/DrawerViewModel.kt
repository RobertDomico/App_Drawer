package com.example.appdrawer.ui

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.appdrawer.data.AppRepository
import com.example.appdrawer.data.DrawerBackup
import com.example.appdrawer.data.DrawerBackupCodec
import com.example.appdrawer.data.DrawerStorage
import com.example.appdrawer.data.NotificationBadgeStore
import com.example.appdrawer.data.StockDrawerInterceptorStore
import com.example.appdrawer.model.AppEntry
import com.example.appdrawer.model.AppFolder
import com.example.appdrawer.model.DrawerItem
import com.example.appdrawer.model.DrawerSettings
import com.example.appdrawer.model.FolderPlacement
import com.example.appdrawer.model.LaunchRecord
import com.example.appdrawer.model.isRecentlyInstalledApp
import com.example.appdrawer.model.searchMatchRank
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.text.Collator
import java.util.UUID

sealed interface DrawerDialog {
    data class CreateFolder(val initialAppKeys: Set<String> = emptySet()) : DrawerDialog
    data class EditFolderApps(val folderId: String) : DrawerDialog
    data class RenameFolder(val folderId: String) : DrawerDialog
    data class AppOptions(val app: AppEntry, val containingFolderId: String?) : DrawerDialog
    data class FolderOptions(val folder: AppFolder) : DrawerDialog
    data class PickFolderForApp(val app: AppEntry, val currentFolderId: String?) : DrawerDialog
    data object HiddenApps : DrawerDialog
    data object Settings : DrawerDialog
    data object ConfirmEnableStockDrawerOverride : DrawerDialog
    data class ConfirmImportBackup(val backup: DrawerBackup) : DrawerDialog
}

@Immutable
data class DrawerUiState(
    val isLoading: Boolean = true,
    val allApps: List<AppEntry> = emptyList(),
    val folders: List<AppFolder> = emptyList(),
    val hiddenAppKeys: Set<String> = emptySet(),
    val settings: DrawerSettings = DrawerSettings(),
    val searchQuery: String = "",
    val suggestedApps: List<AppEntry> = emptyList(),
    val drawerItems: List<DrawerItem> = emptyList(),
    val searchResults: List<DrawerItem> = emptyList(),
    val letterIndexMap: Map<Char, Int> = emptyMap(),
    val openFolderId: String? = null,
    val openFolderInitiallyEditingName: Boolean = false,
    val activeDialog: DrawerDialog? = null,
    val newAppKeys: Set<String> = emptySet(),
    val notificationCounts: Map<String, Int> = emptyMap(),
    val hasNotificationAccess: Boolean = false,
    val hasAccessibilityAccess: Boolean = false,
) {
    val isSearching: Boolean
        get() = searchQuery.isNotBlank()

    val activeNotificationCounts: Map<String, Int>
        get() = if (settings.showNotificationDots && hasNotificationAccess) {
            notificationCounts
        } else {
            emptyMap()
        }

    val visibleApps: List<AppEntry>
        get() = allApps.filterNot { it.key in hiddenAppKeys }

    val hiddenAppCount: Int
        get() = allApps.count { it.key in hiddenAppKeys }

    val openFolderItem: DrawerItem.Folder?
        get() {
            val id = openFolderId ?: return null
            val folder = folders.firstOrNull { it.id == id } ?: return null
            val appsByKey = allApps.associateBy { it.key }
            return DrawerItem.Folder(
                folder = folder,
                apps = folder.appKeys
                    .asSequence()
                    .filterNot { it in hiddenAppKeys }
                    .mapNotNull { appsByKey[it] }
                    .toList(),
            )
        }
}

class DrawerViewModel(application: Application) : AndroidViewModel(application) {

    val repository = AppRepository(application)
    private val storage = DrawerStorage(application)

    private var launchRecords: MutableMap<String, LaunchRecord> =
        storage.loadLaunchRecords().toMutableMap()

    private var observedDataVersion: Long = DrawerStorage.dataVersion.value

    private val _uiState = MutableStateFlow(
        run {
            val cachedApps = repository.getCachedApps()
            val loadedSettings = storage.loadSettings()
            StockDrawerInterceptorStore.setUserEnabled(loadedSettings.replaceStockDrawer)
            val initial = DrawerUiState(
                isLoading = cachedApps.isEmpty(),
                allApps = cachedApps,
                folders = loadAndDeduplicateFolders(),
                hiddenAppKeys = storage.loadHiddenApps(),
                settings = loadedSettings,
                notificationCounts = NotificationBadgeStore.activeCounts.value,
                hasNotificationAccess = NotificationBadgeStore.isNotificationAccessGranted(application),
                hasAccessibilityAccess = StockDrawerInterceptorStore.isAccessibilityServiceEnabled(application),
            )
            if (cachedApps.isNotEmpty()) recompute(initial) else initial
        },
    )
    val uiState: StateFlow<DrawerUiState> = _uiState.asStateFlow()

    private fun loadAndDeduplicateFolders(): List<AppFolder> {
        val loaded = storage.loadFolders()
        val seen = HashSet<String>()
        val deduplicated = loaded.map { folder ->
            val uniqueKeys = folder.appKeys.filter { seen.add(it) }
            if (uniqueKeys.size == folder.appKeys.size) folder else folder.copy(appKeys = uniqueKeys)
        }
        if (deduplicated != loaded) {
            storage.saveFolders(deduplicated)
        }
        return deduplicated
    }

    init {
        refreshApps()
        refreshNotificationAccess()
        refreshAccessibilityAccess()
        viewModelScope.launch {
            NotificationBadgeStore.activeCounts.collect { counts ->
                _uiState.update { state ->
                    state.copy(notificationCounts = counts)
                }
            }
        }
        viewModelScope.launch {
            NotificationBadgeStore.isConnected.collect { connected ->
                if (connected) {
                    _uiState.update { state -> state.copy(hasNotificationAccess = true) }
                } else {
                    refreshNotificationAccess()
                }
            }
        }
        viewModelScope.launch {
            StockDrawerInterceptorStore.isConnected.collect { connected ->
                if (connected) {
                    _uiState.update { state -> state.copy(hasAccessibilityAccess = true) }
                } else {
                    refreshAccessibilityAccess()
                }
            }
        }
        viewModelScope.launch {
            DrawerStorage.dataVersion.collect { version ->
                if (version != observedDataVersion) {
                    observedDataVersion = version
                    reloadPersistedState()
                }
            }
        }
    }

    fun reloadPersistedState() {
        val loadedSettings = storage.loadSettings()
        val loadedFolders = loadAndDeduplicateFolders()
        val loadedHidden = storage.loadHiddenApps()
        launchRecords = storage.loadLaunchRecords().toMutableMap()
        StockDrawerInterceptorStore.setUserEnabled(loadedSettings.replaceStockDrawer)
        _uiState.update { state ->
            recompute(
                state.copy(
                    folders = loadedFolders,
                    hiddenAppKeys = loadedHidden,
                    settings = loadedSettings,
                ),
            )
        }
    }

    private fun markLocalStorageWrite() {
        observedDataVersion = DrawerStorage.dataVersion.value
    }

    fun refreshNotificationAccess() {
        val context = getApplication<Application>()
        val granted = NotificationBadgeStore.isNotificationAccessGranted(context)
        if (granted) {
            NotificationBadgeStore.requestRebindIfNeeded(context)
        }
        _uiState.update { state ->
            state.copy(hasNotificationAccess = granted)
        }
    }

    fun openNotificationAccessSettings() {
        NotificationBadgeStore.openNotificationAccessSettings(getApplication())
    }

    fun refreshAccessibilityAccess() {
        val context = getApplication<Application>()
        val enabled = StockDrawerInterceptorStore.isAccessibilityServiceEnabled(context)
        _uiState.update { state ->
            state.copy(hasAccessibilityAccess = enabled)
        }
    }

    fun openAccessibilitySettings() {
        StockDrawerInterceptorStore.openAccessibilitySettings(getApplication())
    }

    fun openOwnAppInfo() {
        StockDrawerInterceptorStore.openOwnAppInfo(getApplication())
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
            recompute(
                state.copy(
                    searchQuery = query,
                    openFolderId = null,
                    openFolderInitiallyEditingName = false,
                ),
            )
        }
    }

    fun clearSearch() {
        onSearchQueryChange("")
    }

    fun launchApp(app: AppEntry): Boolean {
        if (!repository.launchApp(app)) return false
        val now = System.currentTimeMillis()
        val previous = launchRecords[app.key]
        launchRecords[app.key] = LaunchRecord(
            appKey = app.key,
            count = (previous?.count ?: 0) + 1,
            lastLaunchedAt = now,
        )
        storage.saveLaunchRecords(launchRecords)
        markLocalStorageWrite()
        _uiState.update { state ->
            recompute(
                state.copy(
                    searchQuery = "",
                    openFolderId = null,
                    openFolderInitiallyEditingName = false,
                    activeDialog = null,
                ),
            )
        }
        return true
    }

    fun launchTopSearchMatch(): Boolean {
        val state = _uiState.value
        if (!state.isSearching) return false
        val firstApp = state.searchResults.firstOrNull { it is DrawerItem.App } as? DrawerItem.App
        if (firstApp != null) {
            return launchApp(firstApp.entry)
        }
        val firstFolder =
            state.searchResults.firstOrNull { it is DrawerItem.Folder } as? DrawerItem.Folder
        if (firstFolder != null) {
            openFolder(firstFolder.folder.id)
        }
        return false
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
        _uiState.update {
            it.copy(
                openFolderId = folderId,
                openFolderInitiallyEditingName = false,
                activeDialog = null,
            )
        }
    }

    fun closeFolder() {
        _uiState.update {
            it.copy(
                openFolderId = null,
                openFolderInitiallyEditingName = false,
            )
        }
    }

    fun consumeInitialFolderNameEdit() {
        _uiState.update { it.copy(openFolderInitiallyEditingName = false) }
    }

    fun showDialog(dialog: DrawerDialog) {
        _uiState.update { it.copy(activeDialog = dialog) }
    }

    fun dismissDialog() {
        _uiState.update { it.copy(activeDialog = null) }
    }

    fun hideApp(appKey: String) {
        setAppHidden(appKey, hidden = true)
        dismissDialog()
    }

    fun setAppHidden(appKey: String, hidden: Boolean) {
        val updated = if (hidden) {
            _uiState.value.hiddenAppKeys + appKey
        } else {
            _uiState.value.hiddenAppKeys - appKey
        }
        storage.saveHiddenApps(updated)
        markLocalStorageWrite()
        _uiState.update { state ->
            recompute(state.copy(hiddenAppKeys = updated))
        }
    }

    fun unhideAllApps() {
        storage.saveHiddenApps(emptySet())
        markLocalStorageWrite()
        _uiState.update { state ->
            recompute(state.copy(hiddenAppKeys = emptySet()))
        }
    }

    fun createFolder(
        name: String,
        appKeys: List<String>,
        openImmediately: Boolean = false,
    ) {
        val trimmed = name.trim().ifEmpty { "Folder" }
        val uniqueAppKeys = appKeys.distinct()
        val selectedSet = uniqueAppKeys.toHashSet()
        val cleanedFolders = _uiState.value.folders.map { folder ->
            if (folder.appKeys.any { it in selectedSet }) {
                folder.copy(appKeys = folder.appKeys.filterNot { it in selectedSet })
            } else {
                folder
            }
        }
        val newFolder = AppFolder(
            id = UUID.randomUUID().toString(),
            name = trimmed,
            appKeys = uniqueAppKeys,
        )
        val updatedFolders = cleanedFolders + newFolder
        persistFolders(updatedFolders)
        _uiState.update { state ->
            recompute(
                state.copy(
                    folders = updatedFolders,
                    openFolderId = if (openImmediately) newFolder.id else state.openFolderId,
                    openFolderInitiallyEditingName = openImmediately,
                    activeDialog = null,
                ),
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
                    activeDialog = null,
                ),
            )
        }
    }

    fun updateFolderApps(folderId: String, appKeys: List<String>) {
        val uniqueAppKeys = appKeys.distinct()
        val newSet = uniqueAppKeys.toHashSet()
        val updatedFolders = _uiState.value.folders.map { folder ->
            when {
                folder.id == folderId -> {
                    val retained = folder.appKeys.filter { it in newSet }
                    val retainedSet = retained.toHashSet()
                    val added = uniqueAppKeys.filterNot { it in retainedSet }
                    folder.copy(appKeys = (retained + added).distinct())
                }

                folder.appKeys.any { it in newSet } -> {
                    folder.copy(appKeys = folder.appKeys.filterNot { it in newSet })
                }

                else -> folder
            }
        }
        persistFolders(updatedFolders)
        _uiState.update { state ->
            recompute(
                state.copy(
                    folders = updatedFolders,
                    activeDialog = null,
                ),
            )
        }
    }

    fun addOrMoveAppToFolder(
        appKey: String,
        targetFolderId: String,
    ) {
        val updatedFolders = _uiState.value.folders.map { folder ->
            when {
                folder.id == targetFolderId -> {
                    if (appKey in folder.appKeys) folder
                    else folder.copy(appKeys = folder.appKeys + appKey)
                }

                appKey in folder.appKeys -> {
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
                    activeDialog = null,
                ),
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
                    activeDialog = null,
                ),
            )
        }
    }

    fun deleteFolder(folderId: String) {
        val updatedFolders = _uiState.value.folders.filterNot { it.id == folderId }
        persistFolders(updatedFolders)
        _uiState.update { state ->
            val closedOpenFolder = state.openFolderId == folderId
            recompute(
                state.copy(
                    folders = updatedFolders,
                    openFolderId = if (closedOpenFolder) null else state.openFolderId,
                    openFolderInitiallyEditingName =
                        !closedOpenFolder && state.openFolderInitiallyEditingName,
                    activeDialog = null,
                ),
            )
        }
    }

    fun reorderFolderApps(folderId: String, fromIndex: Int, toIndex: Int) {
        val state = _uiState.value
        val folder = state.folders.firstOrNull { it.id == folderId } ?: return
        val appsByKey = state.allApps.associateBy { it.key }
        val visibleKeys = folder.appKeys
            .asSequence()
            .filterNot { it in state.hiddenAppKeys }
            .filter { it in appsByKey }
            .toList()

        if (fromIndex !in visibleKeys.indices || toIndex !in visibleKeys.indices || fromIndex == toIndex) {
            return
        }

        val reorderedVisible = visibleKeys.toMutableList()
        val moved = reorderedVisible.removeAt(fromIndex)
        reorderedVisible.add(toIndex, moved)

        val visibleSet = reorderedVisible.toHashSet()
        val nonVisibleTail = folder.appKeys.filterNot { it in visibleSet }
        val updatedKeys = reorderedVisible + nonVisibleTail

        val updatedFolders = state.folders.map {
            if (it.id == folderId) it.copy(appKeys = updatedKeys) else it
        }
        persistFolders(updatedFolders)
        _uiState.update { s -> recompute(s.copy(folders = updatedFolders)) }
    }

    fun sortFolderAppsAlphabetically(folderId: String) {
        val state = _uiState.value
        val folder = state.folders.firstOrNull { it.id == folderId } ?: return
        if (folder.appKeys.size <= 1) return

        val appsByKey = state.allApps.associateBy { it.key }
        val collator = Collator.getInstance().apply {
            strength = Collator.PRIMARY
        }
        val (resolved, unresolved) = folder.appKeys.partition { it in appsByKey }
        val sortedResolved = resolved.sortedWith { a, b ->
            val labelA = appsByKey[a]?.label.orEmpty()
            val labelB = appsByKey[b]?.label.orEmpty()
            val cmp = collator.compare(labelA, labelB)
            if (cmp != 0) cmp else a.compareTo(b)
        }
        val updatedKeys = sortedResolved + unresolved
        if (updatedKeys == folder.appKeys) return

        val updatedFolders = state.folders.map {
            if (it.id == folderId) it.copy(appKeys = updatedKeys) else it
        }
        persistFolders(updatedFolders)
        _uiState.update { s -> recompute(s.copy(folders = updatedFolders)) }
    }

    fun updateSettings(transform: (DrawerSettings) -> DrawerSettings) {
        val updated = transform(_uiState.value.settings)
        storage.saveSettings(updated)
        markLocalStorageWrite()
        StockDrawerInterceptorStore.setUserEnabled(updated.replaceStockDrawer)
        _uiState.update { state ->
            recompute(state.copy(settings = updated))
        }
    }

    suspend fun exportBackupToUri(uri: Uri): Result<String> {
        val state = _uiState.value
        val backup = DrawerBackup(
            exportedAtMillis = System.currentTimeMillis(),
            folders = state.folders,
            settings = state.settings,
            hiddenAppKeys = state.hiddenAppKeys,
            launchRecords = launchRecords.toMap(),
        )
        val json = DrawerBackupCodec.encode(backup)
        val resolver = getApplication<Application>().contentResolver
        return withContext(Dispatchers.IO) {
            runCatching {
                val stream = runCatching { resolver.openOutputStream(uri, "wt") }.getOrNull()
                    ?: resolver.openOutputStream(uri)
                    ?: throw IOException("Unable to open the selected file for writing.")
                stream.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                    out.flush()
                }
                val summary = DrawerBackupCodec.formatCountsSummary(
                    folderCount = backup.folders.size,
                    hiddenAppCount = backup.hiddenAppKeys.size,
                )
                "Backup exported ($summary)"
            }
        }
    }

    suspend fun readBackupFromUri(uri: Uri): Result<DrawerBackup> {
        val resolver = getApplication<Application>().contentResolver
        return withContext(Dispatchers.IO) {
            val rawResult = runCatching {
                val stream = resolver.openInputStream(uri)
                    ?: throw IOException("Unable to open the selected file.")
                stream.use { input ->
                    val output = ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    var totalBytes = 0
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        totalBytes += read
                        if (totalBytes > DrawerBackup.MAX_BACKUP_BYTES) {
                            throw IllegalArgumentException(
                                "Backup file is too large (maximum 5 MB).",
                            )
                        }
                        output.write(buffer, 0, read)
                    }
                    output.toString(Charsets.UTF_8.name())
                }
            }
            rawResult.fold(
                onSuccess = { DrawerBackupCodec.decode(it) },
                onFailure = { Result.failure(it) },
            )
        }
    }

    fun applyBackup(backup: DrawerBackup): String {
        storage.saveFolders(backup.folders)
        storage.saveSettings(backup.settings)
        StockDrawerInterceptorStore.setUserEnabled(backup.settings.replaceStockDrawer)
        storage.saveHiddenApps(backup.hiddenAppKeys)
        storage.saveLaunchRecords(backup.launchRecords)
        markLocalStorageWrite()

        launchRecords = backup.launchRecords.toMutableMap()
        _uiState.update { state ->
            recompute(
                state.copy(
                    folders = backup.folders,
                    hiddenAppKeys = backup.hiddenAppKeys,
                    settings = backup.settings,
                    openFolderId = null,
                    openFolderInitiallyEditingName = false,
                    activeDialog = null,
                ),
            )
        }
        val summary = DrawerBackupCodec.formatCountsSummary(
            folderCount = backup.folders.size,
            hiddenAppCount = backup.hiddenAppKeys.size,
        )
        return "Backup imported ($summary)"
    }

    private fun persistFolders(folders: List<AppFolder>) {
        storage.saveFolders(folders)
        markLocalStorageWrite()
    }

    private fun recompute(state: DrawerUiState): DrawerUiState {
        val hidden = state.hiddenAppKeys
        val visibleApps = state.allApps.filterNot { it.key in hidden }
        val appsByKey = visibleApps.associateBy { it.key }
        val collator = Collator.getInstance().apply {
            strength = Collator.PRIMARY
        }

        // Suggested apps: top recently/frequently launched non-hidden apps (UI slices to active column count)
        val suggested = if (state.settings.showSuggestions) {
            launchRecords.values
                .asSequence()
                .filter { it.appKey in appsByKey }
                .sortedWith(
                    compareByDescending<LaunchRecord> { recencyFrequencyScore(it) }
                        .thenByDescending { it.lastLaunchedAt },
                )
                .take(MAX_SUGGESTED_APPS)
                .mapNotNull { appsByKey[it.appKey] }
                .toList()
        } else {
            emptyList()
        }

        // Folders on the main screen are always alphabetical; apps inside each folder preserve drag-and-drop order
        val folderItems = state.folders
            .map { folder ->
                val resolvedApps = folder.appKeys.mapNotNull { appsByKey[it] }
                DrawerItem.Folder(folder = folder, apps = resolvedApps)
            }
            .sortedWith { a, b ->
                val cmp = collator.compare(a.displayLabel, b.displayLabel)
                if (cmp != 0) cmp else a.itemKey.compareTo(b.itemKey)
            }

        val folderedKeys = if (state.settings.hideAppsInFolders) {
            state.folders.asSequence().flatMap { it.appKeys.asSequence() }.toHashSet()
        } else {
            emptySet()
        }

        // Main screen apps are always alphabetical (allApps is pre-sorted with Collator)
        val standaloneAppItems = visibleApps
            .filterNot { it.key in folderedKeys }
            .map { DrawerItem.App(it) }

        val mainItems: List<DrawerItem> = when (state.settings.folderPlacement) {
            // Alphabetical folders pinned at top, alphabetical A–Z apps below
            FolderPlacement.TOP -> folderItems + standaloneAppItems
            FolderPlacement.ALPHABETICAL -> (folderItems + standaloneAppItems).sortedWith { a, b ->
                val cmp = collator.compare(a.displayLabel, b.displayLabel)
                if (cmp != 0) cmp else a.itemKey.compareTo(b.itemKey)
            }
        }

        val topFolderCount = if (state.settings.folderPlacement == FolderPlacement.TOP) {
            folderItems.size
        } else {
            0
        }

        // Compute letter -> index map for alphabetical fast scroller
        val letterMap = LinkedHashMap<Char, Int>()
        if (topFolderCount > 0) {
            letterMap['★'] = 0
        }
        for (index in topFolderCount until mainItems.size) {
            val letter = mainItems[index].sortLetter
            letterMap.putIfAbsent(letter, index)
        }

        // Search results: search all visible apps (including those inside folders) and folders
        val query = state.searchQuery.trim()
        val searchResults = if (query.isEmpty()) {
            emptyList()
        } else {
            val matchingFolders = folderItems
                .mapNotNull { folder ->
                    val rank = searchMatchRank(folder.displayLabel, query)
                    if (rank > 0) folder to rank else null
                }
                .sortedWith(
                    compareByDescending<Pair<DrawerItem.Folder, Int>> { it.second }
                        .thenComparator { a, b -> collator.compare(a.first.displayLabel, b.first.displayLabel) },
                )
                .map { it.first }
            val matchingApps = visibleApps
                .mapNotNull { app ->
                    val rank = searchMatchRank(app.label, query)
                    if (rank > 0) app to rank else null
                }
                .sortedWith(
                    compareByDescending<Pair<AppEntry, Int>> { it.second }
                        .thenComparator { a, b -> collator.compare(a.first.label, b.first.label) },
                )
                .map { DrawerItem.App(it.first) }
            matchingApps + matchingFolders
        }

        val nowMillis = System.currentTimeMillis()
        val newAppKeys = if (state.settings.showNewAppBadge) {
            visibleApps
                .asSequence()
                .filter { app -> isRecentlyInstalledApp(app, launchRecords[app.key], nowMillis) }
                .map { it.key }
                .toSet()
        } else {
            emptySet()
        }

        return state.copy(
            suggestedApps = suggested,
            drawerItems = mainItems,
            searchResults = searchResults,
            letterIndexMap = letterMap,
            newAppKeys = newAppKeys,
        )
    }

    private fun recencyFrequencyScore(record: LaunchRecord): Double {
        val ageHours =
            ((System.currentTimeMillis() - record.lastLaunchedAt).coerceAtLeast(0L)) / 3_600_000.0
        val recencyBoost = 10.0 / (1.0 + ageHours / 12.0)
        return recencyBoost + kotlin.math.ln(record.count.toDouble() + 1.0) * 3.0
    }

    companion object {
        private const val MAX_SUGGESTED_APPS = 8
    }
}
