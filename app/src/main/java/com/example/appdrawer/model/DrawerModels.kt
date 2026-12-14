package com.example.appdrawer.model

import androidx.compose.runtime.Immutable

@Immutable
data class AppEntry(
    val key: String,
    val packageName: String,
    val activityName: String,
    val label: String,
    val firstInstallTime: Long = 0L,
    val isSystemApp: Boolean = false,
) {
    val sortLetter: Char
        get() = label.firstSortLetter()
}

@Immutable
data class AppFolder(
    val id: String,
    val name: String,
    val appKeys: List<String>,
) {
    val sortLetter: Char
        get() = name.firstSortLetter()
}

enum class FolderPlacement {
    TOP,
    ALPHABETICAL,
}

enum class NotificationBadgeColor(val displayName: String) {
    THEME("Theme"),
    RED("Red"),
    ORANGE("Orange"),
    YELLOW("Yellow"),
    GREEN("Green"),
    BLUE("Blue"),
    PURPLE("Purple"),
    PINK("Pink"),
}

@Immutable
data class DrawerSettings(
    val columns: Int = 5,
    val folderPlacement: FolderPlacement = FolderPlacement.TOP,
    val iconShape: IconShape = IconShape.CIRCLE,
    val iconSizePercent: Int = DEFAULT_ICON_SIZE_PERCENT,
    val themedIcons: Boolean = false,
    val alwaysOpenKeyboard: Boolean = false,
    val hideAppsInFolders: Boolean = true,
    val showSuggestions: Boolean = true,
    val showNewAppBadge: Boolean = true,
    val showNotificationDots: Boolean = true,
    val showNotificationCount: Boolean = false,
    val notificationBadgeColor: NotificationBadgeColor = NotificationBadgeColor.THEME,
) {
    companion object {
        const val MIN_ICON_SIZE_PERCENT = 80
        const val MAX_ICON_SIZE_PERCENT = 120
        const val DEFAULT_ICON_SIZE_PERCENT = 100
    }
}

data class LaunchRecord(
    val appKey: String,
    val count: Int,
    val lastLaunchedAt: Long,
)

@Immutable
sealed interface DrawerItem {
    val itemKey: String
    val displayLabel: String
    val sortLetter: Char

    @Immutable
    data class App(val entry: AppEntry) : DrawerItem {
        override val itemKey: String = "app:${entry.key}"
        override val displayLabel: String = entry.label
        override val sortLetter: Char = entry.sortLetter
    }

    @Immutable
    data class Folder(
        val folder: AppFolder,
        val apps: List<AppEntry>,
    ) : DrawerItem {
        override val itemKey: String = "folder:${folder.id}"
        override val displayLabel: String = folder.name
        override val sortLetter: Char = folder.sortLetter
    }
}

const val NEW_APP_WINDOW_MILLIS: Long = 7L * 24L * 60L * 60L * 1000L

fun isRecentlyInstalledApp(
    app: AppEntry,
    launchRecord: LaunchRecord?,
    nowMillis: Long,
    windowMillis: Long = NEW_APP_WINDOW_MILLIS,
): Boolean {
    if (app.isSystemApp || (app.firstInstallTime <= 0L)) return false
    val ageMillis = nowMillis - app.firstInstallTime
    if ((ageMillis < 0L) || (ageMillis > windowMillis)) return false
    return (launchRecord == null) || (launchRecord.lastLaunchedAt < app.firstInstallTime)
}

fun String.firstSortLetter(): Char {
    val first = trim().firstOrNull()?.uppercaseChar() ?: return '#'
    return if (first in 'A'..'Z') first else '#'
}
