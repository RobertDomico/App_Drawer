package com.example.appdrawer.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import com.example.appdrawer.model.DrawerItem
import com.example.appdrawer.ui.components.AlphabetFastScroller
import com.example.appdrawer.ui.components.AppGridTile
import com.example.appdrawer.ui.components.AppOptionsSheet
import com.example.appdrawer.ui.components.DrawerSettingsSheet
import com.example.appdrawer.ui.components.FolderAppPickerSheet
import com.example.appdrawer.ui.components.FolderGridTile
import com.example.appdrawer.ui.components.FolderOptionsSheet
import com.example.appdrawer.ui.components.FolderOverlay
import com.example.appdrawer.ui.components.PickFolderSheet
import com.example.appdrawer.ui.components.PixelSearchBar
import com.example.appdrawer.ui.components.RenameFolderDialog
import kotlinx.coroutines.launch

@Composable
fun AppDrawerScreen(
    viewModel: DrawerViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsState()
    val gridState = rememberLazyGridState()
    val coroutineScope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val allAppsByKey = remember(state.allApps) { state.allApps.associateBy { it.key } }

    BackHandler(enabled = state.isSearching && state.openFolderId == null) {
        viewModel.clearSearch()
        focusManager.clearFocus()
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surfaceContainerLowest
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .imePadding()
            ) {
                PixelSearchBar(
                    query = state.searchQuery,
                    onQueryChange = viewModel::onSearchQueryChange,
                    onClearQuery = {
                        viewModel.clearSearch()
                        focusManager.clearFocus()
                    },
                    onSearchAction = {
                        focusManager.clearFocus()
                        viewModel.launchTopSearchMatch()
                    },
                    onCreateFolderClick = {
                        focusManager.clearFocus()
                        viewModel.showDialog(DrawerDialog.CreateFolder())
                    },
                    onSettingsClick = {
                        focusManager.clearFocus()
                        viewModel.showDialog(DrawerDialog.Settings)
                    },
                    modifier = Modifier.padding(
                        start = 16.dp,
                        end = 16.dp,
                        top = 12.dp,
                        bottom = 8.dp
                    )
                )

                if (state.isLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                } else {
                    val displayedItems = if (state.isSearching) {
                        state.searchResults
                    } else {
                        state.drawerItems
                    }
                    val showSuggestedHeader = !state.isSearching && state.suggestedApps.isNotEmpty()
                    val headerOffset = if (showSuggestedHeader) 1 else 0
                    val columns = state.settings.columns
                    val iconSize = if (columns >= 5) 50.dp else 56.dp

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        if (state.isSearching && displayedItems.isEmpty()) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "No apps matching \"${state.searchQuery.trim()}\"",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(columns),
                                state = gridState,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .navigationBarsPadding(),
                                contentPadding = PaddingValues(
                                    start = 10.dp,
                                    end = if (!state.isSearching) 28.dp else 10.dp,
                                    top = 4.dp,
                                    bottom = 24.dp
                                ),
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                if (showSuggestedHeader) {
                                    item(
                                        key = "suggested_apps_header",
                                        span = { GridItemSpan(maxLineSpan) }
                                    ) {
                                        Column(modifier = Modifier.fillMaxWidth()) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                for (i in 0 until columns) {
                                                    val app = state.suggestedApps.getOrNull(i)
                                                    Box(modifier = Modifier.weight(1f)) {
                                                        if (app != null) {
                                                            AppGridTile(
                                                                app = app,
                                                                repository = viewModel.repository,
                                                                iconSize = iconSize,
                                                                onClick = {
                                                                    focusManager.clearFocus()
                                                                    viewModel.launchApp(app)
                                                                },
                                                                onLongClick = {
                                                                    focusManager.clearFocus()
                                                                    viewModel.showDialog(
                                                                        DrawerDialog.AppOptions(
                                                                            app = app,
                                                                            containingFolderId = null
                                                                        )
                                                                    )
                                                                }
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                            HorizontalDivider(
                                                modifier = Modifier.padding(
                                                    horizontal = 12.dp,
                                                    vertical = 6.dp
                                                ),
                                                color = MaterialTheme.colorScheme.outlineVariant.copy(
                                                    alpha = 0.5f
                                                )
                                            )
                                        }
                                    }
                                }

                                items(
                                    items = displayedItems,
                                    key = { it.itemKey }
                                ) { item ->
                                    when (item) {
                                        is DrawerItem.App -> {
                                            AppGridTile(
                                                app = item.entry,
                                                repository = viewModel.repository,
                                                iconSize = iconSize,
                                                onClick = {
                                                    focusManager.clearFocus()
                                                    viewModel.launchApp(item.entry)
                                                },
                                                onLongClick = {
                                                    focusManager.clearFocus()
                                                    viewModel.showDialog(
                                                        DrawerDialog.AppOptions(
                                                            app = item.entry,
                                                            containingFolderId = null
                                                        )
                                                    )
                                                }
                                            )
                                        }

                                        is DrawerItem.Folder -> {
                                            FolderGridTile(
                                                folderItem = item,
                                                repository = viewModel.repository,
                                                iconSize = iconSize,
                                                onClick = {
                                                    focusManager.clearFocus()
                                                    viewModel.openFolder(item.folder.id)
                                                },
                                                onLongClick = {
                                                    focusManager.clearFocus()
                                                    viewModel.showDialog(
                                                        DrawerDialog.FolderOptions(item.folder)
                                                    )
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (!state.isSearching && state.letterIndexMap.size >= 2) {
                            AlphabetFastScroller(
                                letterIndexMap = state.letterIndexMap,
                                onLetterSelected = { _, itemIndex ->
                                    focusManager.clearFocus()
                                    val target = (headerOffset + itemIndex).coerceAtLeast(0)
                                    coroutineScope.launch {
                                        gridState.scrollToItem(target)
                                    }
                                },
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .navigationBarsPadding()
                                    .padding(end = 2.dp)
                            )
                        }
                    }
                }
            }

            // Pixel-style open folder overlay
            FolderOverlay(
                folderItem = state.openFolderItem,
                repository = viewModel.repository,
                onDismiss = viewModel::closeFolder,
                onAppClick = { app ->
                    focusManager.clearFocus()
                    viewModel.launchApp(app)
                },
                onAppLongClick = { app, folderId ->
                    viewModel.showDialog(
                        DrawerDialog.AppOptions(
                            app = app,
                            containingFolderId = folderId
                        )
                    )
                },
                onRenameFolder = viewModel::renameFolder,
                onEditAppsClick = { folderId ->
                    viewModel.showDialog(DrawerDialog.EditFolderApps(folderId))
                },
                onDeleteFolderClick = viewModel::deleteFolder
            )
        }
    }

    // Active bottom sheets and dialogs
    when (val dialog = state.activeDialog) {
        is DrawerDialog.CreateFolder -> {
            FolderAppPickerSheet(
                title = "New folder",
                confirmLabel = "Create",
                showNameInput = true,
                initialName = "",
                allApps = state.allApps,
                initialSelectedKeys = dialog.initialAppKeys,
                repository = viewModel.repository,
                onDismiss = viewModel::dismissDialog,
                onConfirm = { name, selectedKeys ->
                    viewModel.createFolder(name, selectedKeys)
                }
            )
        }

        is DrawerDialog.EditFolderApps -> {
            val folder = state.folders.firstOrNull { it.id == dialog.folderId }
            if (folder != null) {
                FolderAppPickerSheet(
                    title = folder.name,
                    confirmLabel = "Save",
                    showNameInput = false,
                    initialName = folder.name,
                    allApps = state.allApps,
                    initialSelectedKeys = folder.appKeys.toSet(),
                    repository = viewModel.repository,
                    onDismiss = viewModel::dismissDialog,
                    onConfirm = { _, selectedKeys ->
                        viewModel.updateFolderApps(folder.id, selectedKeys)
                    }
                )
            }
        }

        is DrawerDialog.RenameFolder -> {
            val folder = state.folders.firstOrNull { it.id == dialog.folderId }
            if (folder != null) {
                RenameFolderDialog(
                    currentName = folder.name,
                    onDismiss = viewModel::dismissDialog,
                    onConfirm = { newName ->
                        viewModel.renameFolder(folder.id, newName)
                    }
                )
            }
        }

        is DrawerDialog.AppOptions -> {
            val containingFolder = dialog.containingFolderId?.let { id ->
                state.folders.firstOrNull { it.id == id }
            }
            val otherFoldersExist = state.folders.any { it.id != dialog.containingFolderId }
            AppOptionsSheet(
                app = dialog.app,
                containingFolder = containingFolder,
                hasAnyFolders = otherFoldersExist,
                repository = viewModel.repository,
                onDismiss = viewModel::dismissDialog,
                onAddOrMoveToFolder = {
                    viewModel.showDialog(
                        DrawerDialog.PickFolderForApp(
                            app = dialog.app,
                            currentFolderId = dialog.containingFolderId
                        )
                    )
                },
                onCreateFolderWithApp = {
                    viewModel.showDialog(
                        DrawerDialog.CreateFolder(initialAppKeys = setOf(dialog.app.key))
                    )
                },
                onRemoveFromFolder = {
                    dialog.containingFolderId?.let { folderId ->
                        viewModel.removeAppFromFolder(dialog.app.key, folderId)
                    }
                },
                onAppInfo = { viewModel.openAppInfo(dialog.app) },
                onUninstall = { viewModel.uninstallApp(dialog.app) }
            )
        }

        is DrawerDialog.PickFolderForApp -> {
            PickFolderSheet(
                app = dialog.app,
                folders = state.folders,
                allAppsByKey = allAppsByKey,
                currentFolderId = dialog.currentFolderId,
                repository = viewModel.repository,
                onDismiss = viewModel::dismissDialog,
                onSelectFolder = { targetFolder ->
                    viewModel.addOrMoveAppToFolder(
                        appKey = dialog.app.key,
                        targetFolderId = targetFolder.id,
                        sourceFolderId = dialog.currentFolderId
                    )
                },
                onCreateNewFolder = {
                    viewModel.showDialog(
                        DrawerDialog.CreateFolder(initialAppKeys = setOf(dialog.app.key))
                    )
                }
            )
        }

        is DrawerDialog.FolderOptions -> {
            val folder = state.folders.firstOrNull { it.id == dialog.folder.id }
            if (folder != null) {
                val folderApps = remember(folder.appKeys, allAppsByKey) {
                    folder.appKeys.mapNotNull { allAppsByKey[it] }
                }
                FolderOptionsSheet(
                    folder = folder,
                    folderApps = folderApps,
                    repository = viewModel.repository,
                    onDismiss = viewModel::dismissDialog,
                    onEditApps = {
                        viewModel.showDialog(DrawerDialog.EditFolderApps(folder.id))
                    },
                    onRename = {
                        viewModel.showDialog(DrawerDialog.RenameFolder(folder.id))
                    },
                    onDelete = {
                        viewModel.deleteFolder(folder.id)
                    }
                )
            }
        }

        DrawerDialog.Settings -> {
            DrawerSettingsSheet(
                settings = state.settings,
                onDismiss = viewModel::dismissDialog,
                onUpdateSettings = viewModel::updateSettings
            )
        }

        null -> Unit
    }
}
