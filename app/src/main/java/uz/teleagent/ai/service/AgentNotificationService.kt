package uz.teleagent.ai.service

import android.app.Notification
import android.app.RemoteInput
import android.content.Intent
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import uz.teleagent.ai.TeleAgentApp
import uz.teleagent.ai.data.CapturedNotification
import uz.teleagent.ai.data.PermissionLevel
import uz.teleagent.ai.util.SafetyGuard
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class AgentNotificationService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        if (instance === this) {
            instance = null
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        val pkg = sbn.packageName ?: return
        val app = TeleAgentApp.instance
        if (pkg == app.packageName) return

        val store = app.store
        if (!store.isAppConnected(pkg)) return
        if (store.getAppPermission(pkg) == PermissionLevel.BLOCKED) return

        val extras = sbn.notification.extras ?: return
        val sender = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        if (text.isBlank()) return

        // Dictator-inspired safety guard: NEVER capture OTP / login codes!
        if (store.blockOtpAndSecrets && SafetyGuard.looksSensitiveOtp("$sender $text")) {
            return
        }

        val replyAction = findReplyAction(sbn.notification)
        if (replyAction != null) {
            replyActions[sbn.key] = replyAction
        }

        val appName = try {
            val ai = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationLabel(ai).toString()
        } catch (_: Exception) {
            pkg
        }

        val captured = CapturedNotification(
            id = UUID.randomUUID().toString(),
            packageName = pkg,
            appName = appName,
            sender = sender.ifEmpty { appName },
            text = text,
            timestamp = sbn.postTime,
            canReply = replyAction != null,
            notificationKey = sbn.key
        )

        app.recentNotifications.add(0, captured)
        while (app.recentNotifications.size > 40) {
            app.recentNotifications.removeAt(app.recentNotifications.lastIndex)
        }
    }

    private fun findReplyAction(notification: Notification): Notification.Action? {
        val actions = notification.actions ?: return null
        return actions.firstOrNull { action ->
            val inputs = action.remoteInputs
            inputs != null && inputs.isNotEmpty()
        }
    }

    fun sendReply(notificationKey: String, message: String): Boolean {
        val action = replyActions[notificationKey] ?: return false
        val remoteInput = action.remoteInputs?.firstOrNull() ?: return false
        val intent = Intent()
        val bundle = Bundle().apply {
            putCharSequence(remoteInput.resultKey, message)
        }
        RemoteInput.addResultsToIntent(arrayOf(remoteInput), intent, bundle)
        return try {
            action.actionIntent.send(this, 0, intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    companion object {
        @Volatile
        var instance: AgentNotificationService? = null
            private set

        private val replyActions = ConcurrentHashMap<String, Notification.Action>()
    }
}
