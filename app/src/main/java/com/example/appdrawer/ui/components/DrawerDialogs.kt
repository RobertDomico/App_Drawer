package com.example.appdrawer.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.appdrawer.R
import com.example.appdrawer.data.AppRepository
import com.example.appdrawer.data.DrawerBackup
import com.example.appdrawer.data.DrawerBackupCodec
import com.example.appdrawer.model.AppEntry
import com.example.appdrawer.model.AppFolder
import com.example.appdrawer.model.DrawerSettings
import com.example.appdrawer.model.FolderPlacement
import com.example.appdrawer.model.IconShape
import com.example.appdrawer.model.NotificationBadgeColor
import com.example.appdrawer.model.searchMatchRank
import com.example.appdrawer.model.toComposeShape
import java.text.Collator
import kotlin.math.roundToInt

val LocalInOverlayWindow = staticCompositionLocalOf { false }

private val StringSetSaver: Saver<Set<String>, List<String>> = Saver(
    save = { it.toList() },
    restore = { it.toSet() },
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DrawerBottomSheet(
    onDismissRequest: () -> Unit,
    expandedOnly: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!LocalInOverlayWindow.current) {
        if (expandedOnly) {
            val sheetState = rememberBottomSheetState(
                initialValue = SheetValue.Hidden,
                enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
            )
            ModalBottomSheet(
                onDismissRequest = onDismissRequest,
                sheetState = sheetState,
                content = content,
            )
        } else {
            ModalBottomSheet(
                onDismissRequest = onDismissRequest,
                content = content,
            )
        }
        return
    }

    BackHandler(onBack = onDismissRequest)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.42f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismissRequest,
            ),
    ) {
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .statusBarsPadding()
                .padding(top = 24.dp)
                .fillMaxWidth()
                .widthIn(max = 640.dp)
                .imePadding()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 1.dp,
            shadowElevation = 8.dp,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                BottomSheetDefaults.DragHandle()
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    content = content,
                )
            }
        }
    }
}

