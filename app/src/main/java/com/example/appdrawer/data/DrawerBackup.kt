package com.example.appdrawer.data

import androidx.compose.runtime.Immutable
import com.example.appdrawer.model.AppFolder
import com.example.appdrawer.model.DrawerSettings
import com.example.appdrawer.model.FolderPlacement
import com.example.appdrawer.model.IconShape
import com.example.appdrawer.model.LaunchRecord
import com.example.appdrawer.model.NotificationBadgeColor
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.time.LocalDate
import java.util.UUID

@Immutable
data class DrawerBackup(
    val version: Int = BACKUP_VERSION,
    val exportedAtMillis: Long = System.currentTimeMillis(),
    val folders: List<AppFolder> = emptyList(),
    val settings: DrawerSettings = DrawerSettings(),
    val hiddenAppKeys: Set<String> = emptySet(),
    val launchRecords: Map<String, LaunchRecord> = emptyMap(),
) {
    companion object {
        const val FORMAT_ID = "com.example.appdrawer.backup"
        const val BACKUP_VERSION = 1
        const val MAX_BACKUP_BYTES = 5 * 1024 * 1024 // 5 MB safety cap
    }
}

object DrawerBackupCodec {

    fun defaultBackupFileName(date: LocalDate = LocalDate.now()): String =
        "app-drawer-backup-$date.json"

    fun encode(backup: DrawerBackup): String {
        val sanitizedFolders = sanitizeFolders(backup.folders)
        val sanitizedSettings = sanitizeSettings(backup.settings)
        val sanitizedHidden = sanitizeHiddenApps(backup.hiddenAppKeys)
        val sanitizedRecords = sanitizeLaunchRecords(backup.launchRecords)

        val root = JSONObject().apply {
            put("format", DrawerBackup.FORMAT_ID)
            put("version", DrawerBackup.BACKUP_VERSION)
            put("exportedAt", backup.exportedAtMillis)
            put(
                "settings",
                JSONObject().apply {
                    put("columns", sanitizedSettings.columns)
                    put("folderPlacement", sanitizedSettings.folderPlacement.name)
                    put("iconShape", sanitizedSettings.iconShape.name)
                    put("iconSizePercent", sanitizedSettings.iconSizePercent)
                    put("themedIcons", sanitizedSettings.themedIcons)
                    put("alwaysOpenKeyboard", sanitizedSettings.alwaysOpenKeyboard)
                    put("hideAppsInFolders", sanitizedSettings.hideAppsInFolders)
                    put("showSuggestions", sanitizedSettings.showSuggestions)
                    put("showNewAppBadge", sanitizedSettings.showNewAppBadge)
                    put("showNotificationDots", sanitizedSettings.showNotificationDots)
                    put("showNotificationCount", sanitizedSettings.showNotificationCount)
                    put("notificationBadgeColor", sanitizedSettings.notificationBadgeColor.name)
                    put("replaceStockDrawer", sanitizedSettings.replaceStockDrawer)
                },
            )
            put(
                "folders",
                JSONArray().apply {
                    for (folder in sanitizedFolders) {
                        put(
                            JSONObject().apply {
                                put("id", folder.id)
                                put("name", folder.name)
                                put("appKeys", JSONArray(folder.appKeys))
                            },
                        )
                    }
                },
            )
            put(
                "hiddenApps",
                JSONArray().apply {
                    for (key in sanitizedHidden.sorted()) {
                        put(key)
                    }
                },
            )
            put(
                "launchRecords",
                JSONArray().apply {
                    for (record in sanitizedRecords.values.sortedByDescending { it.lastLaunchedAt }) {
                        put(
                            JSONObject().apply {
                                put("appKey", record.appKey)
                                put("count", record.count)
                                put("lastLaunchedAt", record.lastLaunchedAt)
                            },
                        )
                    }
                },
            )
        }
        return root.toString(2)
    }

