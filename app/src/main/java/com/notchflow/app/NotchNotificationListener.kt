package com.notchflow.app

import android.content.Intent
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log

class NotchNotificationListener : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val notification = sbn.notification ?: return
        val extras = notification.extras
        val title = extras.getCharSequence("android.title")?.toString().orEmpty()
        val text = extras.getCharSequence("android.text")?.toString()
            ?: extras.getCharSequence("android.bigText")?.toString().orEmpty()

        if (title.isBlank() && text.isBlank()) return

        val actions = notification.actions ?: emptyArray()
        val replyAction = actions.firstOrNull { action ->
            action.remoteInputs?.isNotEmpty() == true
        }

        if (replyAction != null) {
            replyActions[sbn.key] = replyAction
        } else {
            replyActions.remove(sbn.key)
        }

        val update = Intent(ACTION_NOTIFICATION_UPDATE).apply {
            setPackage(packageName)
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_TEXT, text)
            putExtra(EXTRA_PACKAGE, sbn.packageName)
            putExtra(EXTRA_KEY, sbn.key)
            putExtra(EXTRA_HAS_REPLY, replyAction != null)
        }
        sendBroadcast(update)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        replyActions.remove(sbn.key)
        val update = Intent(ACTION_NOTIFICATION_REMOVED).apply {
            setPackage(packageName)
            putExtra(EXTRA_KEY, sbn.key)
        }
        sendBroadcast(update)
    }

    companion object {
        const val ACTION_NOTIFICATION_UPDATE = "com.notchflow.app.NOTIFICATION_UPDATE"
        const val ACTION_NOTIFICATION_REMOVED = "com.notchflow.app.NOTIFICATION_REMOVED"
        const val EXTRA_TITLE = "title"
        const val EXTRA_TEXT = "text"
        const val EXTRA_PACKAGE = "source_package"
        const val EXTRA_KEY = "notification_key"
        const val EXTRA_HAS_REPLY = "has_reply"

        private val replyActions = mutableMapOf<String, android.app.Notification.Action>()

        fun getReplyAction(key: String): android.app.Notification.Action? =
            replyActions[key]
    }
}
