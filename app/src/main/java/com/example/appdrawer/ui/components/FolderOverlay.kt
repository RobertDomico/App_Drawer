package com.example.appdrawer.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.selectAll
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.appdrawer.R
import com.example.appdrawer.data.AppRepository
import com.example.appdrawer.model.AppEntry
import com.example.appdrawer.model.DrawerItem
import com.example.appdrawer.model.IconShape

@Composable
fun FolderOverlay(
    folderItem: DrawerItem.Folder?,
    repository: AppRepository,
    iconShape: IconShape,
    notificationCounts: Map<String, Int>,
    newAppKeys: Set<String> = emptySet(),
    maxColumns: Int = 4,
    maxGridHeight: Dp = 420.dp,
    iconSize: Dp = 50.dp,
    isUnfoldedOrLarge: Boolean = false,
    initiallyEditingName: Boolean = false,
    onConsumeInitialNameEdit: () -> Unit = {},
    onDismiss: () -> Unit,
    onAppClick: (AppEntry) -> Unit,
    onAppLongClick: (AppEntry, folderId: String) -> Unit,
    onReorderApps: (folderId: String, fromIndex: Int, toIndex: Int) -> Unit,
    onRemoveAppFromFolder: (app: AppEntry, folderId: String, folderName: String) -> Unit,
    onSortAlphabetically: (folderId: String) -> Unit,
    onRenameFolder: (folderId: String, newName: String) -> Unit,
    onEditAppsClick: (folderId: String) -> Unit,
    onDeleteFolderClick: (folderId: String) -> Unit,
) {
    if (folderItem != null) {
        BackHandler(onBack = onDismiss)
    }

    // Keep last non-null folder so exit animation renders smoothly
    var displayedFolder by remember { mutableStateOf(folderItem) }
    if (folderItem != null) {
        displayedFolder = folderItem
    }

    AnimatedVisibility(
        visible = folderItem != null,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(150)),
    ) {
        val active = displayedFolder ?: return@AnimatedVisibility
        val density = LocalDensity.current
        val outsideMarginPx = with(density) { 12.dp.toPx() }
        var overlayTopLeftInWindow by remember { mutableStateOf(Offset.Zero) }
        var folderCardBoundsInWindow by remember { mutableStateOf(Rect.Zero) }
        var gridTopLeftInWindow by remember { mutableStateOf(Offset.Zero) }

        val folderGridState = rememberLazyGridState()
        val dragDropState = rememberGridDragDropState(
            lazyGridState = folderGridState,
            headerItemCount = 0,
            itemCount = active.apps.size,
            canDrag = { active.apps.isNotEmpty() },
            onMove = { from, to ->
                if (active.apps.size > 1) {
                    onReorderApps(active.folder.id, from, to)
                }
            },
            isPointerOutside = { pointerInGrid ->
                if (folderCardBoundsInWindow.isEmpty) {
                    false
                } else {
                    val pointerInWindow = gridTopLeftInWindow + pointerInGrid
                    !folderCardBoundsInWindow.inflate(outsideMarginPx).contains(pointerInWindow)
                }
            },
            onDropOutside = { index ->
                active.apps.getOrNull(index)?.let { app ->
                    onRemoveAppFromFolder(app, active.folder.id, active.folder.name)
                }
            },
            onLongPressWithoutDrag = { index ->
                active.apps.getOrNull(index)?.let { app ->
                    onAppLongClick(app, active.folder.id)
                }
            },
        )

        LaunchedEffect(folderItem?.folder?.id) {
            if (folderItem == null) {
                dragDropState.onDragCancel()
            }
        }

        val cardAlpha by animateFloatAsState(
            targetValue = if (dragDropState.isDraggedOutside) 0.72f else 1f,
            animationSpec = tween(durationMillis = 120),
            label = "folderCardDragOutAlpha",
        )

        var isEditingName by rememberSaveable(active.folder.id) { mutableStateOf(false) }
        val nameState = rememberTextFieldState(initialText = active.folder.name)
        val focusRequester = remember { FocusRequester() }

        LaunchedEffect(active.folder.id, initiallyEditingName) {
            if (initiallyEditingName) {
                nameState.setTextAndPlaceCursorAtEnd(active.folder.name)
                nameState.edit { selectAll() }
                isEditingName = true
                onConsumeInitialNameEdit()
            }
        }

        LaunchedEffect(active.folder.id, active.folder.name) {
            if (!isEditingName) {
                nameState.setTextAndPlaceCursorAtEnd(active.folder.name)
            }
        }

        LaunchedEffect(isEditingName) {
            if (isEditingName) {
                focusRequester.requestFocus()
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    overlayTopLeftInWindow = coords.positionInWindow()
                }
                .background(Color.Black.copy(alpha = 0.48f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {
                        if (!dragDropState.isDragging) {
                            if (isEditingName) {
                                val draft = nameState.text.toString()
                                if (draft.isNotBlank() && (draft.trim() != active.folder.name)) {
                                    onRenameFolder(active.folder.id, draft)
                                }
                                isEditingName = false
                            }
                            onDismiss()
                        }
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {

            val gridColumns = folderGridColumns(active.apps.size, maxColumns)
            val cardMaxWidth = when {
                active.apps.isEmpty() -> 300.dp
                gridColumns <= 2 -> if (isUnfoldedOrLarge) 300.dp else 280.dp
                gridColumns == 3 -> if (isUnfoldedOrLarge) 348.dp else 316.dp
                gridColumns == 4 -> if (isUnfoldedOrLarge) 440.dp else 388.dp
                else -> 520.dp
            }

            AnimatedVisibility(
                visible = folderItem != null,
                enter = scaleIn(initialScale = 0.88f, animationSpec = tween(200)) + fadeIn(tween(180)),
                exit = scaleOut(targetScale = 0.90f, animationSpec = tween(150)) + fadeOut(tween(140)),
            ) {
                Surface(
                    modifier = Modifier
                        .padding(horizontal = 24.dp)
                        .widthIn(max = cardMaxWidth)
                        .fillMaxWidth()
                        .alpha(cardAlpha)
                        .onGloballyPositioned { coords ->
                            folderCardBoundsInWindow = coords.boundsInWindow()
                        }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        ),
                    shape = RoundedCornerShape(32.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    tonalElevation = 6.dp,
                    shadowElevation = 12.dp,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 18.dp, bottom = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        // Folder header with inline editable title & actions
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 24.dp, end = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (isEditingName) {
                                BasicTextField(
                                    state = nameState,
                                    lineLimits = TextFieldLineLimits.SingleLine,
                                    textStyle = MaterialTheme.typography.titleLarge.copy(
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                    onKeyboardAction = {
                                        val draft = nameState.text.toString()
                                        if (draft.isNotBlank()) {
                                            onRenameFolder(active.folder.id, draft)
                                        }
                                        isEditingName = false
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .focusRequester(focusRequester),
                                )
                                IconButton(
                                    onClick = {
                                        val draft = nameState.text.toString()
                                        if (draft.isNotBlank()) {
                                            onRenameFolder(active.folder.id, draft)
                                        }
                                        isEditingName = false
                                    },
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_check),
                                        contentDescription = "Save name",
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            } else {
                                Text(
                                    text = active.folder.name,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable {
                                            nameState.setTextAndPlaceCursorAtEnd(active.folder.name)
                                            isEditingName = true
                                        },
                                )
                                IconButton(
                                    onClick = { onSortAlphabetically(active.folder.id) },
                                    enabled = active.apps.size > 1,
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_sort_by_alpha),
                                        contentDescription = "Sort apps alphabetically",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                            alpha = if (active.apps.size > 1) 1f else 0.38f,
                                        ),
                                    )
                                }
                                IconButton(onClick = { onEditAppsClick(active.folder.id) }) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_add),
                                        contentDescription = "Add or edit apps",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(onClick = { onDeleteFolderClick(active.folder.id) }) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_delete),
                                        contentDescription = "Delete folder",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        if (active.apps.isEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 32.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = "This folder is empty",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(modifier = Modifier.height(14.dp))
                                FilledTonalButton(
                                    onClick = { onEditAppsClick(active.folder.id) },
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_add),
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Add apps")
                                }
                            }
                        } else {
                            val singleColWidth = if (isUnfoldedOrLarge) 108.dp else 96.dp
                            val twoColWidth = if (isUnfoldedOrLarge) 216.dp else 192.dp
                            val gridBoxModifier = when (gridColumns) {
                                1 -> Modifier
                                    .padding(horizontal = 12.dp)
                                    .widthIn(max = singleColWidth)
                                    .fillMaxWidth()
                                    .heightIn(max = maxGridHeight)

                                2 -> Modifier
                                    .padding(horizontal = 12.dp)
                                    .widthIn(max = twoColWidth)
                                    .fillMaxWidth()
                                    .heightIn(max = maxGridHeight)

                                else -> Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                                    .heightIn(max = maxGridHeight)
                            }

                            Box(modifier = gridBoxModifier) {
                                LazyVerticalGrid(
                                    columns = GridCells.Fixed(gridColumns),
                                    state = folderGridState,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .onGloballyPositioned { coords ->
                                            gridTopLeftInWindow = coords.positionInWindow()
                                        }
                                        .gridDragDropGesture(dragDropState),
                                    contentPadding = PaddingValues(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(
                                        if (isUnfoldedOrLarge) 4.dp else 2.dp,
                                    ),
                                    verticalArrangement = Arrangement.spacedBy(
                                        if (isUnfoldedOrLarge) 4.dp else 2.dp,
                                    ),
                                ) {
                                    items(
                                        items = active.apps,
                                        key = { it.key },
                                    ) { app ->
                                        val isBeingDragged = dragDropState.draggingKey == app.key
                                        AppGridTile(
                                            app = app,
                                            repository = repository,
                                            iconSize = iconSize,
                                            iconShape = iconShape,
                                            notificationCount = notificationCounts[app.packageName] ?: 0,
                                            isNew = app.key in newAppKeys,
                                            badgeBorderColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            onClick = {
                                                if (!dragDropState.isDragging) {
                                                    onAppClick(app)
                                                }
                                            },
                                            onLongClick = null,
                                            modifier = Modifier
                                                .animateItem()
                                                .alpha(if (isBeingDragged) 0f else 1f),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Render floating dragged app above the folder card so it can smoothly move outside
            val draggedApp = active.apps.firstOrNull {
                it.key == dragDropState.draggingKey
            }
            if (draggedApp != null) {
                DragOverlayItem(
                    dragDropState = dragDropState,
                    modifier = Modifier.align(Alignment.TopStart),
                    originOffset = gridTopLeftInWindow - overlayTopLeftInWindow,
                ) {
                    AppGridTile(
                        app = draggedApp,
                        repository = repository,
                        iconSize = iconSize,
                        iconShape = iconShape,
                        notificationCount = notificationCounts[draggedApp.packageName] ?: 0,
                        isNew = draggedApp.key in newAppKeys,
                        badgeBorderColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        onClick = null,
                        onLongClick = null,
                    )
                }
            }

            AnimatedVisibility(
                visible = dragDropState.isDraggedOutside,
                enter = fadeIn(tween(120)),
                exit = fadeOut(tween(150)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 20.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shadowElevation = 6.dp,
                ) {
                    Text(
                        text = "Drop to remove from ${active.folder.name}",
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

private fun folderGridColumns(itemCount: Int, maxColumns: Int = 4): Int = when {
    itemCount <= 1 -> 1
    itemCount <= 4 -> 2
    itemCount <= 9 -> 3
    itemCount <= 16 -> minOf(4, maxColumns)
    else -> maxColumns
}
