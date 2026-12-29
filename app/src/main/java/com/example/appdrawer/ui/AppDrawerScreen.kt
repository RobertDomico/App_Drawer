package com.example.appdrawer.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.appdrawer.data.DrawerBackupCodec
import com.example.appdrawer.model.AppEntry
import com.example.appdrawer.model.DrawerItem
import com.example.appdrawer.model.ThemedIconPalette
import com.example.appdrawer.ui.components.AlphabetFastScroller
import com.example.appdrawer.ui.components.AppGridTile
import com.example.appdrawer.ui.components.AppOptionsSheet
import com.example.appdrawer.ui.components.ConfirmImportBackupDialog
import com.example.appdrawer.ui.components.DragOverlayItem
import com.example.appdrawer.ui.components.DrawerSettingsSheet
import com.example.appdrawer.ui.components.EnableStockDrawerOverrideDialog
import com.example.appdrawer.ui.components.FolderAppPickerSheet
import com.example.appdrawer.ui.components.FolderGridTile
import com.example.appdrawer.ui.components.FolderOptionsSheet
import com.example.appdrawer.ui.components.FolderOverlay
import com.example.appdrawer.ui.components.HiddenAppsSheet
import com.example.appdrawer.ui.components.LocalInOverlayWindow
import com.example.appdrawer.ui.components.LocalNotificationBadgeStyle
import com.example.appdrawer.ui.components.LocalThemedIconPalette
import com.example.appdrawer.ui.components.NotificationBadgeStyle
import com.example.appdrawer.ui.components.PickFolderSheet
import com.example.appdrawer.ui.components.PixelSearchBar
import com.example.appdrawer.ui.components.RenameFolderDialog
import com.example.appdrawer.ui.components.gridDragDropGesture
import com.example.appdrawer.ui.components.rememberGridDragDropState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

