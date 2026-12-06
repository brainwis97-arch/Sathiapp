package com.example.sathi

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import android.provider.ContactsContract

/** Turns a spoken sentence (Bangla-in-English letters, English, or Bangla script) into an action. */
class Assistant(private val ctx: Context, private val say: (String) -> Unit) {
    private var pendingReply: String? = null

    fun handle(raw: String): String {
        val t = raw.lowercase().trim()
        val answer = when {
            pendingReply != null && Regex("\\b(send|pathao|yes|hya|হ্যাঁ|পাঠাও)\\b").containsMatchIn(t) -> sendPending()
            pendingReply != null && Regex("\\b(cancel|na|no|না)\\b").containsMatchIn(t) -> { pendingReply = null; "Cancelled." }
            "alarm" in t || "অ্যালার্ম" in t -> setAlarm(t)
            "whatsapp" in t && ("call" in t || "কল" in t) -> whatsappCall(t)
            Regex("\\b(call|phone|ফোন|কল)\\b").containsMatchIn(t) -> normalCall(t)
            Regex("(reply|uttor|উত্তর)").containsMatchIn(t) -> prepareReply(raw)
            Regex("(read|message|pora|পড়)").containsMatchIn(t) -> readMessage()
            else -> "Try: \"kal sokal 7 tay alarm set koro\", \"Rafi ke call koro\", \"read my WhatsApp message\" or \"Ma ke WhatsApp call koro\"."
        }
        say(answer)
        return answer
    }

    private fun setAlarm(t: String): String {
        val m = Regex("(\\d{1,2})(?::(\\d{2}))?").find(t) ?: return "Which time?"
        var h = m.groupValues[1].toInt()
        val min = m.groupValues[2].ifEmpty { "0" }.toInt()
        val pm = Regex("(pm|bikel|raat|rat|সন্ধ্যা|রাত|বিকেল)").containsMatchIn(t)
        if (pm && h < 12) h += 12
        if (h > 23) return "That time looks wrong."
        ctx.startActivity(Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, h); putExtra(AlarmClock.EXTRA_MINUTES, min)
            putExtra(AlarmClock.EXTRA_SKIP_UI, true); addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
        return "Alarm set for %d:%02d.".format(h, min)
    }

    private fun whatsappCall(t: String): String {
        val name = (Regex("(\\p{L}+)\\s+(?:ke|কে)\\b").find(t)?.groupValues?.get(1)
            ?: Regex("call\\s+(\\p{L}+)").find(t)?.groupValues?.get(1)) ?: return "Whom should I call?"
        // WhatsApp exposes a "voip call" row on each contact it syncs.
        val cur = ctx.contentResolver.query(
            ContactsContract.Data.CONTENT_URI,
            arrayOf(ContactsContract.Data._ID, ContactsContract.Data.DISPLAY_NAME),
            "${ContactsContract.Data.MIMETYPE}=? AND ${ContactsContract.Data.DISPLAY_NAME} LIKE ?",
            arrayOf("vnd.android.cursor.item/vnd.com.whatsapp.voip.call", "%$name%"), null
        )
        cur?.use {
            if (it.count > 1) return "More than one contact matches $name. Say the full name."
            if (it.moveToFirst()) {
                val uri = Uri.withAppendedPath(ContactsContract.Data.CONTENT_URI, it.getLong(0).toString())
                ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "vnd.android.cursor.item/vnd.com.whatsapp.voip.call")
                    .setPackage("com.whatsapp").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return "Calling ${it.getString(1)} on WhatsApp…"
            }
        }
        return "No WhatsApp contact found for $name (is Contacts permission on?)."
    }

    private fun readMessage(): String {
        val m = WhatsAppListener.last ?: return "No new WhatsApp message, or notification access is off."
        return "${m.sender} says: ${m.text}"
    }

    private fun prepareReply(raw: String): String {
        val body = Regex("(?i)(?:reply|uttor|উত্তর)\\s*(?:koro|kor|দাও)?\\s*[,:]?\\s*(.+)").find(raw)?.groupValues?.get(1)
            ?.trim()?.trim('"') ?: return "What should I reply?"
        val m = WhatsAppListener.last ?: return "No message to reply to."
        pendingReply = body
        return "Reply to ${m.sender}: \"$body\". Say send to confirm."
    }

    private fun sendPending(): String {
        val body = pendingReply ?: return ""
        pendingReply = null
        return if (WhatsAppListener.reply(ctx, body)) "Sent." else "Couldn't send. Open the chat and try again."
    }

    private val emergency = setOf("999", "112", "911", "100", "101", "102", "998")

    private fun normalCall(t: String): String {
        val target = (Regex("(\\p{L}+|\\d+)\\s+(?:ke|কে)\\b").find(t)?.groupValues?.get(1)
            ?: Regex("(?:call|phone)\\s+(\\p{L}+|\\d+)").find(t)?.groupValues?.get(1)) ?: return "Whom should I call?"
        if (target in emergency) return "I won't dial emergency numbers. Please dial $target yourself."
        val number: String
        if (target.all { it.isDigit() }) number = target else {
            val cur = ctx.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER, ContactsContract.CommonDataKinds.Phone.CONTACT_ID),
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?", arrayOf("%$target%"), null
            )
            val rows = mutableListOf<Pair<String, Long>>()
            cur?.use { while (it.moveToNext()) rows.add(it.getString(0) to it.getLong(1)) }
            if (rows.isEmpty()) return "No contact found for $target."
            if (rows.map { it.second }.distinct().size > 1) return "More than one contact matches $target. Say the full name."
            number = rows.first().first
        }
        ctx.startActivity(Intent(Intent.ACTION_CALL, Uri.parse("tel:" + Uri.encode(number))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return "Calling $target…"
    }
}
