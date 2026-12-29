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
    val replaceStockDrawer: Boolean = true,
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

/**
 * Extracts lowercased word and camelCase initials from a display label for acronym search.
 * Examples: "Google Maps" -> "gm", "YouTube Music" -> "ytm", "WhatsApp" -> "wa", "BBC News" -> "bn".
 */
fun extractSearchInitials(label: String): String {
    if (label.isEmpty()) return ""
    val builder = StringBuilder(8)
    for (i in label.indices) {
        val ch = label[i]
        if (!ch.isLetterOrDigit()) continue
        val prev = if (i > 0) label[i - 1] else ' '
        val next = if (i + 1 < label.length) label[i + 1] else ' '
        val isWordStart = (i == 0) || !prev.isLetterOrDigit()
        val isCamelBoundary = ch.isUpperCase() && (
            prev.isLowerCase() ||
                prev.isDigit() ||
                (prev.isUpperCase() && next.isLowerCase())
            )
        if (isWordStart || isCamelBoundary) {
            builder.append(ch.lowercaseChar())
        }
    }
    return builder.toString()
}

/**
 * Returns a relevance rank for matching [label] against [query], or `0` if it does not match.
 * Higher values indicate stronger matches:
 * - 6: exact label match
 * - 5: label prefix match
 * - 4: word-start match inside label
 * - 3: exact acronym/initials match (2+ alphanumeric query)
 * - 2: acronym/initials prefix match (2+ alphanumeric query)
 * - 1: substring match in label or later-word initials match
 */
fun searchMatchRank(label: String, query: String): Int {
    val q = query.trim()
    if (q.isEmpty()) return 0
    if (label.equals(q, ignoreCase = true)) return 6
    if (label.startsWith(q, ignoreCase = true)) return 5
    if (label.hasWordStartingWith(q)) return 4

    val isAcronymQuery = (q.length >= 2) && q.all { it.isLetterOrDigit() }
    val initials = if (isAcronymQuery) extractSearchInitials(label) else ""
    val qLower = if (isAcronymQuery) q.lowercase() else ""

    if (isAcronymQuery && (initials == qLower)) return 3
    if (isAcronymQuery && initials.startsWith(qLower)) return 2
    if (label.contains(q, ignoreCase = true) || (isAcronymQuery && initials.contains(qLower))) {
        return 1
    }
    return 0
}

private fun String.hasWordStartingWith(query: String): Boolean {
    var index = indexOf(query, ignoreCase = true)
    while (index >= 0) {
        if ((index == 0) || !this[index - 1].isLetterOrDigit()) return true
        index = indexOf(query, startIndex = index + 1, ignoreCase = true)
    }
    return false
}
