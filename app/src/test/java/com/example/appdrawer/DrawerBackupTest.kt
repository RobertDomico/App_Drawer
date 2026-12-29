package com.example.appdrawer

import com.example.appdrawer.data.DrawerBackupCodec
import com.example.appdrawer.model.AppEntry
import com.example.appdrawer.model.AppFolder
import com.example.appdrawer.model.DrawerSettings
import com.example.appdrawer.model.LaunchRecord
import com.example.appdrawer.model.NEW_APP_WINDOW_MILLIS
import com.example.appdrawer.model.NotificationBadgeColor
import com.example.appdrawer.model.extractSearchInitials
import com.example.appdrawer.model.isRecentlyInstalledApp
import com.example.appdrawer.model.searchMatchRank
import com.example.appdrawer.ui.components.formatNotificationBadgeCount
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class DrawerBackupTest {

    @Test
    fun sanitizeFolders_enforcesSingleFolderMembershipAndUniqueIds() {
        val input = listOf(
            AppFolder(id = "f1", name = "  Social  ", appKeys = listOf("app.a", "app.b", "app.a", "  ")),
            AppFolder(id = "f1", name = "   ", appKeys = listOf("app.b", "app.c")),
            AppFolder(id = "", name = "Tools", appKeys = listOf("app.d")),
        )

        val result = DrawerBackupCodec.sanitizeFolders(input)

        assertEquals(3, result.size)
        assertEquals("f1", result[0].id)
        assertEquals("Social", result[0].name)
        assertEquals(listOf("app.a", "app.b"), result[0].appKeys)

        assertNotEquals("f1", result[1].id)
        assertTrue(result[1].id.isNotBlank())
        assertEquals("Folder", result[1].name)
        assertEquals(listOf("app.c"), result[1].appKeys)

        assertTrue(result[2].id.isNotBlank())
        assertNotEquals(result[1].id, result[2].id)
        assertEquals("Tools", result[2].name)
        assertEquals(listOf("app.d"), result[2].appKeys)
    }

    @Test
    fun sanitizeSettings_clampsColumnCountAndPreservesBadgeSettings() {
        assertEquals(4, DrawerBackupCodec.sanitizeSettings(DrawerSettings(columns = 2)).columns)
        assertEquals(4, DrawerBackupCodec.sanitizeSettings(DrawerSettings(columns = 4)).columns)
        assertEquals(5, DrawerBackupCodec.sanitizeSettings(DrawerSettings(columns = 5)).columns)
        val sanitized = DrawerBackupCodec.sanitizeSettings(
            DrawerSettings(
                columns = 9,
                iconSizePercent = 200,
                showNewAppBadge = false,
                showNotificationCount = true,
                notificationBadgeColor = NotificationBadgeColor.RED,
                replaceStockDrawer = false,
            ),
        )
        assertEquals(5, sanitized.columns)
        assertEquals(DrawerSettings.MAX_ICON_SIZE_PERCENT, sanitized.iconSizePercent)
        assertFalse(sanitized.showNewAppBadge)
        assertTrue(sanitized.showNotificationCount)
        assertEquals(NotificationBadgeColor.RED, sanitized.notificationBadgeColor)
        assertFalse(sanitized.replaceStockDrawer)
        assertEquals(
            DrawerSettings.MIN_ICON_SIZE_PERCENT,
            DrawerBackupCodec.sanitizeSettings(DrawerSettings(iconSizePercent = 10)).iconSizePercent,
        )
    }

    @Test
    fun sanitizeHiddenAppsAndLaunchRecords_filtersBlankAndClampsNegatives() {
        val hidden = DrawerBackupCodec.sanitizeHiddenApps(setOf(" app.x ", "", "   ", "app.y"))
        assertEquals(setOf("app.x", "app.y"), hidden)

        val records = DrawerBackupCodec.sanitizeLaunchRecords(
            mapOf(
                "app.x" to LaunchRecord(" app.x ", count = 0, lastLaunchedAt = -50L),
                "" to LaunchRecord("   ", count = 5, lastLaunchedAt = 100L),
            ),
        )
        assertEquals(1, records.size)
        assertEquals(LaunchRecord("app.x", count = 1, lastLaunchedAt = 0L), records["app.x"])
    }

    @Test
    fun defaultBackupFileNameAndSummary_formatExpectedStrings() {
        assertEquals(
            "app-drawer-backup-2026-12-01.json",
            DrawerBackupCodec.defaultBackupFileName(LocalDate.of(2026, 12, 1)),
        )
        assertEquals("1 folder, 1 hidden app", DrawerBackupCodec.formatCountsSummary(1, 1))
        assertEquals("0 folders, 3 hidden apps", DrawerBackupCodec.formatCountsSummary(0, 3))
    }

    @Test
    fun formatNotificationBadgeCount_capsAt99Plus() {
        assertEquals("1", formatNotificationBadgeCount(1))
        assertEquals("7", formatNotificationBadgeCount(7))
        assertEquals("99", formatNotificationBadgeCount(99))
        assertEquals("99+", formatNotificationBadgeCount(100))
        assertEquals("99+", formatNotificationBadgeCount(250))
    }

    @Test
    fun isRecentlyInstalledApp_respectsWindowSystemFlagAndLaunches() {
        val now = 1_700_000_000_000L
        val oneDayMs = 24L * 60L * 60L * 1000L
        val recentUserApp = AppEntry(
            key = "com.example.fresh/Main",
            packageName = "com.example.fresh",
            activityName = "Main",
            label = "Fresh",
            firstInstallTime = now - oneDayMs,
            isSystemApp = false,
        )

        // Installed within 7 days and never launched -> NEW
        assertTrue(isRecentlyInstalledApp(recentUserApp, launchRecord = null, nowMillis = now))

        // Launched after install -> no longer NEW
        assertFalse(
            isRecentlyInstalledApp(
                recentUserApp,
                launchRecord = LaunchRecord(recentUserApp.key, count = 1, lastLaunchedAt = now - 1_000L),
                nowMillis = now,
            ),
        )

        // Reinstalled after an older launch -> NEW again
        assertTrue(
            isRecentlyInstalledApp(
                recentUserApp,
                launchRecord = LaunchRecord(recentUserApp.key, count = 3, lastLaunchedAt = now - (3 * oneDayMs)),
                nowMillis = now,
            ),
        )

        // Pre-installed system app -> never NEW
        assertFalse(
            isRecentlyInstalledApp(
                recentUserApp.copy(isSystemApp = true),
                launchRecord = null,
                nowMillis = now,
            ),
        )

        // Older than 7-day window -> not NEW
        assertFalse(
            isRecentlyInstalledApp(
                recentUserApp.copy(firstInstallTime = now - NEW_APP_WINDOW_MILLIS - 1L),
                launchRecord = null,
                nowMillis = now,
            ),
        )

        // Missing or future install timestamp -> not NEW
        assertFalse(
            isRecentlyInstalledApp(
                recentUserApp.copy(firstInstallTime = 0L),
                launchRecord = null,
                nowMillis = now,
            ),
        )
        assertFalse(
            isRecentlyInstalledApp(
                recentUserApp.copy(firstInstallTime = now + oneDayMs),
                launchRecord = null,
                nowMillis = now,
            ),
        )
    }

    @Test
    fun extractSearchInitials_handlesWordsCamelCaseDigitsAndAcronyms() {
        assertEquals("gm", extractSearchInitials("Google Maps"))
        assertEquals("yt", extractSearchInitials("YouTube"))
        assertEquals("ytm", extractSearchInitials("YouTube Music"))
        assertEquals("wa", extractSearchInitials("WhatsApp"))
        assertEquals("1p", extractSearchInitials("1Password"))
        assertEquals("bn", extractSearchInitials("BBC News"))
        assertEquals("cg", extractSearchInitials("ChatGPT"))
        assertEquals("gps", extractSearchInitials("Google Play Store"))
        assertEquals("wfs", extractSearchInitials("Wi-Fi Settings"))
    }

    @Test
    fun searchMatchRank_matchesAndRanksAcronymsRelativeToNameMatches() {
        // Exact > prefix > word-start > exact acronym > acronym prefix > substring/later-word initials
        assertTrue(searchMatchRank("Maps", "maps") > searchMatchRank("Google Maps", "maps"))
        assertTrue(searchMatchRank("Gmail", "gm") > searchMatchRank("Google Maps", "gm"))
        assertTrue(searchMatchRank("Google Maps", "gm") > searchMatchRank("Google My Business", "gm"))
        assertTrue(searchMatchRank("Google My Business", "gm") > searchMatchRank("Figma", "gm"))

        // CamelCase and multi-word acronyms
        assertEquals(3, searchMatchRank("YouTube", "yt"))
        assertEquals(2, searchMatchRank("YouTube Music", "yt"))
        assertEquals(3, searchMatchRank("YouTube Music", "ytm"))
        assertEquals(3, searchMatchRank("WhatsApp", "wa"))
        assertEquals(3, searchMatchRank("Play Store", "ps"))
        assertEquals(1, searchMatchRank("Google Play Store", "ps"))

        // Non-matches return 0
        assertEquals(0, searchMatchRank("Calendar", "gm"))
        assertEquals(0, searchMatchRank("Maps", ""))
    }
}
