package com.example.appdrawer.data

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object NotificationBadgeStore {
    private val _activePackages = MutableStateFlow<Set<String>>(emptySet())
    val activePackages: StateFlow<Set<String>> = _activePackages.asStateFlow()

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    internal fun updatePackages(packages: Set<String>) {
        _activePackages.value = packages
    }

    internal fun setConnected(connected: Boolean) {
        _isConnected.value = connected
        if (!connected) {
            _activePackages.value = emptySet()
        }
    }

    fun isNotificationAccessGranted(context: Context): Boolean {
        if (_isConnected.value) return true
        val nm = context.getSystemService(NotificationManager::class.java)
        val component = ComponentName(context, DrawerNotificationListenerService::class.java)
        return runCatching { nm.isNotificationListenerAccessGranted(component) }.getOrDefault(false)
    }

    fun requestRebindIfNeeded(context: Context) {
        if (!_isConnected.value && isNotificationAccessGranted(context)) {
            runCatching {
                NotificationListenerService.requestRebind(
                    ComponentName(context, DrawerNotificationListenerService::class.java),
                )
            }
        }
    }

    fun openNotificationAccessSettings(context: Context) {
        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }
}

class DrawerNotificationListenerService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        NotificationBadgeStore.setConnected(connected = true)
        syncActiveNotifications(currentRanking)
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        NotificationBadgeStore.setConnected(connected = false)
    }

    override fun onNotificationPosted(
        sbn: StatusBarNotification?,
        rankingMap: RankingMap?,
    ) {
        syncActiveNotifications(rankingMap ?: currentRanking)
    }

    override fun onNotificationRemoved(
        sbn: StatusBarNotification?,
        rankingMap: RankingMap?,
    ) {
        syncActiveNotifications(rankingMap ?: currentRanking)
    }

    override fun onNotificationRankingUpdate(rankingMap: RankingMap?) {
        syncActiveNotifications(rankingMap ?: currentRanking)
    }

    private fun syncActiveNotifications(rankingMap: RankingMap?) {
        val notifications = runCatching { activeNotifications }.getOrNull() ?: return
        val ranking = Ranking()
        val packages = HashSet<String>()

        for (sbn in notifications) {
            if (shouldShowBadge(sbn, rankingMap, ranking)) {
                packages.add(sbn.packageName)
            }
        }
        NotificationBadgeStore.updatePackages(packages)
    }

    private fun shouldShowBadge(
        sbn: StatusBarNotification,
        rankingMap: RankingMap?,
        outRanking: Ranking,
    ): Boolean {
        if (sbn.packageName == packageName) return false
        if (sbn.isOngoing) return false

        val notification = sbn.notification ?: return false
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return false

        val hasRanking = rankingMap?.getRanking(sbn.key, outRanking) == true
        if (hasRanking) {
            if (!outRanking.canShowBadge()) return false
            if (outRanking.importance == NotificationManager.IMPORTANCE_NONE) return false
            val isDefaultChannel = outRanking.channel?.id == NotificationChannel.DEFAULT_CHANNEL_ID
            if (isDefaultChannel && (outRanking.importance < NotificationManager.IMPORTANCE_LOW)) {
                return false
            }
        }

        return true
    }
}
