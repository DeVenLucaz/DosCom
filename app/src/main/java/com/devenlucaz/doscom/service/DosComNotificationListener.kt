package com.devenlucaz.doscom.service

import android.app.Notification
import android.content.Intent
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import java.util.concurrent.ConcurrentHashMap

class DosComNotificationListener : NotificationListenerService() {
    companion object {
        const val TAG = "DosComNotifListener"
        const val ACTION_NOTIFICATION_REACTION = "com.devenlucaz.doscom.NOTIFICATION_REACTION"
        const val EXTRA_REACTION_TYPE = "reaction_type"
        const val REACTION_WAVE = "wave"
        const val REACTION_WORRY = "worry"
        const val REACTION_HAPPY = "happy"

        private const val GLOBAL_COOLDOWN_MS = 4000L
        private const val PACKAGE_COOLDOWN_MS = 12000L
    }

    @Volatile private var lastGlobalReactionMs = 0L
    private val lastPackageReactionMs = ConcurrentHashMap<String, Long>()

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        if (sbn.packageName == applicationContext.packageName) return

        val notification = sbn.notification ?: return
        val flags = notification.flags
        // Ignore silent ongoing/foreground/group-summary/local system status noise
        if ((flags and Notification.FLAG_ONGOING_EVENT) != 0 ||
            (flags and Notification.FLAG_FOREGROUND_SERVICE) != 0 ||
            (flags and Notification.FLAG_GROUP_SUMMARY) != 0 ||
            (flags and Notification.FLAG_LOCAL_ONLY) != 0
        ) {
            return
        }

        val now = SystemClock.uptimeMillis()
        if (now - lastGlobalReactionMs < GLOBAL_COOLDOWN_MS) return
        val prevPkgTime = lastPackageReactionMs[sbn.packageName] ?: 0L
        if (now - prevPkgTime < PACKAGE_COOLDOWN_MS) return

        val extras = notification.extras
        val category = notification.category

        val reactionType = when {
            sbn.packageName.contains("battery", ignoreCase = true) ||
                category == Notification.CATEGORY_ERROR -> REACTION_WORRY
            sbn.packageName.contains("charging", ignoreCase = true) -> REACTION_HAPPY
            extras?.getCharSequence("android.text") != null -> REACTION_WAVE
            else -> return
        }

        lastGlobalReactionMs = now
        lastPackageReactionMs[sbn.packageName] = now
        Log.d(TAG, "Notification from ${sbn.packageName}, reaction: $reactionType")

        val intent = Intent(ACTION_NOTIFICATION_REACTION).apply {
            putExtra(EXTRA_REACTION_TYPE, reactionType)
        }
        LocalBroadcastManager.getInstance(applicationContext).sendBroadcast(intent)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        // No action needed
    }
}
