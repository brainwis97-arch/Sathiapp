package com.example.sathi

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import android.provider.ContactsContract

/** Turns a spoken sentence (Banglish, English or Bangla script) into an action. */
class Assistant(private val ctx: Context, private val say: (String) -> Unit) {
    private var pendingReply: String? = null
    private data class C(val id: Long, val name: String)

    private val ALARM = listOf("alarm", "অ্যালার্ম", "এলার্ম", "অ্যালারাম", "এলারাম")
    private val WA = listOf("whatsapp", "whats app", "হোয়াটসঅ্যাপ", "হোয়াটস অ্যাপ", "হোয়াটসএপ", "ওয়াটসঅ্যাপ", "হোয়াটসএ্যাপ")
    private val CALL = listOf("call", "phone", "ফোন", "কল", "কোল")
    private val REPLY = listOf("reply", "uttor", "উত্তর", "রিপ্লাই", "রিপ্লে")
    private val READ = listOf("read", "message", "msg", "pora", "পড়", "মেসেজ", "মেসেজ")
    private val SEND = setOf("send", "pathao", "yes", "hya", "হ্যাঁ", "পাঠাও", "সেন্ড")
    private val NO = setOf("cancel", "no", "na", "না", "বাতিল")
    private val emergency = setOf("999", "112", "911", "100", "101", "102", "998")
    private val VOIP = "vnd.android.cursor.item/vnd.com.whatsapp.voip.call"

    private fun any(t: String, k: List<String>) = k.any { it in t }

    /** Everything except alarms needs the phone unlocked when it is locked. */
    fun needsUnlock(raw: String) = !any(raw.lowercase(), ALARM)

    fun handle(raw: String): String {
        val t = raw.lowercase().trim().map { c -> if (c in '০'..'৯') ('0' + (c - '০')) else c }.joinToString("")
        val tokens = t.split(Regex("\\s+"))
        val answer = try {
            when {
                pendingReply != null && tokens.any { it in SEND } -> sendPending()
                pendingReply != null && tokens.any { it in NO } -> { pendingReply = null; "Cancelled." }
                any(t, REPLY) -> prepareReply(raw)
                any(t, ALARM) -> setAlarm(t)
                any(t, CALL) && any(t, WA) -> whatsappCall(t)
                any(t, CALL) -> normalCall(t)
                any(t, READ) -> readMessage()
                else -> "Try: \"Rafi ke call koro\", \"Ma ke WhatsApp call koro\", \"read my WhatsApp message\" or \"kal sokal 7 tay alarm set koro\"."
            }
        } catch (e: SecurityException) {
            "Permission missing. Allow Contacts and Phone for Sathi in app settings."
        }
        say(answer)
        return answer
    }

    // ---------- alarm ----------
    private fun setAlarm(t: String): String {
        val m = Regex("(\\d{1,2})(?::(\\d{2}))?").find(t) ?: return "Which time?"
        var h = m.groupValues[1].toInt()
        val min = m.groupValues[2].ifEmpty { "0" }.toInt()
        val pm = Regex("(pm|bikel|raat|rat|sondha|সন্ধ্যা|রাত|বিকেল)").containsMatchIn(t)
        if (pm && h < 12) h += 12
        if (h > 23) return "That time looks wrong."
        ctx.startActivity(Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, h); putExtra(AlarmClock.EXTRA_MINUTES, min)
            putExtra(AlarmClock.EXTRA_SKIP_UI, true); addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
        return "Alarm set for %d:%02d.".format(h, min)
    }

    // ---------- contacts ----------
    private fun extractTarget(t: String): String? {
        val skip = setOf("koro", "kor", "korbo", "dao", "করো", "কর", "দাও", "to", "on", "whatsapp")
        Regex("(\\S+)\\s+(?:ke|কে|কি)(?:\\s|$)").find(t)?.groupValues?.get(1)?.trim(',', '.')?.let { return it }
        Regex("(?:call|phone|কল|ফোন)\\s+(?:to\\s+)?(\\S+)").find(t)?.groupValues?.get(1)
            ?.trim(',', '.')?.takeIf { it !in skip && it !in WA }?.let { return it }
        Regex("(\\S+?)কে(?:\\s|$)").find(t)?.groupValues?.get(1)?.let { return it }
        return null
    }

