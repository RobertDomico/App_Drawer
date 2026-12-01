package com.example.appdrawer.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.appdrawer.model.DrawerItem
import com.example.appdrawer.ui.components.AlphabetFastScroller
import com.example.appdrawer.ui.components.AppGridTile
import com.example.appdrawer.ui.components.AppOptionsSheet
import com.example.appdrawer.ui.components.DragOverlayItem
import com.example.appdrawer.ui.components.DrawerSettingsSheet
import com.example.appdrawer.ui.components.FolderAppPickerSheet
import com.example.appdrawer.ui.components.FolderGridTile
import com.example.appdrawer.ui.components.FolderOptionsSheet
import com.example.appdrawer.ui.components.FolderOverlay
import com.example.appdrawer.ui.components.HiddenAppsSheet
import com.example.appdrawer.ui.components.PickFolderSheet
import com.example.appdrawer.ui.components.PixelSearchBar
import com.example.appdrawer.ui.components.RenameFolderDialog
import com.example.appdrawer.ui.components.gridDragDropGesture
import com.example.appdrawer.ui.components.rememberGridDragDropState
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
fun AppDrawerScreen(
    viewModel: DrawerViewModel,
    onDismissDrawer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsState()
    val gridState = rememberLazyGridState()
    val coroutineScope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val density = LocalDensity.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val visibleAppsByKey = remember(state.allApps, state.hiddenAppKeys) {
        state.visibleApps.associateBy { it.key }
    }

    // Pull-down-at-top-to-close state (Pixel Launcher style)
    val dismissThresholdPx = with(density) { 116.dp.toPx() }
    val minFlingOffsetPx = with(density) { 20.dp.toPx() }
    val dismissVelocityPx = with(density) { 800.dp.toPx() }
    val dismissSlideTargetPx = with(density) { 360.dp.toPx() }

    var pullDownOffsetPx by remember { mutableFloatStateOf(0f) }
    var isDismissing by remember { mutableStateOf(false) }
    var scrolledGridDuringGesture by remember { mutableStateOf(false) }
    var isFolderDragging by remember { mutableStateOf(false) }
    var settleJob by remember { mutableStateOf<Job?>(null) }

    val currentOnDismissDrawer by rememberUpdatedState(onDismissDrawer)

    fun canPullDownToClose(): Boolean {
        val atTop = gridState.firstVisibleItemIndex == 0 &&
            gridState.firstVisibleItemScrollOffset == 0
        return !isDismissing &&
            !isFolderDragging &&
            state.openFolderId == null &&
            state.activeDialog == null &&
            atTop
    }

    fun finishPullGesture(velocityY: Float) {
        if (pullDownOffsetPx <= 0f || isDismissing) return
        settleJob?.cancel()
        val shouldDismiss = pullDownOffsetPx >= dismissThresholdPx ||
            (pullDownOffsetPx >= minFlingOffsetPx && velocityY >= dismissVelocityPx)

        if (shouldDismiss) {
            isDismissing = true
            focusManager.clearFocus()
            val startOffset = pullDownOffsetPx
            settleJob = coroutineScope.launch {
                animate(
                    initialValue = startOffset,
                    targetValue = maxOf(startOffset, dismissSlideTargetPx),
                    animationSpec = tween(durationMillis = 150),
                ) { value, _ ->
                    pullDownOffsetPx = value
                }
                currentOnDismissDrawer()
            }
        } else {
            val startOffset = pullDownOffsetPx
            settleJob = coroutineScope.launch {
                animate(
                    initialValue = startOffset,
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMedium,
                    ),
                ) { value, _ ->
                    pullDownOffsetPx = value
                }
            }
        }
    }

    val currentCanPullDownToClose by rememberUpdatedState(::canPullDownToClose)
    val currentFinishPullGesture by rememberUpdatedState(::finishPullGesture)

    // Reset pull-down state once the activity is stopped in background or started again
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP || event == Lifecycle.Event.ON_START) {
                settleJob?.cancel()
                pullDownOffsetPx = 0f
                isDismissing = false
                scrolledGridDuringGesture = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val pullToDismissConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (pullDownOffsetPx > 0f && source == NestedScrollSource.UserInput) {
                    settleJob?.cancel()
                    val next = (pullDownOffsetPx + available.y).coerceAtLeast(0f)
                    val consumedY = next - pullDownOffsetPx
                    pullDownOffsetPx = next
                    return Offset(0f, consumedY)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (consumed.y != 0f) {
                    scrolledGridDuringGesture = true
                }
                if (
                    source == NestedScrollSource.UserInput &&
                    !scrolledGridDuringGesture &&
                    available.y > 0f &&
                    currentCanPullDownToClose()
                ) {
                    settleJob?.cancel()
                    pullDownOffsetPx = (pullDownOffsetPx + available.y).coerceAtLeast(0f)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (pullDownOffsetPx > 0f) {
                    currentFinishPullGesture(available.y)
                    return available
                }
                return Velocity.Zero
            }
        }
    }

    val directPullDownModifier = Modifier.pointerInput(Unit) {
        val velocityTracker = VelocityTracker()
        var totalDragY = 0f
        detectVerticalDragGestures(
            onDragStart = {
                velocityTracker.resetTracking()
                totalDragY = pullDownOffsetPx
                settleJob?.cancel()
            },
            onVerticalDrag = { change, dragAmount ->
                if (pullDownOffsetPx > 0f || (dragAmount > 0f && currentCanPullDownToClose())) {
                    change.consume()
                    totalDragY += dragAmount
                    velocityTracker.addPosition(change.uptimeMillis, Offset(0f, totalDragY))
                    pullDownOffsetPx = (pullDownOffsetPx + dragAmount).coerceAtLeast(0f)
                }
            },
            onDragEnd = {
                if (pullDownOffsetPx > 0f) {
                    val velocityY = velocityTracker.calculateVelocity().y
                    currentFinishPullGesture(velocityY)
                }
            },
            onDragCancel = {
                if (pullDownOffsetPx > 0f) {
                    currentFinishPullGesture(0f)
                }
            },
        )
    }

    BackHandler(enabled = state.isSearching && state.openFolderId == null) {
        viewModel.clearSearch()
        focusManager.clearFocus()
    }

    val pullProgress = (pullDownOffsetPx / dismissSlideTargetPx).coerceIn(0f, 1f)
    val topCornerRadius = (pullProgress * 36f).coerceAtMost(28f).dp

    Surface(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                translationY = pullDownOffsetPx
                alpha = (1f - pullProgress).coerceIn(0f, 1f)
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    scrolledGridDuringGesture = false
                }
            }
            .nestedScroll(pullToDismissConnection),
        shape = RoundedCornerShape(topStart = topCornerRadius, topEnd = topCornerRadius),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .imePadding(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(directPullDownModifier),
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
                            bottom = 8.dp,
                        ),
                    )
                }

                if (state.isLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center,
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
                    val iconShape = state.settings.iconShape
                    val showFastScroller = !state.isSearching && state.letterIndexMap.size >= 2

                    val topFolderCount = state.topFolderCount
                    val dragDropState = rememberGridDragDropState(
                        lazyGridState = gridState,
                        headerItemCount = headerOffset,
                        itemCount = displayedItems.size,
                        canDrag = { idx ->
                            !state.isSearching && topFolderCount > 1 && idx in 0 until topFolderCount
                        },
                        canDrop = { idx ->
                            !state.isSearching && idx in 0 until topFolderCount
                        },
                        onMove = { from, to ->
                            if (!state.isSearching) {
                                viewModel.reorderTopFolders(from, to)
                            }
                        },
                        onLongPressWithoutDrag = { dataIndex ->
                            focusManager.clearFocus()
                            when (val item = displayedItems.getOrNull(dataIndex)) {
                                is DrawerItem.App -> viewModel.showDialog(
                                    DrawerDialog.AppOptions(
                                        app = item.entry,
                                        containingFolderId = null,
                                    ),
                                )

                                is DrawerItem.Folder -> viewModel.showDialog(
                                    DrawerDialog.FolderOptions(item.folder),
                                )

                                null -> Unit
                            }
                        },
                    )
                    SideEffect {
                        isFolderDragging = dragDropState.isDragging
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    ) {
                        if (state.isSearching && displayedItems.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .then(directPullDownModifier),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "No apps matching \"${state.searchQuery.trim()}\"",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        } else {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(columns),
                                state = gridState,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .navigationBarsPadding()
                                    .gridDragDropGesture(
                                        dragDropState = dragDropState,
                                        enabled = !state.isSearching,
                                    ),
                                contentPadding = PaddingValues(
                                    start = 10.dp,
                                    end = if (showFastScroller) 28.dp else 10.dp,
                                    top = 4.dp,
                                    bottom = 24.dp,
                                ),
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                if (showSuggestedHeader) {
                                    item(
                                        key = "suggested_apps_header",
                                        span = { GridItemSpan(maxLineSpan) },
                                    ) {
                                        Column(modifier = Modifier.fillMaxWidth()) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                            ) {
                                                for (i in 0 until columns) {
                                                    val app = state.suggestedApps.getOrNull(i)
                                                    Box(modifier = Modifier.weight(1f)) {
                                                        if (app != null) {
                                                            AppGridTile(
                                                                app = app,
                                                                repository = viewModel.repository,
                                                                iconSize = iconSize,
                                                                iconShape = iconShape,
                                                                onClick = {
                                                                    focusManager.clearFocus()
                                                                    viewModel.launchApp(app)
                                                                },
                                                                onLongClick = {
                                                                    focusManager.clearFocus()
                                                                    viewModel.showDialog(
                                                                        DrawerDialog.AppOptions(
                                                                            app = app,
                                                                            containingFolderId = null,
                                                                        ),
                                                                    )
                                                                },
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                            HorizontalDivider(
                                                modifier = Modifier.padding(
                                                    horizontal = 12.dp,
                                                    vertical = 6.dp,
                                                ),
                                                color = MaterialTheme.colorScheme.outlineVariant.copy(
                                                    alpha = 0.5f,
                                                ),
                                            )
                                        }
                                    }
                                }

                                items(
                                    items = displayedItems,
                                    key = { it.itemKey },
                                ) { item ->
                                    val isBeingDragged = dragDropState.draggingKey == item.itemKey
                                    val tileModifier = Modifier
                                        .animateItem()
                                        .alpha(if (isBeingDragged) 0f else 1f)

                                    when (item) {
                                        is DrawerItem.App -> {
                                            AppGridTile(
                                                app = item.entry,
                                                repository = viewModel.repository,
                                                iconSize = iconSize,
                                                iconShape = iconShape,
                                                onClick = {
                                                    focusManager.clearFocus()
                                                    viewModel.launchApp(item.entry)
                                                },
                                                onLongClick = if (state.isSearching) {
                                                    {
                                                        focusManager.clearFocus()
                                                        viewModel.showDialog(
                                                            DrawerDialog.AppOptions(
                                                                app = item.entry,
                                                                containingFolderId = null,
                                                            ),
                                                        )
                                                    }
                                                } else null,
                                                modifier = tileModifier,
                                            )
                                        }

                                        is DrawerItem.Folder -> {
                                            FolderGridTile(
                                                folderItem = item,
                                                repository = viewModel.repository,
                                                iconSize = iconSize,
                                                iconShape = iconShape,
                                                onClick = {
                                                    focusManager.clearFocus()
                                                    viewModel.openFolder(item.folder.id)
                                                },
                                                onLongClick = if (state.isSearching) {
                                                    {
                                                        focusManager.clearFocus()
                                                        viewModel.showDialog(
                                                            DrawerDialog.FolderOptions(item.folder),
                                                        )
                                                    }
                                                } else null,
                                                modifier = tileModifier,
                                            )
                                        }
                                    }
                                }
                            }

                            val draggedItem = displayedItems.firstOrNull {
                                it.itemKey == dragDropState.draggingKey
                            }
                            if (draggedItem != null) {
                                DragOverlayItem(dragDropState = dragDropState) {
                                    when (draggedItem) {
                                        is DrawerItem.App -> AppGridTile(
                                            app = draggedItem.entry,
                                            repository = viewModel.repository,
                                            iconSize = iconSize,
                                            iconShape = iconShape,
                                            onClick = null,
                                            onLongClick = null,
                                        )

                                        is DrawerItem.Folder -> FolderGridTile(
                                            folderItem = draggedItem,
                                            repository = viewModel.repository,
                                            iconSize = iconSize,
                                            iconShape = iconShape,
                                            onClick = null,
                                            onLongClick = null,
                                        )
                                    }
                                }
                            }
                        }

                        if (showFastScroller && !dragDropState.isDragging) {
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
                                    .padding(end = 2.dp),
                            )
                        }
                    }
                }
            }

            // Pixel-style open folder overlay with drag-and-drop app reordering
            FolderOverlay(
                folderItem = state.openFolderItem,
                repository = viewModel.repository,
                iconShape = state.settings.iconShape,
                onDismiss = viewModel::closeFolder,
                onAppClick = { app ->
                    focusManager.clearFocus()
                    viewModel.launchApp(app)
                },
                onAppLongClick = { app, folderId ->
                    viewModel.showDialog(
                        DrawerDialog.AppOptions(
                            app = app,
                            containingFolderId = folderId,
                        ),
                    )
                },
                onReorderApps = viewModel::reorderFolderApps,
                onRenameFolder = viewModel::renameFolder,
                onEditAppsClick = { folderId ->
                    viewModel.showDialog(DrawerDialog.EditFolderApps(folderId))
                },
                onDeleteFolderClick = viewModel::deleteFolder,
            )
        }
    }

    // Active bottom sheets and dialogs
    val iconShape = state.settings.iconShape
    when (val dialog = state.activeDialog) {
        is DrawerDialog.CreateFolder -> {
            val pickerApps = remember(
                state.allApps,
                state.hiddenAppKeys,
                state.folders,
                dialog.initialAppKeys,
            ) {
                val keysInExistingFolders = state.folders
                    .asSequence()
                    .flatMap { it.appKeys.asSequence() }
                    .toHashSet()
                state.allApps.filter { app ->
                    app.key in dialog.initialAppKeys ||
                        (app.key !in state.hiddenAppKeys && app.key !in keysInExistingFolders)
                }
            }
            FolderAppPickerSheet(
                title = "New folder",
                confirmLabel = "Create",
                showNameInput = true,
                initialName = "",
                allApps = pickerApps,
                initialSelectedKeys = dialog.initialAppKeys,
                repository = viewModel.repository,
                iconShape = iconShape,
                onDismiss = viewModel::dismissDialog,
                onConfirm = { name, selectedKeys ->
                    viewModel.createFolder(name, selectedKeys)
                },
            )
        }

        is DrawerDialog.EditFolderApps -> {
            val folder = state.folders.firstOrNull { it.id == dialog.folderId }
            if (folder != null) {
                val pickerApps = remember(
                    state.allApps,
                    state.hiddenAppKeys,
                    state.folders,
                    folder.id,
                ) {
                    val folderSet = folder.appKeys.toHashSet()
                    val keysInOtherFolders = state.folders
                        .asSequence()
                        .filter { it.id != folder.id }
                        .flatMap { it.appKeys.asSequence() }
                        .toHashSet()
                    state.allApps.filter { app ->
                        app.key in folderSet ||
                            (app.key !in state.hiddenAppKeys && app.key !in keysInOtherFolders)
                    }
                }
                FolderAppPickerSheet(
                    title = folder.name,
                    confirmLabel = "Save",
                    showNameInput = false,
                    initialName = folder.name,
                    allApps = pickerApps,
                    initialSelectedKeys = folder.appKeys.toSet(),
                    repository = viewModel.repository,
                    iconShape = iconShape,
                    onDismiss = viewModel::dismissDialog,
                    onConfirm = { _, selectedKeys ->
                        viewModel.updateFolderApps(folder.id, selectedKeys)
                    },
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
                    },
                )
            }
        }

        is DrawerDialog.AppOptions -> {
            val containingFolder = dialog.containingFolderId?.let { id ->
                state.folders.firstOrNull { it.id == id }
            } ?: state.folders.firstOrNull { dialog.app.key in it.appKeys }
            val effectiveFolderId = containingFolder?.id
            val otherFoldersExist = state.folders.any { it.id != effectiveFolderId }
            AppOptionsSheet(
                app = dialog.app,
                containingFolder = containingFolder,
                hasAnyFolders = otherFoldersExist,
                repository = viewModel.repository,
                iconShape = iconShape,
                onDismiss = viewModel::dismissDialog,
                onAddOrMoveToFolder = {
                    viewModel.showDialog(
                        DrawerDialog.PickFolderForApp(
                            app = dialog.app,
                            currentFolderId = effectiveFolderId,
                        ),
                    )
                },
                onCreateFolderWithApp = {
                    viewModel.showDialog(
                        DrawerDialog.CreateFolder(initialAppKeys = setOf(dialog.app.key)),
                    )
                },
                onRemoveFromFolder = {
                    effectiveFolderId?.let { folderId ->
                        viewModel.removeAppFromFolder(dialog.app.key, folderId)
                    }
                },
                onHideApp = { viewModel.hideApp(dialog.app.key) },
                onAppInfo = { viewModel.openAppInfo(dialog.app) },
                onUninstall = { viewModel.uninstallApp(dialog.app) },
            )
        }

        is DrawerDialog.PickFolderForApp -> {
            PickFolderSheet(
                app = dialog.app,
                folders = state.folders,
                allAppsByKey = visibleAppsByKey,
                currentFolderId = dialog.currentFolderId,
                repository = viewModel.repository,
                iconShape = iconShape,
                onDismiss = viewModel::dismissDialog,
                onSelectFolder = { targetFolder ->
                    viewModel.addOrMoveAppToFolder(
                        appKey = dialog.app.key,
                        targetFolderId = targetFolder.id,
                    )
                },
                onCreateNewFolder = {
                    viewModel.showDialog(
                        DrawerDialog.CreateFolder(initialAppKeys = setOf(dialog.app.key)),
                    )
                },
            )
        }

        is DrawerDialog.FolderOptions -> {
            val folder = state.folders.firstOrNull { it.id == dialog.folder.id }
            if (folder != null) {
                val folderApps = remember(folder.appKeys, visibleAppsByKey) {
                    folder.appKeys.mapNotNull { visibleAppsByKey[it] }
                }
                FolderOptionsSheet(
                    folder = folder,
                    folderApps = folderApps,
                    repository = viewModel.repository,
                    iconShape = iconShape,
                    onDismiss = viewModel::dismissDialog,
                    onEditApps = {
                        viewModel.showDialog(DrawerDialog.EditFolderApps(folder.id))
                    },
                    onRename = {
                        viewModel.showDialog(DrawerDialog.RenameFolder(folder.id))
                    },
                    onDelete = {
                        viewModel.deleteFolder(folder.id)
                    },
                )
            }
        }

        DrawerDialog.HiddenApps -> {
            HiddenAppsSheet(
                allApps = state.allApps,
                hiddenAppKeys = state.hiddenAppKeys,
                repository = viewModel.repository,
                iconShape = iconShape,
                onDismiss = viewModel::dismissDialog,
                onToggleAppHidden = viewModel::setAppHidden,
                onUnhideAll = viewModel::unhideAllApps,
            )
        }

        DrawerDialog.Settings -> {
            DrawerSettingsSheet(
                settings = state.settings,
                hiddenAppCount = state.hiddenAppCount,
                onDismiss = viewModel::dismissDialog,
                onManageHiddenApps = {
                    viewModel.showDialog(DrawerDialog.HiddenApps)
                },
                onUpdateSettings = viewModel::updateSettings,
            )
        }

        null -> Unit
    }
}
