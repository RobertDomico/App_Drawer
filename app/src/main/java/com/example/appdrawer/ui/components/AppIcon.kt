package com.example.appdrawer.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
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
import androidx.compose.ui.text.font.FontWeight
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
import com.example.appdrawer.model.NotificationBadgeColor
import com.example.appdrawer.model.ThemedIconPalette
import com.example.appdrawer.model.toComposeShape

@Immutable
data class NotificationBadgeStyle(
    val showCount: Boolean = false,
    val color: NotificationBadgeColor = NotificationBadgeColor.THEME,
)

val LocalThemedIconPalette = compositionLocalOf<ThemedIconPalette?> { null }
val LocalNotificationBadgeStyle = compositionLocalOf { NotificationBadgeStyle() }

@Composable
fun NotificationBadgeColor.resolveBadgeColors(): Pair<Color, Color> = when (this) {
    NotificationBadgeColor.THEME ->
        MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.onPrimary

    NotificationBadgeColor.RED -> Color(0xFFD93025) to Color.White
    NotificationBadgeColor.ORANGE -> Color(0xFFE65100) to Color.White
    NotificationBadgeColor.YELLOW -> Color(0xFFF9AB00) to Color(0xFF1F1F1F)
    NotificationBadgeColor.GREEN -> Color(0xFF1E8E3E) to Color.White
    NotificationBadgeColor.BLUE -> Color(0xFF1A73E8) to Color.White
    NotificationBadgeColor.PURPLE -> Color(0xFF8430CE) to Color.White
    NotificationBadgeColor.PINK -> Color(0xFFD01884) to Color.White
}

internal fun formatNotificationBadgeCount(count: Int): String =
    if (count > 99) "99+" else count.coerceAtLeast(1).toString()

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
    val miniIconSize = size * 0.385f
    val innerGap = size * 0.045f

    Box(
        modifier = modifier
            .size(size)
            .clip(containerShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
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
internal fun NotificationBadge(
    count: Int,
    borderColor: Color,
    dotSize: Dp,
    modifier: Modifier = Modifier,
    style: NotificationBadgeStyle = LocalNotificationBadgeStyle.current,
) {
    if (count <= 0) return
    val (containerColor, contentColor) = style.color.resolveBadgeColors()
    if (style.showCount) {
        val label = formatNotificationBadgeCount(count)
        Box(
            modifier = modifier
                .height(19.dp)
                .widthIn(min = 19.dp)
                .clip(CircleShape)
                .background(containerColor)
                .border(width = 1.5.dp, color = borderColor, shape = CircleShape)
                .padding(horizontal = if (label.length > 1) 5.dp else 0.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                color = contentColor,
                fontSize = 10.sp,
                lineHeight = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
            )
        }
    } else {
        Box(
            modifier = modifier
                .size(dotSize)
                .clip(CircleShape)
                .background(containerColor)
                .border(width = 1.5.dp, color = borderColor, shape = CircleShape),
        )
    }
}

@Composable
private fun NewAppBadge(
    borderColor: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .height(16.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.tertiaryContainer)
            .border(width = 1.5.dp, color = borderColor, shape = CircleShape)
            .padding(horizontal = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "NEW",
            color = MaterialTheme.colorScheme.onTertiaryContainer,
            fontSize = 8.sp,
            lineHeight = 8.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.4.sp,
            maxLines = 1,
            softWrap = false,
        )
    }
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
    notificationCount: Int = 0,
    isNew: Boolean = false,
    badgeBorderColor: Color = MaterialTheme.colorScheme.surfaceContainerLowest,
    isDropTarget: Boolean = false,
) {
    val haptic = LocalHapticFeedback.current
    val badgeStyle = LocalNotificationBadgeStyle.current
    val dropScale by animateFloatAsState(
        targetValue = if (isDropTarget) 1.14f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "appDropScale",
    )
    val innerIconScale by animateFloatAsState(
        targetValue = if (isDropTarget) 0.74f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "appDropInnerScale",
    )
    val highlightShape = remember(iconShape) { iconShape.toComposeShape() }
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
            .background(
                if (isDropTarget) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                } else {
                    Color.Transparent
                },
            )
            .then(interactionModifier)
            .padding(horizontal = 2.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(iconSize)
                .scale(dropScale),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(iconSize)
                    .then(
                        if (isDropTarget) {
                            Modifier
                                .clip(highlightShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                .border(
                                    width = 2.5.dp,
                                    color = MaterialTheme.colorScheme.primary,
                                    shape = highlightShape,
                                )
                        } else {
                            Modifier
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                AppIconImage(
                    app = app,
                    repository = repository,
                    size = iconSize,
                    iconShape = iconShape,
                    modifier = Modifier.scale(innerIconScale),
                )
            }
            if (notificationCount > 0) {
                val badgeOffsetX = if (badgeStyle.showCount) 4.dp else 1.dp
                val badgeOffsetY = if (badgeStyle.showCount) (-3).dp else (-1).dp
                NotificationBadge(
                    count = notificationCount,
                    borderColor = badgeBorderColor,
                    dotSize = (iconSize * 0.24f).coerceIn(11.dp, 14.dp),
                    style = badgeStyle,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = badgeOffsetX, y = badgeOffsetY),
                )
            }
            if (isNew) {
                NewAppBadge(
                    borderColor = badgeBorderColor,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .offset(y = 4.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = app.label,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 12.sp,
                lineHeight = 15.sp,
                fontWeight = if (isDropTarget) FontWeight.SemiBold else FontWeight.Normal,
            ),
            color = if (isDropTarget) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurface
            },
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
    notificationCount: Int = 0,
    badgeBorderColor: Color = MaterialTheme.colorScheme.surfaceContainerLowest,
    isDropTarget: Boolean = false,
) {
    val haptic = LocalHapticFeedback.current
    val badgeStyle = LocalNotificationBadgeStyle.current
    val dropScale by animateFloatAsState(
        targetValue = if (isDropTarget) 1.14f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "folderDropScale",
    )
    val highlightShape = remember(iconShape) { iconShape.toComposeShape() }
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
            .background(
                if (isDropTarget) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                } else {
                    Color.Transparent
                },
            )
            .then(interactionModifier)
            .padding(horizontal = 2.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(iconSize)
                .scale(dropScale),
        ) {
            FolderPreviewIcon(
                apps = folderItem.apps,
                repository = repository,
                size = iconSize,
                iconShape = iconShape,
                modifier = if (isDropTarget) {
                    Modifier.border(
                        width = 2.5.dp,
                        color = MaterialTheme.colorScheme.primary,
                        shape = highlightShape,
                    )
                } else {
                    Modifier
                },
            )
            if (notificationCount > 0) {
                val badgeOffsetX = if (badgeStyle.showCount) 4.dp else 1.dp
                val badgeOffsetY = if (badgeStyle.showCount) (-3).dp else (-1).dp
                NotificationBadge(
                    count = notificationCount,
                    borderColor = badgeBorderColor,
                    dotSize = (iconSize * 0.24f).coerceIn(11.dp, 14.dp),
                    style = badgeStyle,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = badgeOffsetX, y = badgeOffsetY),
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = folderItem.folder.name,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 12.sp,
                lineHeight = 15.sp,
                fontWeight = if (isDropTarget) FontWeight.SemiBold else FontWeight.Normal,
            ),
            color = if (isDropTarget) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurface
            },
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
