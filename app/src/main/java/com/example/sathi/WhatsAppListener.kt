package com.example.sathi

import android.app.Notification
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

data class WaMessage(val sender: String, val text: String, val action: Notification.Action?)

/** Captures incoming WhatsApp notifications so Sathi can read and reply to them. */
class WhatsAppListener : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName != "com.whatsapp" && sbn.packageName != "com.whatsapp.w4b") return
        val n = sbn.notification
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val title = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: return
        val text = n.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: return
        val reply = n.actions?.firstOrNull { a -> a.remoteInputs?.isNotEmpty() == true }
        last = WaMessage(title, text, reply)
    }

    companion object {
        @Volatile var last: WaMessage? = null

        /** Sends [text] through WhatsApp's own inline-reply action. Returns false if none is available. */
        fun reply(context: Context, text: String): Boolean {
            val action = last?.action ?: return false
            val input = action.remoteInputs?.firstOrNull() ?: return false
            val intent = Intent()
            val results = Bundle().apply { putCharSequence(input.resultKey, text) }
            RemoteInput.addResultsToIntent(arrayOf(input), intent, results)
            return try { action.actionIntent.send(context, 0, intent); true } catch (e: Exception) { false }
        }
    }
}
