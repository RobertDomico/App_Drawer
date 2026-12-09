package com.example.appdrawer

import com.example.appdrawer.data.DrawerBackupCodec
import com.example.appdrawer.model.AppFolder
import com.example.appdrawer.model.DrawerSettings
import com.example.appdrawer.model.LaunchRecord
import com.example.appdrawer.model.NotificationBadgeColor
import com.example.appdrawer.ui.components.formatNotificationBadgeCount
import org.junit.Assert.assertEquals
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
                showNotificationCount = true,
                notificationBadgeColor = NotificationBadgeColor.RED,
            ),
        )
        assertEquals(5, sanitized.columns)
        assertEquals(DrawerSettings.MAX_ICON_SIZE_PERCENT, sanitized.iconSizePercent)
        assertTrue(sanitized.showNotificationCount)
        assertEquals(NotificationBadgeColor.RED, sanitized.notificationBadgeColor)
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
}