@Composable
fun AppDrawerScreen(
    viewModel: DrawerViewModel,
    onDismissDrawer: () -> Unit,
    onAppLaunched: () -> Unit,
    modifier: Modifier = Modifier,
    inOverlayWindow: Boolean = false,
    externalOffsetYPxProvider: () -> Float = { 0f },
    onBeforeOpenExternalScreen: () -> Unit = {},
    onExternalExportBackup: (() -> Unit)? = null,
    onExternalImportBackup: (() -> Unit)? = null,
) {
    val state by viewModel.uiState.collectAsState()
    val gridState = rememberLazyGridState()
    val coroutineScope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val windowInfo = LocalWindowInfo.current
    val context = LocalContext.current
    val density = LocalDensity.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val searchFocusRequester = remember { FocusRequester() }
    val visibleAppsByKey = remember(state.allApps, state.hiddenAppKeys) {
        state.visibleApps.associateBy { it.key }
    }
    val installedAppKeys = remember(state.allApps) {
        state.allApps.mapTo(HashSet(state.allApps.size)) { it.key }
    }
    val layoutSpec = rememberDrawerLayoutSpec(
        baseColumns = state.settings.columns,
        iconSizePercent = state.settings.iconSizePercent,
    )
    val displayedItems = if (state.isSearching) {
        state.searchResults
    } else {
        state.drawerItems
    }
    val visibleSuggestions = remember(state.suggestedApps, layoutSpec.gridColumns) {
        state.suggestedApps.take(layoutSpec.gridColumns)
    }
    val showSuggestedHeader = !state.isSearching && visibleSuggestions.isNotEmpty()
    val headerOffset = if (showSuggestedHeader) 1 else 0
    val canDragApps = remember(displayedItems) {
        var appCount = 0
        var hasFolder = false
        for (item in displayedItems) {
            when (item) {
                is DrawerItem.App -> appCount++
                is DrawerItem.Folder -> hasFolder = true
            }
            if (hasFolder || (appCount >= 2)) break
        }
        hasFolder || (appCount >= 2)
    }
    var dropFeedbackMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(dropFeedbackMessage) {
        if (dropFeedbackMessage != null) {
            delay(1800.milliseconds)
            dropFeedbackMessage = null
        }
    }

    val drawerDragDropState = rememberGridDragDropState(
        lazyGridState = gridState,
        headerItemCount = headerOffset,
        itemCount = displayedItems.size,
        edgeScrollZone = 80.dp,
        maxScrollStep = 28.dp,
        canDrag = { dataIdx ->
            canDragApps && (displayedItems.getOrNull(dataIdx) is DrawerItem.App)
        },
        canDropOnTarget = { fromIdx, targetIdx ->
            val draggedApp = (displayedItems.getOrNull(fromIdx) as? DrawerItem.App)?.entry
            val target = displayedItems.getOrNull(targetIdx)
            when {
                draggedApp == null -> false
                target is DrawerItem.Folder -> draggedApp.key !in target.folder.appKeys
                target is DrawerItem.App -> target.entry.key != draggedApp.key
                else -> false
            }
        },
        onDropOnTarget = { fromIdx, targetIdx ->
            val draggedApp = (displayedItems.getOrNull(fromIdx) as? DrawerItem.App)?.entry
            if (draggedApp != null) {
                when (val target = displayedItems.getOrNull(targetIdx)) {
                    is DrawerItem.Folder -> {
                        if (draggedApp.key !in target.folder.appKeys) {
                            focusManager.clearFocus()
                            viewModel.addOrMoveAppToFolder(
                                appKey = draggedApp.key,
                                targetFolderId = target.folder.id,
                            )
                            dropFeedbackMessage = "Added ${draggedApp.label} to ${target.folder.name}"
                        }
                    }

                    is DrawerItem.App -> {
                        if (target.entry.key != draggedApp.key) {
                            focusManager.clearFocus()
                            viewModel.createFolder(
                                name = "Folder",
                                appKeys = listOf(target.entry.key, draggedApp.key),
                                openImmediately = true,
                            )
                            dropFeedbackMessage =
                                "Created folder with ${target.entry.label} & ${draggedApp.label}"
                        }
                    }

                    null -> Unit
                }
            }
        },
        onLongPressWithoutDrag = { dataIdx ->
            focusManager.clearFocus()
            when (val item = displayedItems.getOrNull(dataIdx)) {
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

    LaunchedEffect(state.openFolderId, state.activeDialog) {
        if ((state.openFolderId != null) || (state.activeDialog != null)) {
            drawerDragDropState.onDragCancel()
        }
    }

    val hasActivityResultRegistry = LocalActivityResultRegistryOwner.current != null
    val triggerExportBackup: () -> Unit
    val triggerImportBackup: () -> Unit
    if (hasActivityResultRegistry && !inOverlayWindow) {
        val exportBackupLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("application/json"),
        ) { uri ->
            if (uri != null) {
                coroutineScope.launch {
                    viewModel.exportBackupToUri(uri).fold(
                        onSuccess = { message ->
                            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                        },
                        onFailure = { error ->
                            Toast.makeText(
                                context,
                                error.message ?: "Failed to export backup.",
                                Toast.LENGTH_LONG,
                            ).show()
                        },
                    )
                }
            }
        }

        val importBackupLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument(),
        ) { uri ->
            if (uri != null) {
                coroutineScope.launch {
                    viewModel.readBackupFromUri(uri).fold(
                        onSuccess = { backup ->
                            viewModel.showDialog(DrawerDialog.ConfirmImportBackup(backup))
                        },
                        onFailure = { error ->
                            Toast.makeText(
                                context,
                                error.message ?: "Failed to read backup file.",
                                Toast.LENGTH_LONG,
                            ).show()
                        },
                    )
                }
            }
        }

        triggerExportBackup = {
            runCatching {
                exportBackupLauncher.launch(DrawerBackupCodec.defaultBackupFileName())
            }.onFailure {
                Toast.makeText(
                    context,
                    "No file picker available on this device.",
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
        triggerImportBackup = {
            runCatching {
                importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
            }.onFailure {
                Toast.makeText(
                    context,
                    "No file picker available on this device.",
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    } else {
        triggerExportBackup = {
            onExternalExportBackup?.invoke()
        }
        triggerImportBackup = {
            onExternalImportBackup?.invoke()
        }
    }

    fun launchAndClose(app: AppEntry) {
        focusManager.clearFocus()
        if (viewModel.launchApp(app)) {
            onAppLaunched()
        }
    }

    // Pull-down-at-top-to-close state (Pixel Launcher style)
    val dismissThresholdPx = with(density) { 116.dp.toPx() }
    val minFlingOffsetPx = with(density) { 20.dp.toPx() }
    val dismissVelocityPx = with(density) { 800.dp.toPx() }
    val dismissSlideTargetPx = with(density) { 360.dp.toPx() }

    var pullDownOffsetPx by remember { mutableFloatStateOf(0f) }
    var isDismissing by remember { mutableStateOf(false) }
    var scrolledGridDuringGesture by remember { mutableStateOf(false) }
    var settleJob by remember { mutableStateOf<Job?>(null) }

    val currentOnDismissDrawer by rememberUpdatedState(onDismissDrawer)

    fun canPullDownToClose(): Boolean {
        val atTop = (gridState.firstVisibleItemIndex == 0) &&
            (gridState.firstVisibleItemScrollOffset == 0)
        return !isDismissing &&
            !drawerDragDropState.isDragging &&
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
    val currentAlwaysOpenKeyboard by rememberUpdatedState(state.settings.alwaysOpenKeyboard)
    val currentOpenFolderId by rememberUpdatedState(state.openFolderId)
    val currentActiveDialog by rememberUpdatedState(state.activeDialog)
    var pendingKeyboardOpen by remember { mutableStateOf(state.settings.alwaysOpenKeyboard) }

    // Reset pull-down state and schedule auto-keyboard when returning to the drawer
    DisposableEffect(lifecycleOwner, inOverlayWindow) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    if (inOverlayWindow) {
                        settleJob?.cancel()
                        drawerDragDropState.onDragCancel()
                        pullDownOffsetPx = 0f
                        isDismissing = false
                        scrolledGridDuringGesture = false
                        focusManager.clearFocus()
                        keyboardController?.hide()
                    }
                }

                Lifecycle.Event.ON_STOP -> {
                    settleJob?.cancel()
                    drawerDragDropState.onDragCancel()
                    pullDownOffsetPx = 0f
                    isDismissing = false
                    scrolledGridDuringGesture = false
                    focusManager.clearFocus()
                    keyboardController?.hide()
                }

                Lifecycle.Event.ON_START -> {
                    settleJob?.cancel()
                    pullDownOffsetPx = 0f
                    isDismissing = false
                    scrolledGridDuringGesture = false
                }

                Lifecycle.Event.ON_RESUME -> {
                    settleJob?.cancel()
                    pullDownOffsetPx = 0f
                    isDismissing = false
                    scrolledGridDuringGesture = false
                    pendingKeyboardOpen =
                        currentAlwaysOpenKeyboard &&
                            (currentOpenFolderId == null) &&
                            (currentActiveDialog == null)
                }

                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(pendingKeyboardOpen, windowInfo.isWindowFocused) {
        if (
            pendingKeyboardOpen &&
            windowInfo.isWindowFocused &&
            currentAlwaysOpenKeyboard &&
            (currentOpenFolderId == null) &&
            (currentActiveDialog == null) &&
            !isDismissing
        ) {
            withFrameNanos { }
            runCatching { searchFocusRequester.requestFocus() }
            keyboardController?.show()
            pendingKeyboardOpen = false
        }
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
                    if (source == NestedScrollSource.UserInput) {
                        keyboardController?.hide()
                    }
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
    val themedPalette = if (state.settings.themedIcons) {
        ThemedIconPalette(
            backgroundColor = MaterialTheme.colorScheme.primaryContainer.toArgb(),
            foregroundColor = MaterialTheme.colorScheme.onPrimaryContainer.toArgb(),
        )
    } else {
        null
    }

    val badgeStyle = remember(
        state.settings.showNotificationCount,
        state.settings.notificationBadgeColor,
    ) {
        NotificationBadgeStyle(
            showCount = state.settings.showNotificationCount,
            color = state.settings.notificationBadgeColor,
        )
    }

    CompositionLocalProvider(
        LocalThemedIconPalette provides themedPalette,
        LocalNotificationBadgeStyle provides badgeStyle,
        LocalInOverlayWindow provides inOverlayWindow,
    ) {
    Box(modifier = modifier.fillMaxSize()) {
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                translationY = pullDownOffsetPx + externalOffsetYPxProvider().coerceAtLeast(0f)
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
                    contentAlignment = Alignment.Center,
                ) {
                    val searchBarWidthModifier = if (layoutSpec.searchBarMaxWidth.value.isFinite()) {
                        Modifier.widthIn(max = layoutSpec.searchBarMaxWidth)
                    } else {
                        Modifier
                    }
                    PixelSearchBar(
                        query = state.searchQuery,
                        onQueryChange = viewModel::onSearchQueryChange,
                        onClearQuery = {
                            viewModel.clearSearch()
                            focusManager.clearFocus()
                        },
                        onSearchAction = {
                            focusManager.clearFocus()
                            if (viewModel.launchTopSearchMatch()) {
                                onAppLaunched()
                            }
                        },
                        onCreateFolderClick = {
                            focusManager.clearFocus()
                            viewModel.showDialog(DrawerDialog.CreateFolder())
                        },
                        onSettingsClick = {
                            focusManager.clearFocus()
                            viewModel.showDialog(DrawerDialog.Settings)
                        },
                        focusRequester = searchFocusRequester,
                        modifier = searchBarWidthModifier.padding(
                            start = if (layoutSpec.isUnfoldedOrLarge) 24.dp else 16.dp,
                            end = if (layoutSpec.isUnfoldedOrLarge) 24.dp else 16.dp,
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
                    val columns = layoutSpec.gridColumns
                    val iconSize = layoutSpec.iconSize
                    val iconShape = state.settings.iconShape
                    val notificationCounts = state.activeNotificationCounts
                    val showFastScroller =
                        !state.isSearching &&
                            (state.letterIndexMap.size >= 2) &&
                            layoutSpec.showFastScrollerOnHeight
                    val hoveredTarget = displayedItems.firstOrNull {
                        it.itemKey == drawerDragDropState.hoveredDropTargetKey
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
                            val gridContainerModifier = if (layoutSpec.gridMaxWidth.value.isFinite()) {
                                Modifier
                                    .align(Alignment.TopCenter)
                                    .widthIn(max = layoutSpec.gridMaxWidth)
                                    .fillMaxSize()
                            } else {
                                Modifier.fillMaxSize()
                            }
                            Box(
                                modifier = gridContainerModifier.navigationBarsPadding(),
                            ) {
                                LazyVerticalGrid(
                                    columns = GridCells.Fixed(columns),
                                    state = gridState,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .gridDragDropGesture(drawerDragDropState),
                                    contentPadding = PaddingValues(
                                        start = layoutSpec.horizontalPadding,
                                        end = if (showFastScroller) {
                                            maxOf(layoutSpec.horizontalPadding, 28.dp)
                                        } else {
                                            layoutSpec.horizontalPadding
                                        },
                                        top = 4.dp,
                                        bottom = 24.dp,
                                    ),
                                    horizontalArrangement = Arrangement.spacedBy(layoutSpec.gridItemSpacing),
                                    verticalArrangement = Arrangement.spacedBy(layoutSpec.gridItemSpacing),
                                ) {
                                    if (showSuggestedHeader) {
                                        item(
                                            key = "suggested_apps_header",
                                            span = { GridItemSpan(maxLineSpan) },
                                        ) {
                                            Column(modifier = Modifier.fillMaxWidth()) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(
                                                        layoutSpec.gridItemSpacing,
                                                    ),
                                                ) {
                                                    for (i in 0 until columns) {
                                                        val app = visibleSuggestions.getOrNull(i)
                                                        Box(modifier = Modifier.weight(1f)) {
                                                            if (app != null) {
                                                                AppGridTile(
                                                                    app = app,
                                                                    repository = viewModel.repository,
                                                                    iconSize = iconSize,
                                                                    iconShape = iconShape,
                                                                    notificationCount = notificationCounts[app.packageName] ?: 0,
                                                                    isNew = app.key in state.newAppKeys,
                                                                    onClick = { launchAndClose(app) },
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
                                        val tileModifier = Modifier.animateItem()

                                        when (item) {
                                            is DrawerItem.App -> {
                                                val isBeingDragged =
                                                    drawerDragDropState.draggingKey == item.itemKey
                                                val isDropTarget =
                                                    drawerDragDropState.hoveredDropTargetKey == item.itemKey
                                                AppGridTile(
                                                    app = item.entry,
                                                    repository = viewModel.repository,
                                                    iconSize = iconSize,
                                                    iconShape = iconShape,
                                                    notificationCount = notificationCounts[item.entry.packageName] ?: 0,
                                                    isNew = item.entry.key in state.newAppKeys,
                                                    isDropTarget = isDropTarget,
                                                    onClick = {
                                                        if (!drawerDragDropState.isDragging) {
                                                            launchAndClose(item.entry)
                                                        }
                                                    },
                                                    onLongClick = null,
                                                    modifier = tileModifier
                                                        .alpha(if (isBeingDragged) 0f else 1f),
                                                )
                                            }

                                            is DrawerItem.Folder -> {
                                                val folderNotificationCount = item.apps
                                                    .asSequence()
                                                    .map { it.packageName }
                                                    .distinct()
                                                    .sumOf { notificationCounts[it] ?: 0 }
                                                val isDropTarget =
                                                    drawerDragDropState.hoveredDropTargetKey == item.itemKey
                                                FolderGridTile(
                                                    folderItem = item,
                                                    repository = viewModel.repository,
                                                    iconSize = iconSize,
                                                    iconShape = iconShape,
                                                    notificationCount = folderNotificationCount,
                                                    isDropTarget = isDropTarget,
                                                    onClick = {
                                                        if (!drawerDragDropState.isDragging) {
                                                            focusManager.clearFocus()
                                                            viewModel.openFolder(item.folder.id)
                                                        }
                                                    },
                                                    onLongClick = null,
                                                    modifier = tileModifier,
                                                )
                                            }
                                        }
                                    }
                                }

                                val draggedApp = (
                                    displayedItems.firstOrNull {
                                        it.itemKey == drawerDragDropState.draggingKey
                                    } as? DrawerItem.App
                                )?.entry
                                if (draggedApp != null) {
                                    DragOverlayItem(
                                        dragDropState = drawerDragDropState,
                                        isOverDropTarget = hoveredTarget != null,
                                    ) {
                                        AppGridTile(
                                            app = draggedApp,
                                            repository = viewModel.repository,
                                            iconSize = iconSize,
                                            iconShape = iconShape,
                                            notificationCount = notificationCounts[draggedApp.packageName] ?: 0,
                                            isNew = draggedApp.key in state.newAppKeys,
                                            badgeBorderColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                            onClick = null,
                                            onLongClick = null,
                                        )
                                    }
                                }
                            }
                        }

                        if (showFastScroller) {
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

                        val hoverPromptText = when (hoveredTarget) {
                            is DrawerItem.Folder -> "Drop to add to ${hoveredTarget.folder.name}"
                            is DrawerItem.App -> "Drop to create folder with ${hoveredTarget.entry.label}"
                            null -> null
                        }
                        androidx.compose.animation.AnimatedVisibility(
                            visible = hoverPromptText != null,
                            enter = fadeIn(tween(120)),
                            exit = fadeOut(tween(150)),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .padding(horizontal = 24.dp, vertical = 16.dp),
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shadowElevation = 6.dp,
                            ) {
                                Text(
                                    text = hoverPromptText.orEmpty(),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Pixel-style open folder overlay with drag-and-drop reordering and drag-out removal
            FolderOverlay(
                folderItem = state.openFolderItem,
                repository = viewModel.repository,
                iconShape = state.settings.iconShape,
                notificationCounts = state.activeNotificationCounts,
                newAppKeys = state.newAppKeys,
                maxColumns = layoutSpec.folderMaxColumns,
                maxGridHeight = layoutSpec.folderMaxGridHeight,
                iconSize = layoutSpec.folderIconSize,
                isUnfoldedOrLarge = layoutSpec.isUnfoldedOrLarge,
                initiallyEditingName = state.openFolderInitiallyEditingName,
                onConsumeInitialNameEdit = viewModel::consumeInitialFolderNameEdit,
                onDismiss = viewModel::closeFolder,
                onAppClick = ::launchAndClose,
                onAppLongClick = { app, folderId ->
                    viewModel.showDialog(
                        DrawerDialog.AppOptions(
                            app = app,
                            containingFolderId = folderId,
                        ),
                    )
                },
                onReorderApps = viewModel::reorderFolderApps,
                onRemoveAppFromFolder = { app, folderId, folderName ->
                    viewModel.removeAppFromFolder(app.key, folderId)
                    dropFeedbackMessage = "Removed ${app.label} from $folderName"
                },
                onSortAlphabetically = viewModel::sortFolderAppsAlphabetically,
                onRenameFolder = viewModel::renameFolder,
                onEditAppsClick = { folderId ->
                    viewModel.showDialog(DrawerDialog.EditFolderApps(folderId))
                },
                onDeleteFolderClick = viewModel::deleteFolder,
            )

            androidx.compose.animation.AnimatedVisibility(
                visible = dropFeedbackMessage != null,
                enter = fadeIn(tween(120)),
                exit = fadeOut(tween(150)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 20.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.inverseSurface,
                    shadowElevation = 6.dp,
                ) {
                    Text(
                        text = dropFeedbackMessage.orEmpty(),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.inverseOnSurface,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                    )
                }
            }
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
                columns = layoutSpec.pickerColumns,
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
                    columns = layoutSpec.pickerColumns,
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
            val uninstallLabel = remember(dialog.app.packageName) {
                viewModel.repository.uninstallActionLabel(dialog.app.packageName)
            }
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
                onAppInfo = {
                    onBeforeOpenExternalScreen()
                    viewModel.openAppInfo(dialog.app)
                },
                uninstallLabel = uninstallLabel,
                onUninstall = {
                    onBeforeOpenExternalScreen()
                    viewModel.uninstallApp(dialog.app)
                },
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
                columns = layoutSpec.pickerColumns,
                onDismiss = viewModel::dismissDialog,
                onToggleAppHidden = viewModel::setAppHidden,
                onUnhideAll = viewModel::unhideAllApps,
            )
        }

        DrawerDialog.Settings -> {
            DrawerSettingsSheet(
                settings = state.settings,
                folderCount = state.folders.size,
                hiddenAppCount = state.hiddenAppCount,
                hasNotificationAccess = state.hasNotificationAccess,
                hasAccessibilityAccess = state.hasAccessibilityAccess,
                effectiveColumns = layoutSpec.gridColumns,
                effectiveIconSize = layoutSpec.iconSize,
                isUnfoldedOrLarge = layoutSpec.isUnfoldedOrLarge,
                onDismiss = viewModel::dismissDialog,
                onManageHiddenApps = {
                    viewModel.showDialog(DrawerDialog.HiddenApps)
                },
                onExportBackup = triggerExportBackup,
                onImportBackup = triggerImportBackup,
                onOpenNotificationAccessSettings = {
                    onBeforeOpenExternalScreen()
                    viewModel.openNotificationAccessSettings()
                },
                onRequestEnableStockDrawerOverride = {
                    viewModel.showDialog(DrawerDialog.ConfirmEnableStockDrawerOverride)
                },
                onUpdateSettings = viewModel::updateSettings,
            )
        }

        DrawerDialog.ConfirmEnableStockDrawerOverride -> {
            LaunchedEffect(state.hasAccessibilityAccess) {
                if (state.hasAccessibilityAccess) {
                    viewModel.showDialog(DrawerDialog.Settings)
                }
            }
            EnableStockDrawerOverrideDialog(
                onDismiss = {
                    viewModel.showDialog(DrawerDialog.Settings)
                },
                onOpenAppInfo = {
                    onBeforeOpenExternalScreen()
                    viewModel.openOwnAppInfo()
                },
                onOpenAccessibilitySettings = {
                    onBeforeOpenExternalScreen()
                    viewModel.openAccessibilitySettings()
                },
            )
        }

        is DrawerDialog.ConfirmImportBackup -> {
            ConfirmImportBackupDialog(
                backup = dialog.backup,
                installedAppKeys = installedAppKeys,
                onDismiss = {
                    viewModel.showDialog(DrawerDialog.Settings)
                },
                onConfirm = {
                    val message = viewModel.applyBackup(dialog.backup)
                    Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                },
            )
        }

        null -> Unit
    }
    }
    }
}