    private fun allContacts(): List<C> {
        val out = mutableListOf<C>()
        ctx.contentResolver.query(
            ContactsContract.Contacts.CONTENT_URI,
            arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.DISPLAY_NAME),
            "${ContactsContract.Contacts.HAS_PHONE_NUMBER}=1", null, null
        )?.use { while (it.moveToNext()) out.add(C(it.getLong(0), it.getString(1) ?: "")) }
        return out
    }

    private fun resolve(target: String): Pair<C?, String> {
        val q = lat(target).replace(" ", "")
        if (q.isEmpty()) return null to "Whom should I call?"
        val contacts = allContacts()
        if (contacts.isEmpty()) return null to "No contacts found. Is Contacts permission on?"
        val th = maxOf(1, q.length / 3)
        val scored = contacts.mapNotNull { c ->
            val toks = lat(c.name).split(" ").filter { it.isNotEmpty() }
            if (toks.isEmpty()) return@mapNotNull null
            val d = toks.minOf { tk -> if (tk.startsWith(q) || (tk.length >= 3 && q.startsWith(tk))) 0 else lev(q, tk) }
            if (d <= th) c to d else null
        }
        if (scored.isEmpty()) return null to "No contact found for $target."
        val best = scored.minOf { it.second }
        val top = scored.filter { it.second == best }.map { it.first }
        if (top.size > 1) return null to "Did you mean " + top.take(3).joinToString(" or ") { it.name } + "? Say the full name."
        return top[0] to ""
    }

    private fun lev(a: String, b: String): Int {
        var prev = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val cur = IntArray(b.length + 1); cur[0] = i
            for (j in 1..b.length) cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            prev = cur
        }
        return prev[b.length]
    }

    private val BN = mapOf(
        'ক' to "k", 'খ' to "kh", 'গ' to "g", 'ঘ' to "gh", 'ঙ' to "ng", 'চ' to "ch", 'ছ' to "ch", 'জ' to "j", 'ঝ' to "jh",
        'ঞ' to "n", 'ট' to "t", 'ঠ' to "th", 'ড' to "d", 'ঢ' to "dh", 'ণ' to "n", 'ত' to "t", 'থ' to "th", 'দ' to "d",
        'ধ' to "dh", 'ন' to "n", 'প' to "p", 'ফ' to "f", 'ব' to "b", 'ভ' to "bh", 'ম' to "m", 'য' to "y", 'র' to "r",
        'ল' to "l", 'শ' to "sh", 'ষ' to "sh", 'স' to "s", 'হ' to "h", 'ড়' to "r", 'ঢ়' to "r", 'য়' to "y", 'ৎ' to "t",
        'ং' to "ng", 'ঃ' to "h", 'ঁ' to "", '্' to "", 'অ' to "a", 'আ' to "a", 'ই' to "i", 'ঈ' to "i", 'উ' to "u",
        'ঊ' to "u", 'এ' to "e", 'ঐ' to "oi", 'ও' to "o", 'ঔ' to "ou", 'া' to "a", 'ি' to "i", 'ী' to "i", 'ু' to "u",
        'ূ' to "u", 'ে' to "e", 'ৈ' to "oi", 'ো' to "o", 'ৌ' to "ou", 'ৃ' to "ri"
    )

    private fun lat(s: String): String {
        val sb = StringBuilder()
        for (ch in s.lowercase()) sb.append(BN[ch] ?: ch.toString())
        return sb.toString().filter { it.isLetterOrDigit() || it == ' ' }
    }

    // ---------- calls ----------
    private fun whatsappCall(t: String): String {
        val target = extractTarget(t) ?: return "Whom should I call on WhatsApp?"
        val (c, err) = resolve(target)
        if (c == null) return err
        var dataId: Long? = null
        ctx.contentResolver.query(
            ContactsContract.Data.CONTENT_URI, arrayOf(ContactsContract.Data._ID),
            "${ContactsContract.Data.MIMETYPE}=? AND ${ContactsContract.Data.CONTACT_ID}=?",
            arrayOf(VOIP, c.id.toString()), null
        )?.use { if (it.moveToFirst()) dataId = it.getLong(0) }
        val id = dataId ?: return "${c.name} has no WhatsApp call entry. Is WhatsApp contact sync on?"
        val uri = Uri.withAppendedPath(ContactsContract.Data.CONTENT_URI, id.toString())
        ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, VOIP).setPackage("com.whatsapp").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return "Calling ${c.name} on WhatsApp…"
    }

    private fun normalCall(t: String): String {
        val target = extractTarget(t) ?: return "Whom should I call?"
        val number: String
        val label: String
        if (target.all { it.isDigit() || it == '+' }) {
            if (target in emergency) return "I won't dial emergency numbers. Please dial $target yourself."
            number = target; label = target
        } else {
            val (c, err) = resolve(target)
            if (c == null) return err
            var n: String? = null
            ctx.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI, arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID}=?", arrayOf(c.id.toString()), null
            )?.use { if (it.moveToFirst()) n = it.getString(0) }
            number = n ?: return "${c.name} has no phone number."
            label = c.name
        }
        ctx.startActivity(Intent(Intent.ACTION_CALL, Uri.parse("tel:" + Uri.encode(number))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return "Calling $label…"
    }

    // ---------- WhatsApp messages ----------
    private fun readMessage(): String {
        val m = WhatsAppListener.last ?: return "No new WhatsApp message, or notification access is off."
        return "${m.sender} says: ${m.text}"
    }

    private fun prepareReply(raw: String): String {
        val body = Regex("(?i)(?:reply|uttor|উত্তর|রিপ্লাই|রিপ্লে)\\s*(?:koro|kor|দাও|করো|কর)?\\s*[,:]?\\s*(.+)")
            .find(raw)?.groupValues?.get(1)?.trim()?.trim('"') ?: return "What should I reply?"
        val m = WhatsAppListener.last ?: return "No message to reply to."
        pendingReply = body
        return "Reply to ${m.sender}: \"$body\". Say send to confirm."
    }

    private fun sendPending(): String {
        val body = pendingReply ?: return ""
        pendingReply = null
        return if (WhatsAppListener.reply(ctx, body)) "Sent." else "Couldn't send. Open the chat and try again."
    }
}
