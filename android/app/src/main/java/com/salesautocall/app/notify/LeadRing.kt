package com.salesautocall.app.notify

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import com.salesautocall.app.data.Contact
import com.salesautocall.app.data.LeadMemory
import com.salesautocall.app.data.LeadWork
import org.json.JSONObject

/**
 * "Lead Ring" — inbound awareness. The CRM keeps a small on-device map of
 * phone → lead so that the instant a lead calls (the highest-intent moment in
 * the funnel) the phone can say who it is, catch the missed ones, and ask for
 * the outcome afterwards.
 *
 * The map is read with no network, ever: the phone is already ringing, and a
 * card that waits on the server arrives after the rep has said "hello, kaun?".
 * It holds only the rep's own leads (whatever fetchLeads returned for this
 * login) and is wiped on sign-out, so a second login on the phone never sees
 * the first one's buyers.
 */
object LeadRing {

    const val CHANNEL_RING = "lead_ring"
    const val CHANNEL_MISSED = "lead_missed"
    private const val FILE = "lead_ring_cache"

    data class Hit(
        val contactId: String,
        val name: String,
        val temperature: String?,
        val status: String?,
        /** One line of context to greet with — AI next action or the latest note. */
        val hint: String?,
        val stage: String? = null,
        val budget: String? = null,
        val project: String? = null,
        /** ISO time of the last real conversation. */
        val lastCallAt: String? = null,
        /** Where the last conversation stopped, from the stored call memory. */
        val summary: String? = null,
        /** What the rep promised on a recorded call. */
        val promise: String? = null,
        /** ISO time the next callback is booked for. */
        val nextAt: String? = null,
        /** ISO time of a booked site visit that has not happened yet. */
        val visitAt: String? = null,
        val dnc: Boolean = false,
        /** Two leads share this number. Show no detail; sort it out in the app. */
        val multi: Boolean = false,
    )

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_RING, "Lead calling", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Shows who is calling when it's one of your leads"
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_MISSED, "Missed lead calls", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "A lead called you and you missed it"
            }
        )
    }

    private fun digits(raw: String?): String = raw.orEmpty().filter { it.isDigit() }.takeLast(10)

    private fun isDnc(c: Contact) =
        c.stage.equals("dnc", ignoreCase = true) || c.status.equals("dnc", ignoreCase = true)

    /** Refresh the on-device phone → lead map. Called whenever leads load. */
    fun cache(
        context: Context,
        leads: List<Contact>,
        work: Map<String, LeadWork> = emptyMap(),
        memory: Map<String, LeadMemory> = emptyMap(),
    ) {
        runCatching {
            val map = JSONObject()
            for (c in leads) {
                val id = c.id ?: continue
                val w = work[id]
                val m = memory[id]
                // A visit that already has an arrival or an outcome is history,
                // not something to remind the rep of during the call.
                val visit = c.siteVisitAt?.takeIf { c.siteVisitArrivedAt == null && c.siteVisitOutcome == null }
                val entry = JSONObject()
                    .put("id", id)
                    .put("name", c.name ?: "")
                    .put("temp", c.temperature ?: "")
                    .put("status", c.status)
                    .put("stage", c.stage)
                    .put("hint", (c.aiNextAction ?: c.notes)?.take(120) ?: "")
                    .put("budget", c.budget ?: "")
                    .put("project", c.siteVisitProject ?: c.territory ?: "")
                    .put("last", w?.lastCallAt ?: "")
                    .put("summary", m?.whereWeLeftIt?.take(140) ?: "")
                    .put("promise", w?.promiseText?.take(80) ?: "")
                    .put("next", w?.dueAt ?: "")
                    .put("visit", visit ?: "")
                    .put("dnc", isDnc(c))
                for (key in listOf(digits(c.phone), digits(c.altPhone))) {
                    if (key.length < 7) continue
                    val prev = map.optJSONObject(key)
                    // Two different leads on one number: never show the wrong
                    // buyer's budget. The card says so and the rep checks after.
                    if (prev != null && prev.optString("id") != id) {
                        map.put(key, JSONObject().put("multi", true))
                    } else {
                        map.put(key, entry)
                    }
                }
            }
            context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
                .edit().putString("map", map.toString()).apply()
        }
    }

    /** Forget every lead on this phone. Called on sign-out. */
    fun clear(context: Context) {
        runCatching { context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().clear().apply() }
    }

    /** Instant, offline lookup used by the ring receiver. */
    fun lookup(context: Context, number: String?): Hit? {
        val key = digits(number)
        if (key.length < 7) return null
        return runCatching {
            val raw = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
                .getString("map", null) ?: return null
            val entry = JSONObject(raw).optJSONObject(key) ?: return null
            if (entry.optBoolean("multi")) {
                return Hit(contactId = "", name = "Multiple matching leads", temperature = null,
                    status = null, hint = null, multi = true)
            }
            fun s(k: String) = entry.optString(k).ifBlank { null }
            Hit(
                contactId = entry.getString("id"),
                name = entry.optString("name").ifBlank { number.orEmpty() },
                temperature = s("temp"),
                status = s("status"),
                hint = s("hint"),
                stage = s("stage"),
                budget = s("budget"),
                project = s("project"),
                lastCallAt = s("last"),
                summary = s("summary"),
                promise = s("promise"),
                nextAt = s("next"),
                visitAt = s("visit"),
                dnc = entry.optBoolean("dnc"),
            )
        }.getOrNull()
    }
}
