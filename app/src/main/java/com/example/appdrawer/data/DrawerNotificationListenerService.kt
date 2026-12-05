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
    private val _activeCounts = MutableStateFlow<Map<String, Int>>(emptyMap())
    val activeCounts: StateFlow<Map<String, Int>> = _activeCounts.asStateFlow()

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    internal fun updateCounts(counts: Map<String, Int>) {
        _activeCounts.value = counts
    }

    internal fun setConnected(connected: Boolean) {
        _isConnected.value = connected
        if (!connected) {
            _activeCounts.value = emptyMap()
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
        val counts = HashMap<String, Int>()

        for (sbn in notifications) {
            if (shouldShowBadge(sbn, rankingMap, ranking)) {
                val number = sbn.notification?.number ?: 0
                val increment = if (number > 0) number else 1
                counts[sbn.packageName] = (counts[sbn.packageName] ?: 0) + increment
            }
        }
        NotificationBadgeStore.updateCounts(counts)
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