@Composable
private fun DrawerAlertDialog(
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
) {
    if (!LocalInOverlayWindow.current) {
        AlertDialog(
            onDismissRequest = onDismissRequest,
            title = title,
            text = text,
            confirmButton = confirmButton,
            dismissButton = dismissButton,
        )
        return
    }

    BackHandler(onBack = onDismissRequest)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.42f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismissRequest,
            )
            .imePadding()
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(min = 280.dp, max = 520.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            shadowElevation = 12.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
            ) {
                CompositionLocalProvider(
                    LocalContentColor provides MaterialTheme.colorScheme.onSurface,
                ) {
                    ProvideTextStyle(MaterialTheme.typography.headlineSmall) {
                        title()
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                CompositionLocalProvider(
                    LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant,
                ) {
                    ProvideTextStyle(MaterialTheme.typography.bodyMedium) {
                        text()
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    dismissButton?.invoke()
                    confirmButton()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderAppPickerSheet(
    title: String,
    confirmLabel: String,
    showNameInput: Boolean,
    initialName: String,
    allApps: List<AppEntry>,
    initialSelectedKeys: Set<String>,
    repository: AppRepository,
    iconShape: IconShape,
    columns: Int = 1,
    onDismiss: () -> Unit,
    onConfirm: (name: String, selectedKeys: List<String>) -> Unit,
) {
    var folderName by rememberSaveable(initialName) { mutableStateOf(initialName) }
    var filterQuery by rememberSaveable { mutableStateOf("") }
    var selectedKeys by rememberSaveable(initialSelectedKeys, stateSaver = StringSetSaver) {
        mutableStateOf(initialSelectedKeys)
    }

    val displayedApps = remember(allApps, filterQuery, initialSelectedKeys) {
        if (filterQuery.isBlank()) {
            if (initialSelectedKeys.isNotEmpty()) {
                allApps.sortedByDescending { it.key in initialSelectedKeys }
            } else {
                allApps
            }
        } else {
            val q = filterQuery.trim()
            allApps
                .mapNotNull { app ->
                    val rank = searchMatchRank(app.label, q)
                    if (rank > 0) app to rank else null
                }
                .sortedByDescending { it.second }
                .map { it.first }
        }
    }

    DrawerBottomSheet(
        onDismissRequest = onDismiss,
        expandedOnly = true,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.86f)
                .navigationBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Button(
                    onClick = { onConfirm(folderName, selectedKeys.toList()) },
                    enabled = !showNameInput || folderName.isNotBlank(),
                ) {
                    val countSuffix = if (selectedKeys.isNotEmpty()) " (${selectedKeys.size})" else ""
                    Text("$confirmLabel$countSuffix")
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (showNameInput) {
                OutlinedTextField(
                    value = folderName,
                    onValueChange = { folderName = it },
                    label = { Text("Folder name") },
                    placeholder = { Text("e.g. Social, Games, Finance") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                )
                Spacer(modifier = Modifier.height(10.dp))
            }

            OutlinedTextField(
                value = filterQuery,
                onValueChange = { filterQuery = it },
                placeholder = { Text("Filter apps") },
                singleLine = true,
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_search),
                        contentDescription = null,
                    )
                },
                trailingIcon = if (filterQuery.isNotEmpty()) {
                    {
                        IconButton(onClick = { filterQuery = "" }) {
                            Icon(
                                painter = painterResource(R.drawable.ic_close),
                                contentDescription = "Clear filter",
                            )
                        }
                    }
                } else null,
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
            )

            Spacer(modifier = Modifier.height(8.dp))

            if (displayedApps.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (allApps.isEmpty()) {
                            "All apps are already in other folders"
                        } else {
                            "No matching apps"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                val gridColumns = columns.coerceAtLeast(1)
                LazyVerticalGrid(
                    columns = GridCells.Fixed(gridColumns),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(
                        horizontal = if (gridColumns > 1) 12.dp else 0.dp,
                        vertical = 4.dp,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(if (gridColumns > 1) 8.dp else 0.dp),
                ) {
                    gridItems(
                        items = displayedApps,
                        key = { it.key },
                    ) { app ->
                        val isChecked = app.key in selectedKeys
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .toggleable(
                                    value = isChecked,
                                    role = Role.Checkbox,
                                    onValueChange = { checked ->
                                        selectedKeys = if (checked) {
                                            selectedKeys + app.key
                                        } else {
                                            selectedKeys - app.key
                                        }
                                    },
                                )
                                .padding(
                                    horizontal = if (gridColumns > 1) 10.dp else 20.dp,
                                    vertical = 8.dp,
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AppIconImage(
                                app = app,
                                repository = repository,
                                size = 40.dp,
                                iconShape = iconShape,
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Text(
                                text = app.label,
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Checkbox(
                                checked = isChecked,
                                onCheckedChange = null,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HiddenAppsSheet(
    allApps: List<AppEntry>,
    hiddenAppKeys: Set<String>,
    repository: AppRepository,
    iconShape: IconShape,
    columns: Int = 1,
    onDismiss: () -> Unit,
    onToggleAppHidden: (appKey: String, hidden: Boolean) -> Unit,
    onUnhideAll: () -> Unit,
) {
    var filterQuery by rememberSaveable { mutableStateOf("") }
    val initialHidden = rememberSaveable(saver = StringSetSaver) { hiddenAppKeys }

    val displayedApps = remember(allApps, filterQuery, initialHidden) {
        if (filterQuery.isBlank()) {
            if (initialHidden.isNotEmpty()) {
                allApps.sortedByDescending { it.key in initialHidden }
            } else {
                allApps
            }
        } else {
            val q = filterQuery.trim()
            allApps
                .mapNotNull { app ->
                    val rank = searchMatchRank(app.label, q)
                    if (rank > 0) app to rank else null
                }
                .sortedByDescending { it.second }
                .map { it.first }
        }
    }

    DrawerBottomSheet(
        onDismissRequest = onDismiss,
        expandedOnly = true,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.86f)
                .navigationBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Hidden apps",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Toggle apps to hide from your drawer",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (hiddenAppKeys.isNotEmpty()) {
                    TextButton(onClick = onUnhideAll) {
                        Text("Unhide all")
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = filterQuery,
                onValueChange = { filterQuery = it },
                placeholder = { Text("Filter apps") },
                singleLine = true,
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_search),
                        contentDescription = null,
                    )
                },
                trailingIcon = if (filterQuery.isNotEmpty()) {
                    {
                        IconButton(onClick = { filterQuery = "" }) {
                            Icon(
                                painter = painterResource(R.drawable.ic_close),
                                contentDescription = "Clear filter",
                            )
                        }
                    }
                } else null,
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
            )

            Spacer(modifier = Modifier.height(8.dp))

            val gridColumns = columns.coerceAtLeast(1)
            LazyVerticalGrid(
                columns = GridCells.Fixed(gridColumns),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(
                    horizontal = if (gridColumns > 1) 12.dp else 0.dp,
                    vertical = 4.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(if (gridColumns > 1) 8.dp else 0.dp),
            ) {
                gridItems(
                    items = displayedApps,
                    key = { it.key },
                ) { app ->
                    val isHidden = app.key in hiddenAppKeys
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .toggleable(
                                value = isHidden,
                                role = Role.Switch,
                                onValueChange = { checked -> onToggleAppHidden(app.key, checked) },
                            )
                            .padding(
                                horizontal = if (gridColumns > 1) 10.dp else 20.dp,
                                vertical = 8.dp,
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AppIconImage(
                            app = app,
                            repository = repository,
                            size = 40.dp,
                            iconShape = iconShape,
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = app.label,
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (isHidden) {
                                Text(
                                    text = "Hidden",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = isHidden,
                            onCheckedChange = null,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppOptionsSheet(
    app: AppEntry,
    containingFolder: AppFolder?,
    hasAnyFolders: Boolean,
    repository: AppRepository,
    iconShape: IconShape,
    onDismiss: () -> Unit,
    onAddOrMoveToFolder: () -> Unit,
    onCreateFolderWithApp: () -> Unit,
    onRemoveFromFolder: () -> Unit,
    onHideApp: () -> Unit,
    onAppInfo: () -> Unit,
    uninstallLabel: String? = "Uninstall",
    onUninstall: () -> Unit,
) {
    DrawerBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 16.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppIconImage(
                    app = app,
                    repository = repository,
                    size = 44.dp,
                    iconShape = iconShape,
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = app.label,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = app.packageName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            HorizontalDivider(modifier = Modifier.padding(horizontal = 20.dp))
            Spacer(modifier = Modifier.height(4.dp))

            if (containingFolder != null) {
                SheetActionRow(
                    iconRes = R.drawable.ic_remove_circle,
                    title = "Remove from \"${containingFolder.name}\"",
                    onClick = onRemoveFromFolder,
                )
            }

            if (hasAnyFolders) {
                SheetActionRow(
                    iconRes = R.drawable.ic_folder,
                    title = if (containingFolder != null) "Move to another folder" else "Add to folder",
                    onClick = onAddOrMoveToFolder,
                )
            }

            SheetActionRow(
                iconRes = R.drawable.ic_create_new_folder,
                title = "Create new folder with app",
                onClick = onCreateFolderWithApp,
            )

            SheetActionRow(
                iconRes = R.drawable.ic_visibility_off,
                title = "Hide app",
                onClick = onHideApp,
            )

            SheetActionRow(
                iconRes = R.drawable.ic_info,
                title = "App info",
                onClick = onAppInfo,
            )

            if (uninstallLabel != null) {
                SheetActionRow(
                    iconRes = R.drawable.ic_delete,
                    title = uninstallLabel,
                    tint = MaterialTheme.colorScheme.error,
                    onClick = onUninstall,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PickFolderSheet(
    app: AppEntry,
    folders: List<AppFolder>,
    allAppsByKey: Map<String, AppEntry>,
    currentFolderId: String?,
    repository: AppRepository,
    iconShape: IconShape,
    onDismiss: () -> Unit,
    onSelectFolder: (AppFolder) -> Unit,
    onCreateNewFolder: () -> Unit,
) {
    DrawerBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 16.dp),
        ) {
            Text(
                text = if (currentFolderId != null) {
                    "Move \"${app.label}\" to"
                } else {
                    "Add \"${app.label}\" to folder"
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )

            val candidateFolders = remember(folders, currentFolderId) {
                val collator = Collator.getInstance().apply {
                    strength = Collator.PRIMARY
                }
                folders
                    .filterNot { it.id == currentFolderId }
                    .sortedWith { a, b ->
                        val cmp = collator.compare(a.name, b.name)
                        if (cmp != 0) cmp else a.id.compareTo(b.id)
                    }
            }

            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
            ) {
                items(candidateFolders, key = { it.id }) { folder ->
                    val folderApps = remember(folder.appKeys, allAppsByKey) {
                        folder.appKeys.mapNotNull { allAppsByKey[it] }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectFolder(folder) }
                            .padding(horizontal = 24.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FolderPreviewIcon(
                            apps = folderApps,
                            repository = repository,
                            size = 42.dp,
                            iconShape = iconShape,
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = folder.name,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = "${folderApps.size} ${if (folderApps.size == 1) "app" else "apps"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                item {
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
                    SheetActionRow(
                        iconRes = R.drawable.ic_create_new_folder,
                        title = "New folder",
                        onClick = onCreateNewFolder,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderOptionsSheet(
    folder: AppFolder,
    folderApps: List<AppEntry>,
    repository: AppRepository,
    iconShape: IconShape,
    onDismiss: () -> Unit,
    onEditApps: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    DrawerBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 16.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FolderPreviewIcon(
                    apps = folderApps,
                    repository = repository,
                    size = 44.dp,
                    iconShape = iconShape,
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = folder.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${folderApps.size} ${if (folderApps.size == 1) "app" else "apps"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            HorizontalDivider(modifier = Modifier.padding(horizontal = 20.dp))
            Spacer(modifier = Modifier.height(4.dp))

            SheetActionRow(
                iconRes = R.drawable.ic_add,
                title = "Add or remove apps",
                onClick = onEditApps,
            )
            SheetActionRow(
                iconRes = R.drawable.ic_edit,
                title = "Rename folder",
                onClick = onRename,
            )
            SheetActionRow(
                iconRes = R.drawable.ic_delete,
                title = "Delete folder",
                subtitle = "Apps stay in your drawer",
                tint = MaterialTheme.colorScheme.error,
                onClick = onDelete,
            )
        }
    }
}

@Composable
fun RenameFolderDialog(
    currentName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var name by rememberSaveable(currentName) { mutableStateOf(currentName) }
    DrawerAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename folder") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Folder name") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(name) },
                enabled = name.isNotBlank(),
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DrawerSettingsSheet(
    settings: DrawerSettings,
    folderCount: Int,
    hiddenAppCount: Int,
    hasNotificationAccess: Boolean,
    hasAccessibilityAccess: Boolean,
    effectiveColumns: Int = settings.columns,
    effectiveIconSize: Dp = 56.dp,
    isUnfoldedOrLarge: Boolean = false,
    onDismiss: () -> Unit,
    onManageHiddenApps: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onOpenNotificationAccessSettings: () -> Unit,
    onRequestEnableStockDrawerOverride: () -> Unit,
    onUpdateSettings: ((DrawerSettings) -> DrawerSettings) -> Unit,
) {
    DrawerBottomSheet(
        onDismissRequest = onDismiss,
        expandedOnly = true,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
        ) {
            Text(
                text = "App drawer settings",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Icon shape",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (shapeOption in IconShape.entries) {
                    val selected = settings.iconShape == shapeOption
                    val previewShape = remember(shapeOption) { shapeOption.toComposeShape() }
                    FilterChip(
                        selected = selected,
                        onClick = { onUpdateSettings { it.copy(iconShape = shapeOption) } },
                        leadingIcon = {
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(previewShape)
                                    .background(
                                        if (selected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                        },
                                    )
                                    .border(
                                        width = 0.75.dp,
                                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                                        shape = previewShape,
                                    ),
                            )
                        },
                        label = { Text(shapeOption.displayName) },
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Grid columns",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilterChip(
                    selected = settings.columns == 4,
                    onClick = { onUpdateSettings { it.copy(columns = 4) } },
                    label = { Text("4 columns") },
                )
                FilterChip(
                    selected = settings.columns == 5,
                    onClick = { onUpdateSettings { it.copy(columns = 5) } },
                    label = { Text("5 columns (Pixel default)") },
                )
            }
            Text(
                text = if (isUnfoldedOrLarge) {
                    "Adapting to $effectiveColumns columns on this unfolded screen"
                } else {
                    "Expands to ${settings.columns + 2}–${settings.columns + 3} columns when unfolded"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )

            Spacer(modifier = Modifier.height(16.dp))

            val iconSizeSliderState = remember {
                SliderState(
                    value = settings.iconSizePercent.toFloat(),
                    trackRange = DrawerSettings.MIN_ICON_SIZE_PERCENT.toFloat()..
                        DrawerSettings.MAX_ICON_SIZE_PERCENT.toFloat(),
                )
            }
            LaunchedEffect(settings.iconSizePercent) {
                if (iconSizeSliderState.value.roundToInt() != settings.iconSizePercent) {
                    iconSizeSliderState.value = settings.iconSizePercent.toFloat()
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Icon size",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "${settings.iconSizePercent}% (${effectiveIconSize.value.roundToInt()} dp)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (settings.iconSizePercent != DrawerSettings.DEFAULT_ICON_SIZE_PERCENT) {
                        Text(
                            text = "Reset",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    iconSizeSliderState.value =
                                        DrawerSettings.DEFAULT_ICON_SIZE_PERCENT.toFloat()
                                    onUpdateSettings {
                                        it.copy(
                                            iconSizePercent = DrawerSettings.DEFAULT_ICON_SIZE_PERCENT,
                                        )
                                    }
                                }
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            Slider(
                state = iconSizeSliderState,
                onValueChange = { raw ->
                    iconSizeSliderState.value = raw
                    val rounded = raw.roundToInt().coerceIn(
                        DrawerSettings.MIN_ICON_SIZE_PERCENT,
                        DrawerSettings.MAX_ICON_SIZE_PERCENT,
                    )
                    if (rounded != settings.iconSizePercent) {
                        onUpdateSettings { it.copy(iconSizePercent = rounded) }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Smaller",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "Pixel default",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "Larger",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "Folder position",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilterChip(
                    selected = settings.folderPlacement == FolderPlacement.TOP,
                    onClick = {
                        onUpdateSettings { it.copy(folderPlacement = FolderPlacement.TOP) }
                    },
                    label = { Text("Pinned at top") },
                )
                FilterChip(
                    selected = settings.folderPlacement == FolderPlacement.ALPHABETICAL,
                    onClick = {
                        onUpdateSettings {
                            it.copy(folderPlacement = FolderPlacement.ALPHABETICAL)
                        }
                    },
                    label = { Text("Alphabetical (A–Z)") },
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(6.dp))

            SettingsSwitchRow(
                title = "Always open keyboard",
                subtitle = "Focus search and open the keyboard when opening the drawer",
                checked = settings.alwaysOpenKeyboard,
                onCheckedChange = { checked ->
                    onUpdateSettings { it.copy(alwaysOpenKeyboard = checked) }
                },
            )

            SettingsSwitchRow(
                title = "Themed icons",
                subtitle = "Use monochrome Material You icons matching your theme",
                checked = settings.themedIcons,
                onCheckedChange = { checked ->
                    onUpdateSettings { it.copy(themedIcons = checked) }
                },
            )

            SettingsSwitchRow(
                title = "Hide foldered apps from main list",
                subtitle = "Keep apps inside folders out of the main grid",
                checked = settings.hideAppsInFolders,
                onCheckedChange = { checked ->
                    onUpdateSettings { it.copy(hideAppsInFolders = checked) }
                },
            )

            SettingsSwitchRow(
                title = "Show suggested apps",
                subtitle = "Display a top row of your recent and frequent apps",
                checked = settings.showSuggestions,
                onCheckedChange = { checked ->
                    onUpdateSettings { it.copy(showSuggestions = checked) }
                },
            )

            SettingsSwitchRow(
                title = "New app indicator",
                subtitle = "Show a NEW badge on apps installed in the last 7 days",
                checked = settings.showNewAppBadge,
                onCheckedChange = { checked ->
                    onUpdateSettings { it.copy(showNewAppBadge = checked) }
                },
            )

            if (hasNotificationAccess) {
                SettingsSwitchRow(
                    title = "Notification dots",
                    subtitle = "Show a badge on apps and folders with active notifications",
                    checked = settings.showNotificationDots,
                    onCheckedChange = { checked ->
                        onUpdateSettings { it.copy(showNotificationDots = checked) }
                    },
                )

                AnimatedVisibility(visible = settings.showNotificationDots) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        SettingsSwitchRow(
                            title = "Show notification count",
                            subtitle = "Display unread notification counts inside badges",
                            checked = settings.showNotificationCount,
                            onCheckedChange = { checked ->
                                onUpdateSettings { it.copy(showNotificationCount = checked) }
                            },
                        )

                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Dot color",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            NotificationBadge(
                                count = 3,
                                borderColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                dotSize = 12.dp,
                                style = NotificationBadgeStyle(
                                    showCount = settings.showNotificationCount,
                                    color = settings.notificationBadgeColor,
                                ),
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            for (colorOption in NotificationBadgeColor.entries) {
                                val selected = settings.notificationBadgeColor == colorOption
                                val (swatchColor, _) = colorOption.resolveBadgeColors()
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        onUpdateSettings {
                                            it.copy(notificationBadgeColor = colorOption)
                                        }
                                    },
                                    leadingIcon = {
                                        Box(
                                            modifier = Modifier
                                                .size(14.dp)
                                                .clip(CircleShape)
                                                .background(swatchColor)
                                                .border(
                                                    width = 1.dp,
                                                    color = MaterialTheme.colorScheme.outline.copy(
                                                        alpha = 0.45f,
                                                    ),
                                                    shape = CircleShape,
                                                ),
                                        )
                                    },
                                    label = { Text(colorOption.displayName) },
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenNotificationAccessSettings)
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_notifications),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Notification dots",
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Text(
                            text = "Grant notification access in Settings to enable",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    TextButton(onClick = onOpenNotificationAccessSettings) {
                        Text("Enable")
                    }
                }
            }

            if (hasAccessibilityAccess) {
                SettingsSwitchRow(
                    title = "Replace stock app drawer",
                    subtitle = "Draw App Drawer directly over your Pixel Launcher stock drawer on swipe-up",
                    checked = settings.replaceStockDrawer,
                    onCheckedChange = { checked ->
                        onUpdateSettings { it.copy(replaceStockDrawer = checked) }
                    },
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onRequestEnableStockDrawerOverride)
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_swipe_up),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Replace stock app drawer",
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Text(
                            text = "Enable Accessibility overlay to cover Pixel Launcher's stock drawer",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    TextButton(onClick = onRequestEnableStockDrawerOverride) {
                        Text("Enable")
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onManageHiddenApps)
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_visibility_off),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Hidden apps",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        text = if (hiddenAppCount == 0) {
                            "No apps hidden"
                        } else {
                            "$hiddenAppCount ${if (hiddenAppCount == 1) "app" else "apps"} hidden"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(
                    painter = painterResource(R.drawable.ic_visibility),
                    contentDescription = "Manage hidden apps",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }

            Spacer(modifier = Modifier.height(4.dp))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "Backup & restore",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onExportBackup)
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_backup_export),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Export backup (JSON)",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        text = "Save ${DrawerBackupCodec.formatCountsSummary(folderCount, hiddenAppCount)}, and settings",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onImportBackup)
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_backup_import),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Import backup (JSON)",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        text = "Restore folders, hidden apps, and settings from a file",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
fun ConfirmImportBackupDialog(
    backup: DrawerBackup,
    installedAppKeys: Set<String>,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val totalFolderAppKeys = remember(backup.folders) {
        backup.folders.sumOf { it.appKeys.size }
    }
    val missingFolderAppCount = remember(backup.folders, installedAppKeys) {
        backup.folders.sumOf { folder -> folder.appKeys.count { it !in installedAppKeys } }
    }
    val folderText = "${backup.folders.size} ${if (backup.folders.size == 1) "folder" else "folders"}"
    val hiddenText =
        "${backup.hiddenAppKeys.size} ${if (backup.hiddenAppKeys.size == 1) "hidden app" else "hidden apps"}"

    DrawerAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Import backup?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "This will replace your current folders, hidden apps, and settings with:",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = buildString {
                        append("• $folderText")
                        if (totalFolderAppKeys > 0) {
                            val appWord = if (totalFolderAppKeys == 1) "app" else "apps"
                            append(" ($totalFolderAppKeys $appWord)")
                        }
                        append("\n• $hiddenText")
                        append("\n• Saved drawer settings")
                        if (backup.launchRecords.isNotEmpty()) {
                            append("\n• Suggested app history")
                        }
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                )
                if (missingFolderAppCount > 0) {
                    Text(
                        text = "$missingFolderAppCount ${if (missingFolderAppCount == 1) "app in this backup isn't" else "apps in this backup aren't"} currently installed on this device; they will appear automatically if installed later.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("Import")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@Composable
fun EnableStockDrawerOverrideDialog(
    onDismiss: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
) {
    DrawerAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Replace stock app drawer") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "App Drawer can run an optional Accessibility overlay that tracks your normal home-screen swipe-up in real time and draws App Drawer directly over your Pixel Launcher stock drawer.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = "Privacy: the service is scoped to your home launcher and never reads text, passwords, notifications, or content inside other apps.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "Tip for sideloaded APKs: if Android blocks the toggle as a restricted setting, tap App info below → ⋮ → Allow restricted settings, then enable \"App Drawer overlay\" in Accessibility.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onOpenAccessibilitySettings) {
                Text("Accessibility settings")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onOpenAppInfo) {
                    Text("App info")
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
            }
        },
    )
}

@Composable
private fun SheetActionRow(
    iconRes: Int,
    title: String,
    subtitle: String? = null,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = tint,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val currentChecked by rememberUpdatedState(checked)
    val currentOnCheckedChange by rememberUpdatedState(onCheckedChange)
    val swipeThresholdPx = with(LocalDensity.current) { 8.dp.toPx() }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Box(
            modifier = Modifier
                .pointerInput(Unit) {
                    var totalDragX = 0f
                    var toggledInGesture = false
                    detectHorizontalDragGestures(
                        onDragStart = {
                            totalDragX = 0f
                            toggledInGesture = false
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            totalDragX += dragAmount
                            if (!toggledInGesture) {
                                if ((totalDragX >= swipeThresholdPx) && !currentChecked) {
                                    toggledInGesture = true
                                    currentOnCheckedChange(true)
                                } else if ((totalDragX <= -swipeThresholdPx) && currentChecked) {
                                    toggledInGesture = true
                                    currentOnCheckedChange(false)
                                }
                            }
                        },
                        onDragEnd = {
                            if (!toggledInGesture) {
                                if ((totalDragX > 0f) && !currentChecked) {
                                    currentOnCheckedChange(true)
                                } else if ((totalDragX < 0f) && currentChecked) {
                                    currentOnCheckedChange(false)
                                }
                            }
                        },
                    )
                }
                .padding(vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Switch(
                checked = checked,
                onCheckedChange = null,
            )
        }
    }
}
