package com.example.appdrawer.data

import android.content.Context
import androidx.core.content.edit
import com.example.appdrawer.model.AppFolder
import com.example.appdrawer.model.DrawerSettings
import com.example.appdrawer.model.FolderPlacement
import com.example.appdrawer.model.IconShape
import com.example.appdrawer.model.LaunchRecord
import com.example.appdrawer.model.NotificationBadgeColor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

class DrawerStorage(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadFolders(): List<AppFolder> {
        val raw = prefs.getString(KEY_FOLDERS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val id = obj.getString("id")
                    val name = obj.getString("name")
                    val keysJson = obj.optJSONArray("appKeys") ?: JSONArray()
                    val keys = buildList(keysJson.length()) {
                        for (j in 0 until keysJson.length()) {
                            add(keysJson.getString(j))
                        }
                    }
                    add(AppFolder(id = id, name = name, appKeys = keys))
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveFolders(folders: List<AppFolder>) {
        val array = JSONArray()
        for ((id, name, appKeys) in folders) {
            val obj = JSONObject().apply {
                put("id", id)
                put("name", name)
                put("appKeys", JSONArray(appKeys))
            }
            array.put(obj)
        }
        prefs.edit { putString(KEY_FOLDERS, array.toString()) }
        notifyDataChanged()
    }

    fun loadSettings(): DrawerSettings {
        val raw = prefs.getString(KEY_SETTINGS, null) ?: return DrawerSettings()
        return runCatching {
            val obj = JSONObject(raw)
            val columns = obj.optInt("columns", 5).coerceIn(4, 5)
            val placementName = obj.optString("folderPlacement", FolderPlacement.TOP.name)
            val placement = runCatching { FolderPlacement.valueOf(placementName) }
                .getOrDefault(FolderPlacement.TOP)
            val iconShapeName = obj.optString("iconShape", IconShape.CIRCLE.name)
            val iconShape = runCatching { IconShape.valueOf(iconShapeName) }
                .getOrDefault(IconShape.CIRCLE)
            val iconSizePercent = obj.optInt(
                "iconSizePercent",
                DrawerSettings.DEFAULT_ICON_SIZE_PERCENT,
            ).coerceIn(
                DrawerSettings.MIN_ICON_SIZE_PERCENT,
                DrawerSettings.MAX_ICON_SIZE_PERCENT,
            )
            val themedIcons = obj.optBoolean("themedIcons", false)
            val alwaysOpenKeyboard = obj.optBoolean("alwaysOpenKeyboard", false)
            val hideAppsInFolders = obj.optBoolean("hideAppsInFolders", true)
            val showSuggestions = obj.optBoolean("showSuggestions", true)
            val showNewAppBadge = obj.optBoolean("showNewAppBadge", true)
            val showNotificationDots = obj.optBoolean("showNotificationDots", true)
            val showNotificationCount = obj.optBoolean("showNotificationCount", false)
            val badgeColorName = obj.optString(
                "notificationBadgeColor",
                NotificationBadgeColor.THEME.name,
            )
            val notificationBadgeColor = runCatching {
                NotificationBadgeColor.valueOf(badgeColorName)
            }.getOrDefault(NotificationBadgeColor.THEME)
            val replaceStockDrawer = obj.optBoolean("replaceStockDrawer", true)
            DrawerSettings(
                columns = columns,
                folderPlacement = placement,
                iconShape = iconShape,
                iconSizePercent = iconSizePercent,
                themedIcons = themedIcons,
                alwaysOpenKeyboard = alwaysOpenKeyboard,
                hideAppsInFolders = hideAppsInFolders,
                showSuggestions = showSuggestions,
                showNewAppBadge = showNewAppBadge,
                showNotificationDots = showNotificationDots,
                showNotificationCount = showNotificationCount,
                notificationBadgeColor = notificationBadgeColor,
                replaceStockDrawer = replaceStockDrawer,
            )
        }.getOrDefault(DrawerSettings())
    }

    fun saveSettings(settings: DrawerSettings) {
        val obj = JSONObject().apply {
            put("columns", settings.columns)
            put("folderPlacement", settings.folderPlacement.name)
            put("iconShape", settings.iconShape.name)
            put("iconSizePercent", settings.iconSizePercent)
            put("themedIcons", settings.themedIcons)
            put("alwaysOpenKeyboard", settings.alwaysOpenKeyboard)
            put("hideAppsInFolders", settings.hideAppsInFolders)
            put("showSuggestions", settings.showSuggestions)
            put("showNewAppBadge", settings.showNewAppBadge)
            put("showNotificationDots", settings.showNotificationDots)
            put("showNotificationCount", settings.showNotificationCount)
            put("notificationBadgeColor", settings.notificationBadgeColor.name)
            put("replaceStockDrawer", settings.replaceStockDrawer)
        }
        prefs.edit { putString(KEY_SETTINGS, obj.toString()) }
        notifyDataChanged()
    }

    fun loadLaunchRecords(): Map<String, LaunchRecord> {
        val raw = prefs.getString(KEY_LAUNCH_RECORDS, null) ?: return emptyMap()
        return runCatching {
            val array = JSONArray(raw)
            buildMap(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val appKey = obj.getString("appKey")
                    val count = obj.optInt("count", 1)
                    val lastLaunchedAt = obj.optLong("lastLaunchedAt", 0L)
                    put(appKey, LaunchRecord(appKey, count, lastLaunchedAt))
                }
            }
        }.getOrDefault(emptyMap())
    }

    fun saveLaunchRecords(records: Map<String, LaunchRecord>) {
        val array = JSONArray()
        for (record in records.values) {
            val obj = JSONObject().apply {
                put("appKey", record.appKey)
                put("count", record.count)
                put("lastLaunchedAt", record.lastLaunchedAt)
            }
            array.put(obj)
        }
        prefs.edit { putString(KEY_LAUNCH_RECORDS, array.toString()) }
        notifyDataChanged()
    }

    fun loadHiddenApps(): Set<String> {
        val raw = prefs.getString(KEY_HIDDEN_APPS, null) ?: return emptySet()
        return runCatching {
            val array = JSONArray(raw)
            buildSet(array.length()) {
                for (i in 0 until array.length()) {
                    add(array.getString(i))
                }
            }
        }.getOrDefault(emptySet())
    }

    fun saveHiddenApps(hiddenAppKeys: Set<String>) {
        val array = JSONArray()
        for (key in hiddenAppKeys) {
            array.put(key)
        }
        prefs.edit { putString(KEY_HIDDEN_APPS, array.toString()) }
        notifyDataChanged()
    }

    companion object {
        private const val PREFS_NAME = "pixel_app_drawer_prefs"
        private const val KEY_FOLDERS = "folders_v1"
        private const val KEY_SETTINGS = "settings_v1"
        private const val KEY_LAUNCH_RECORDS = "launch_records_v1"
        private const val KEY_HIDDEN_APPS = "hidden_apps_v1"

        private val _dataVersion = MutableStateFlow(0L)
        val dataVersion: StateFlow<Long> = _dataVersion.asStateFlow()

        private fun notifyDataChanged() {
            _dataVersion.value += 1L
        }
    }
}