    fun decode(rawJson: String): Result<DrawerBackup> {
        if (rawJson.isBlank()) {
            return Result.failure(IllegalArgumentException("The selected file is empty."))
        }

        val root = try {
            JSONObject(rawJson)
        } catch (_: JSONException) {
            return Result.failure(IllegalArgumentException("The selected file is not valid JSON."))
        }

        if (root.has("format")) {
            val format = root.optString("format", "")
            if (format != DrawerBackup.FORMAT_ID) {
                return Result.failure(
                    IllegalArgumentException("This file is not an App Drawer backup."),
                )
            }
        } else if (!root.has("folders") && !root.has("settings") && !root.has("hiddenApps")) {
            return Result.failure(
                IllegalArgumentException("This file does not contain App Drawer backup data."),
            )
        }

        val version = if (root.has("version")) {
            val parsed = root.optInt("version", -1)
            if ((parsed < 1) || (parsed > DrawerBackup.BACKUP_VERSION)) {
                return Result.failure(
                    IllegalArgumentException(
                        "Unsupported backup version ($parsed). Please update App Drawer.",
                    ),
                )
            }
            parsed
        } else {
            DrawerBackup.BACKUP_VERSION
        }

        val exportedAt = root.optLong("exportedAt", 0L).coerceAtLeast(0L)

        val settings = if (root.has("settings") && !root.isNull("settings")) {
            val obj = root.optJSONObject("settings")
                ?: return Result.failure(
                    IllegalArgumentException("Backup settings section is invalid."),
                )
            parseSettings(obj)
        } else {
            DrawerSettings()
        }

        val rawFolders = if (root.has("folders") && !root.isNull("folders")) {
            val array = root.optJSONArray("folders")
                ?: return Result.failure(
                    IllegalArgumentException("Backup folders section is invalid."),
                )
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val id = obj.optString("id", "").trim()
                    val name = obj.optString("name", "").trim()
                    val keysJson = obj.optJSONArray("appKeys") ?: JSONArray()
                    val keys = buildList(keysJson.length()) {
                        for (j in 0 until keysJson.length()) {
                            val key = keysJson.optString(j, "").trim()
                            if (key.isNotEmpty()) add(key)
                        }
                    }
                    add(AppFolder(id = id, name = name, appKeys = keys))
                }
            }
        } else {
            emptyList()
        }

        val rawHiddenApps = if (root.has("hiddenApps") && !root.isNull("hiddenApps")) {
            val array = root.optJSONArray("hiddenApps")
                ?: return Result.failure(
                    IllegalArgumentException("Backup hidden apps section is invalid."),
                )
            buildSet(array.length()) {
                for (i in 0 until array.length()) {
                    val key = array.optString(i, "").trim()
                    if (key.isNotEmpty()) add(key)
                }
            }
        } else {
            emptySet()
        }

        val rawLaunchRecords = if (root.has("launchRecords") && !root.isNull("launchRecords")) {
            val array = root.optJSONArray("launchRecords") ?: JSONArray()
            buildMap(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val appKey = obj.optString("appKey", "").trim()
                    if (appKey.isEmpty()) continue
                    val count = obj.optInt("count", 1)
                    val lastLaunchedAt = obj.optLong("lastLaunchedAt", 0L)
                    put(appKey, LaunchRecord(appKey, count, lastLaunchedAt))
                }
            }
        } else {
            emptyMap()
        }

        return Result.success(
            DrawerBackup(
                version = version,
                exportedAtMillis = exportedAt,
                folders = sanitizeFolders(rawFolders),
                settings = sanitizeSettings(settings),
                hiddenAppKeys = sanitizeHiddenApps(rawHiddenApps),
                launchRecords = sanitizeLaunchRecords(rawLaunchRecords),
            ),
        )
    }

    private fun parseSettings(obj: JSONObject): DrawerSettings {
        val defaults = DrawerSettings()
        val columns = obj.optInt("columns", defaults.columns)
        val placementName = obj.optString("folderPlacement", defaults.folderPlacement.name)
        val placement = runCatching { FolderPlacement.valueOf(placementName) }
            .getOrDefault(defaults.folderPlacement)
        val iconShapeName = obj.optString("iconShape", defaults.iconShape.name)
        val iconShape = runCatching { IconShape.valueOf(iconShapeName) }
            .getOrDefault(defaults.iconShape)
        val badgeColorName = obj.optString(
            "notificationBadgeColor",
            defaults.notificationBadgeColor.name,
        )
        val badgeColor = runCatching { NotificationBadgeColor.valueOf(badgeColorName) }
            .getOrDefault(defaults.notificationBadgeColor)
        return DrawerSettings(
            columns = columns,
            folderPlacement = placement,
            iconShape = iconShape,
            iconSizePercent = obj.optInt("iconSizePercent", defaults.iconSizePercent),
            themedIcons = obj.optBoolean("themedIcons", defaults.themedIcons),
            alwaysOpenKeyboard = obj.optBoolean("alwaysOpenKeyboard", defaults.alwaysOpenKeyboard),
            hideAppsInFolders = obj.optBoolean("hideAppsInFolders", defaults.hideAppsInFolders),
            showSuggestions = obj.optBoolean("showSuggestions", defaults.showSuggestions),
            showNewAppBadge = obj.optBoolean("showNewAppBadge", defaults.showNewAppBadge),
            showNotificationDots = obj.optBoolean(
                "showNotificationDots",
                defaults.showNotificationDots,
            ),
            showNotificationCount = obj.optBoolean(
                "showNotificationCount",
                defaults.showNotificationCount,
            ),
            notificationBadgeColor = badgeColor,
            replaceStockDrawer = obj.optBoolean(
                "replaceStockDrawer",
                defaults.replaceStockDrawer,
            ),
        )
    }

    internal fun sanitizeSettings(settings: DrawerSettings): DrawerSettings =
        settings.copy(
            columns = settings.columns.coerceIn(4, 5),
            iconSizePercent = settings.iconSizePercent.coerceIn(
                DrawerSettings.MIN_ICON_SIZE_PERCENT,
                DrawerSettings.MAX_ICON_SIZE_PERCENT,
            ),
        )

    internal fun sanitizeFolders(folders: List<AppFolder>): List<AppFolder> {
        val seenIds = HashSet<String>()
        val seenAppKeys = HashSet<String>()
        return folders.map { folder ->
            val trimmedId = folder.id.trim()
            val uniqueId = if (trimmedId.isNotEmpty() && seenIds.add(trimmedId)) {
                trimmedId
            } else {
                var generated = UUID.randomUUID().toString()
                while (!seenIds.add(generated)) {
                    generated = UUID.randomUUID().toString()
                }
                generated
            }
            val safeName = folder.name.trim().ifEmpty { "Folder" }
            val uniqueKeys = folder.appKeys
                .asSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() && seenAppKeys.add(it) }
                .toList()
            AppFolder(id = uniqueId, name = safeName, appKeys = uniqueKeys)
        }
    }

    internal fun sanitizeHiddenApps(hiddenAppKeys: Set<String>): Set<String> =
        hiddenAppKeys.asSequence().map { it.trim() }.filter { it.isNotEmpty() }.toSet()

    internal fun sanitizeLaunchRecords(
        records: Map<String, LaunchRecord>,
    ): Map<String, LaunchRecord> =
        buildMap(records.size) {
            for ((rawKey, record) in records) {
                val key = record.appKey.trim().ifEmpty { rawKey.trim() }
                if (key.isEmpty()) continue
                put(
                    key,
                    LaunchRecord(
                        appKey = key,
                        count = record.count.coerceAtLeast(1),
                        lastLaunchedAt = record.lastLaunchedAt.coerceAtLeast(0L),
                    ),
                )
            }
        }

    fun formatCountsSummary(folderCount: Int, hiddenAppCount: Int): String {
        val folderText = "$folderCount ${if (folderCount == 1) "folder" else "folders"}"
        val hiddenText = "$hiddenAppCount ${if (hiddenAppCount == 1) "hidden app" else "hidden apps"}"
        return "$folderText, $hiddenText"
    }
}
