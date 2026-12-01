package com.example.appdrawer.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.appdrawer.R
import com.example.appdrawer.data.AppRepository
import com.example.appdrawer.model.AppEntry
import com.example.appdrawer.model.DrawerItem
import com.example.appdrawer.model.IconShape
import com.example.appdrawer.model.ThemedIconPalette
import com.example.appdrawer.model.toComposeShape

val LocalThemedIconPalette = compositionLocalOf<ThemedIconPalette?> { null }

@Composable
fun AppIconImage(
    app: AppEntry,
    repository: AppRepository,
    size: Dp,
    modifier: Modifier = Modifier,
    iconShape: IconShape = IconShape.CIRCLE,
    themedPalette: ThemedIconPalette? = LocalThemedIconPalette.current,
) {
    val density = LocalDensity.current
    val sizePx = with(density) { size.roundToPx().coerceAtLeast(96) }
    var bitmap by remember(app.key, iconShape, themedPalette) {
        mutableStateOf(repository.getCachedIcon(app.key, iconShape, themedPalette))
    }

    LaunchedEffect(app.key, iconShape, themedPalette, sizePx) {
        if (bitmap == null) {
            bitmap = repository.loadIcon(app, iconShape, sizePx, themedPalette)
        }
    }

    val currentBitmap = bitmap
    if (currentBitmap != null) {
        Image(
            bitmap = currentBitmap,
            contentDescription = app.label,
            filterQuality = FilterQuality.Medium,
            modifier = modifier.size(size),
        )
    } else {
        val placeholderShape = remember(iconShape) { iconShape.toComposeShape() }
        Box(
            modifier = modifier
                .size(size)
                .clip(placeholderShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        )
    }
}

@Composable
fun FolderPreviewIcon(
    apps: List<AppEntry>,
    repository: AppRepository,
    size: Dp,
    modifier: Modifier = Modifier,
    iconShape: IconShape = IconShape.CIRCLE,
) {
    val previewApps = remember(apps) { apps.take(4) }
    val containerShape = remember(iconShape) { iconShape.toComposeShape() }
    val miniIconSize = size * 0.32f
    val innerGap = size * 0.06f

    Box(
        modifier = modifier
            .size(size)
            .clip(containerShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                shape = containerShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (previewApps.isEmpty()) {
            Icon(
                painter = painterResource(R.drawable.ic_folder),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.size(size * 0.46f),
            )
        } else {
            Column(
                verticalArrangement = Arrangement.spacedBy(innerGap),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(innerGap)) {
                    MiniFolderSlot(previewApps.getOrNull(0), repository, miniIconSize, iconShape)
                    MiniFolderSlot(previewApps.getOrNull(1), repository, miniIconSize, iconShape)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(innerGap)) {
                    MiniFolderSlot(previewApps.getOrNull(2), repository, miniIconSize, iconShape)
                    MiniFolderSlot(previewApps.getOrNull(3), repository, miniIconSize, iconShape)
                }
            }
        }
    }
}

@Composable
private fun MiniFolderSlot(
    app: AppEntry?,
    repository: AppRepository,
    size: Dp,
    iconShape: IconShape,
) {
    if (app != null) {
        AppIconImage(
            app = app,
            repository = repository,
            size = size,
            iconShape = iconShape,
        )
    } else {
        Spacer(modifier = Modifier.size(size))
    }
}

@Composable
private fun NotificationDot(
    borderColor: Color,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary)
            .border(width = 1.5.dp, color = borderColor, shape = CircleShape),
    )
}

@Composable
fun AppGridTile(
    app: AppEntry,
    repository: AppRepository,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    iconSize: Dp = 52.dp,
    iconShape: IconShape = IconShape.CIRCLE,
    hasNotification: Boolean = false,
    badgeBorderColor: Color = MaterialTheme.colorScheme.surfaceContainerLowest,
) {
    val haptic = LocalHapticFeedback.current
    val interactionModifier = when {
        (onClick != null) && (onLongClick != null) -> Modifier.combinedClickable(
            onClick = onClick,
            onLongClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onLongClick()
            },
        )

        onClick != null -> Modifier.clickable(onClick = onClick)
        else -> Modifier
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .then(interactionModifier)
            .padding(horizontal = 4.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(modifier = Modifier.size(iconSize)) {
            AppIconImage(
                app = app,
                repository = repository,
                size = iconSize,
                iconShape = iconShape,
            )
            if (hasNotification) {
                NotificationDot(
                    borderColor = badgeBorderColor,
                    size = (iconSize * 0.24f).coerceIn(11.dp, 14.dp),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 1.dp, y = (-1).dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = app.label,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 12.sp,
                lineHeight = 15.sp,
            ),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
fun FolderGridTile(
    folderItem: DrawerItem.Folder,
    repository: AppRepository,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    iconSize: Dp = 52.dp,
    iconShape: IconShape = IconShape.CIRCLE,
    hasNotification: Boolean = false,
    badgeBorderColor: Color = MaterialTheme.colorScheme.surfaceContainerLowest,
) {
    val haptic = LocalHapticFeedback.current
    val interactionModifier = when {
        (onClick != null) && (onLongClick != null) -> Modifier.combinedClickable(
            onClick = onClick,
            onLongClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onLongClick()
            },
        )

        onClick != null -> Modifier.clickable(onClick = onClick)
        else -> Modifier
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .then(interactionModifier)
            .padding(horizontal = 4.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(modifier = Modifier.size(iconSize)) {
            FolderPreviewIcon(
                apps = folderItem.apps,
                repository = repository,
                size = iconSize,
                iconShape = iconShape,
            )
            if (hasNotification) {
                NotificationDot(
                    borderColor = badgeBorderColor,
                    size = (iconSize * 0.24f).coerceIn(11.dp, 14.dp),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 1.dp, y = (-1).dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = folderItem.folder.name,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 12.sp,
                lineHeight = 15.sp,
            ),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF1A1C1E)
@Composable
private fun LauncherIconPreview() {
    Row(
        modifier = Modifier.padding(24.dp),
        horizontalArrangement = Arrangement.spacedBy(24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_launcher_background),
                contentDescription = null,
                modifier = Modifier
                    .size(72.dp)
                    .scale(1.5f),
            )
            Image(
                painter = painterResource(R.drawable.ic_launcher_foreground),
                contentDescription = "App Drawer icon",
                modifier = Modifier
                    .size(72.dp)
                    .scale(1.5f),
            )
        }

        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(Color(0xFFD3E3FD)),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_launcher_monochrome),
                contentDescription = "Themed icon",
                colorFilter = ColorFilter.tint(Color(0xFF041E49)),
                modifier = Modifier
                    .size(72.dp)
                    .scale(1.5f),
            )
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF1A1C1E)
@Composable
private fun IconShapesPreview() {
    Row(
        modifier = Modifier.padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (shape in IconShape.entries) {
            val composeShape = shape.toComposeShape()
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(composeShape)
                    .background(Color(0xFF4A8DF8)),
            )
        }
    }
}
