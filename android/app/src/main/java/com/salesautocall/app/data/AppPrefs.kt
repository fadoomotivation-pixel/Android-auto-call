package com.salesautocall.app.data

import android.content.Context

/** Small persisted settings store (currently just the break time between calls). */
object AppPrefs {
    private const val FILE = "salesautocall_prefs"
    private const val KEY_BREAK = "break_seconds"
    private const val KEY_EMAIL = "last_email"
    private const val KEY_CRASH = "last_crash"
    private const val KEY_REVIEW = "review_after_call"
    private const val KEY_GOAL = "daily_goal"
    private const val KEY_CLOUD = "cloud_enabled"
    private const val KEY_INCOMING = "cloud_incoming_enabled"
    private const val KEY_AGENT = "cloud_agent_id"
    private const val KEY_CALLERID = "cloud_caller_id"

    fun getCloudEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_CLOUD, false)
    fun setCloudEnabled(context: Context, v: Boolean) = prefs(context).edit().putBoolean(KEY_CLOUD, v).apply()
    
    fun getIncomingEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_INCOMING, false)
    fun setIncomingEnabled(context: Context, v: Boolean) = prefs(context).edit().putBoolean(KEY_INCOMING, v).apply()

    /**
     * Which WhatsApp a message opens in. Some reps run plain WhatsApp, some the
     * Business one, some both — and on a two-app phone Android otherwise asks
     * every single time, which is a tap on every message all day. "" = ask each
     * time (the system chooser), otherwise the chosen package.
     */
    fun getWhatsAppPkg(context: Context): String = prefs(context).getString("whatsapp_pkg", "") ?: ""
    fun setWhatsAppPkg(context: Context, pkg: String) = prefs(context).edit().putString("whatsapp_pkg", pkg).apply()

    /** Whether we've already sent the rep to the OEM Autostart screen once. */
    fun getAutostartPrompted(context: Context): Boolean = prefs(context).getBoolean("autostart_prompted", false)
    fun setAutostartPrompted(context: Context, v: Boolean) = prefs(context).edit().putBoolean("autostart_prompted", v).apply()

    /**
     * The rep has confirmed they switched Autostart on.
     *
     * Android exposes NO way to read a vendor's Autostart state — there is no
     * permission to check and no API to call. So unlike every other row in the
     * setup gate this one cannot be verified, only asked, and the honest design
     * is a deliberate two-tap confirm: open the vendor screen, come back, say
     * you did it. A rep who lies to this gets a phone that stops syncing and a
     * Phone Health row explaining why — which is strictly better than the app
     * never asking, and never asking is what happened to Ankita and Shweta.
     */
    fun getAutostartConfirmed(context: Context): Boolean = prefs(context).getBoolean("autostart_confirmed", false)
    fun setAutostartConfirmed(context: Context, v: Boolean) = prefs(context).edit().putBoolean("autostart_confirmed", v).apply()

    /**
     * When this handset last completed a call-log sync. 0 = never.
     *
     * The gate needs a LOCAL answer. device_sync_health is the server's copy and
     * is worthless here for the obvious reason: if the phone cannot reach the
     * server, it cannot read the row that would tell it so. This is stamped by
     * syncCallLogs the moment a scan finishes, and it is the only thing in the
     * app that can prove the plumbing works rather than merely look like it
     * should — three green permission ticks proved nothing on Shweta's phone,
     * and Ankita's Xiaomi held every permission while syncing nothing for three
     * days.
     */
    fun getLastSyncOkAt(context: Context): Long = prefs(context).getLong("last_sync_ok_at", 0L)
    fun setLastSyncOkAt(context: Context, v: Long) = prefs(context).edit().putLong("last_sync_ok_at", v).apply()

    /**
     * Why the last heartbeat write failed, or null when it landed.
     *
     * device_sync_health is the table the office uses to find out why a phone
     * has gone blind, and reportSyncHealth wrote it inside a runCatching whose
     * Result was thrown away. devansh singh's phone ran a full scan, uploaded
     * 96 calls, and wrote NO heartbeat — while Ankita's row updated the same
     * morning, so the write path itself was fine. Nobody could see the
     * difference, and the whole diagnosis had to be reconstructed from
     * call_logs timestamps instead of read off Phone Health.
     *
     * A diagnostic that fails silently is worse than no diagnostic: it reports
     * a healthy phone as no phone at all. Kept on the handset because that is
     * the one place still reachable when the server write is what broke.
     */
    fun getHealthWriteError(context: Context): String? = prefs(context).getString("health_write_error", null)
    fun setHealthWriteError(context: Context, v: String?) =
        prefs(context).edit().apply { if (v == null) remove("health_write_error") else putString("health_write_error", v.take(200)) }.apply()

    // getBatteryAsked / setBatteryAsked lived here for exactly one day. They
    // rate-limited a Settings intent that MainActivity fired on every onResume;
    // that whole mechanism is gone, replaced by the setup gate, which asks in
    // one place and re-checks instead of re-asking.

    /** The floating AI Coach shrinks to a mini dot for ONE day only — it never
     *  disappears (still one tap away), and returns to full size tomorrow. */
    fun getCoachMiniDate(context: Context): String = prefs(context).getString("coach_hidden_date", "") ?: ""
    /** Where the edge coach button sits in its band, 0..1 (default a third down). */
    fun getCoachDockPos(context: Context): Float = prefs(context).getFloat("coach_dock_pos", 0.35f)
    fun setCoachDockPos(context: Context, v: Float) = prefs(context).edit().putFloat("coach_dock_pos", v.coerceIn(0f, 1f)).apply()
    fun setCoachMiniDate(context: Context, isoDate: String) = prefs(context).edit().putString("coach_hidden_date", isoDate).apply()
    fun clearCoachMini(context: Context) = prefs(context).edit().remove("coach_hidden_date").apply()
    
    fun getAgentId(context: Context): String = prefs(context).getString(KEY_AGENT, "") ?: ""
    fun setAgentId(context: Context, v: String) = prefs(context).edit().putString(KEY_AGENT, v.trim()).apply()
    fun getCallerId(context: Context): String = prefs(context).getString(KEY_CALLERID, "") ?: ""
    fun setCallerId(context: Context, v: String) = prefs(context).edit().putString(KEY_CALLERID, v.trim()).apply()
    fun getSipPassword(context: Context): String = prefs(context).getString("cloud_sip_password", "") ?: ""
    fun setSipPassword(context: Context, v: String) = prefs(context).edit().putString("cloud_sip_password", v.trim()).apply()

    // Optional manual SIP server override (e.g. a private IP reached over VPN, like
    // the 10.10.10.3:5060 that Zoiper uses). Blank => use the value uroperator returns.
    fun getSipServer(context: Context): String = prefs(context).getString("cloud_sip_server", "") ?: ""
    fun setSipServer(context: Context, v: String) = prefs(context).edit().putString("cloud_sip_server", v.trim()).apply()
    fun getSipPort(context: Context): String = prefs(context).getString("cloud_sip_port", "") ?: ""
    fun setSipPort(context: Context, v: String) = prefs(context).edit().putString("cloud_sip_port", v.trim()).apply()

    // CallerDesk one-tap cloud calling. When ON, a cloud call asks the backend to
    // ring this agent's own phone and bridge the customer (click-to-call) — no SIP,
    // no VPN. The call happens on the native dialer and is recorded server-side.
    fun getCallerdeskCalling(context: Context): Boolean = prefs(context).getBoolean("callerdesk_calling", false)
    fun setCallerdeskCalling(context: Context, v: Boolean) = prefs(context).edit().putBoolean("callerdesk_calling", v).apply()

    // Latest FCM device token (re-registered with the backend after login).
    fun getPushToken(context: Context): String = prefs(context).getString("push_token", "") ?: ""
    fun setPushToken(context: Context, v: String) = prefs(context).edit().putString("push_token", v).apply()

    /** ISO timestamp up to which the rep has already seen assigned-lead alerts. */
    fun getAssignSeenAt(context: Context): String = prefs(context).getString("assign_seen_at", "") ?: ""
    fun setAssignSeenAt(context: Context, v: String) = prefs(context).edit().putString("assign_seen_at", v).apply()

    // Phone's native call-recording folder (SAF tree URI). When set, we harvest
    // the OEM's own both-sides recording instead of the mic-only MediaRecorder.
    fun getRecordingFolder(context: Context): String = prefs(context).getString("native_rec_folder", "") ?: ""
    fun setRecordingFolder(context: Context, uri: String) = prefs(context).edit().putString("native_rec_folder", uri).apply()
    fun clearRecordingFolder(context: Context) = prefs(context).edit().remove("native_rec_folder").apply()

    // Auto-answer the CallerDesk agent-leg callback so the rep taps once, not twice.
    // On by default; reps who share their phone can switch it off and pick up by hand.
    fun getAutoAnswer(context: Context): Boolean = prefs(context).getBoolean("callerdesk_autoanswer", true)
    fun setAutoAnswer(context: Context, v: Boolean) = prefs(context).edit().putBoolean("callerdesk_autoanswer", v).apply()

    fun getDailyGoal(context: Context): Int =
        prefs(context).getInt(KEY_GOAL, 50)

    fun setDailyGoal(context: Context, value: Int) =
        prefs(context).edit().putInt(KEY_GOAL, value.coerceIn(10, 500)).apply()

    /** Home rings: this phone's own daily goals for connected calls and site visits. */
    fun getConnectedGoal(context: Context): Int = prefs(context).getInt("goal_connected", 30).coerceIn(1, 300)
    fun setConnectedGoal(context: Context, value: Int) =
        prefs(context).edit().putInt("goal_connected", value.coerceIn(1, 300)).apply()
    fun getVisitsGoal(context: Context): Int = prefs(context).getInt("goal_visits", 3).coerceIn(1, 30)
    fun setVisitsGoal(context: Context, value: Int) =
        prefs(context).edit().putInt("goal_visits", value.coerceIn(1, 30)).apply()

    fun getBreakSeconds(context: Context): Int =
        prefs(context).getInt(KEY_BREAK, 5)

    fun setBreakSeconds(context: Context, value: Int) =
        prefs(context).edit().putInt(KEY_BREAK, value.coerceIn(1, 59)).apply()

    fun getReviewAfterCall(context: Context): Boolean =
        prefs(context).getBoolean(KEY_REVIEW, true)

    fun setReviewAfterCall(context: Context, value: Boolean) =
        prefs(context).edit().putBoolean(KEY_REVIEW, value).apply()

    // ---------- after a SIM call: shake, don't block ----------
    //
    // The disposition sheet is thrown up the moment a call ends. On a cloud call
    // that is instant, because the app is already in front. On a SIM call it is
    // not: the phone's own in-call screen owns the foreground, our app is behind
    // it, and the sheet only lands once Android has finished tearing that screen
    // down and handing focus back. The rep sits looking at their home screen for
    // a couple of seconds and then gets a full-screen modal thrown at them — it
    // reads as the app being slow, and it interrupts whatever they moved on to.
    //
    // Off (the default) the same question is asked quietly instead: the lead's
    // Update button shakes until it is answered. Nothing is lost — the lead
    // still has no outcome and still shows as unanswered everywhere — it just
    // waits for the rep rather than grabbing them.
    fun getPostCallPopup(context: Context): Boolean = prefs(context).getBoolean("post_call_popup", false)
    fun setPostCallPopup(context: Context, v: Boolean) = prefs(context).edit().putBoolean("post_call_popup", v).apply()

    // The lead card on a call (notify/LeadCallCard): name, budget, last call
    // and promise at the top of the screen while a lead rings. On by default;
    // it still needs "Display over other apps", and without it the rep gets
    // the notification instead.
    fun getLeadCard(context: Context): Boolean = prefs(context).getBoolean("lead_card", true)
    fun setLeadCard(context: Context, v: Boolean) = prefs(context).edit().putBoolean("lead_card", v).apply()

    // ---------- the assistant's own questions ----------

    /** Master switch for every assistant prompt (site visit / callback / day review). */
    /** Settings › Coach. Off hides every coach card, coaching time, good morning and Ask Coach. */
    fun getCoachOn(context: Context): Boolean = prefs(context).getBoolean("coach_on", true)
    fun setCoachOn(context: Context, v: Boolean) = prefs(context).edit().putBoolean("coach_on", v).apply()
    fun getAssistantOn(context: Context): Boolean = prefs(context).getBoolean("assistant_on", true)
    fun setAssistantOn(context: Context, v: Boolean) = prefs(context).edit().putBoolean("assistant_on", v).apply()

    /** The coach's morning call and 4:30 check-in. On by default; part of the assistant, so its master switch wins. */
    fun getCoachCalls(context: Context): Boolean = prefs(context).getBoolean("coach_calls", true)
    fun setCoachCalls(context: Context, v: Boolean) = prefs(context).edit().putBoolean("coach_calls", v).apply()

    /**
     * The hour the day review is allowed to appear, 24h local. Default 7pm.
     *
     * A setting rather than a constant because the right hour is a question
     * about how a particular team works, not about the code: a company whose
     * reps stop calling at 6 wants it at 6, and one that runs till 8:30 does
     * not want the day summed up while there are still calls in it. Clamped to
     * the assistant's own working window — a review that fires at 2am is a
     * notification nobody asked for, whatever the setting says.
     */
    fun getDayReviewHour(context: Context): Int =
        prefs(context).getInt("day_review_hour", 19).coerceIn(12, 21)
    fun setDayReviewHour(context: Context, h: Int) =
        prefs(context).edit().putInt("day_review_hour", h.coerceIn(12, 21)).apply()

    /**
     * How many times this phone has raised "did they come?" for this lead.
     *
     * Used only when the server's visit_check rows could not be read. Two
     * dismissals are not two "not yet" answers — needs_manager is the latter,
     * counted from rep_prompts, and a dismissal must not retire the question.
     */
    fun getVisitAsks(context: Context, contactId: String): Int =
        prefs(context).getInt("visit_asks_$contactId", 0)
    fun bumpVisitAsks(context: Context, contactId: String) =
        prefs(context).edit()
            .putInt("visit_asks_$contactId", getVisitAsks(context, contactId) + 1).apply()

    /** Epoch millis of the last prompt shown — enforces the quiet gap between two. */
    fun getPromptLastAt(context: Context): Long = prefs(context).getLong("prompt_last_at", 0L)
    fun setPromptLastAt(context: Context, v: Long) = prefs(context).edit().putLong("prompt_last_at", v).apply()

    /** How many prompts have been shown on [isoDate] — the daily cap. */
    fun getPromptCount(context: Context, isoDate: String): Int =
        if (prefs(context).getString("prompt_day", "") == isoDate) prefs(context).getInt("prompt_day_count", 0) else 0

    fun bumpPromptCount(context: Context, isoDate: String) {
        val next = getPromptCount(context, isoDate) + 1
        prefs(context).edit().putString("prompt_day", isoDate).putInt("prompt_day_count", next).apply()
    }

    /**
     * Targets already asked about — "<kind>:<id>" keys, cleared each new day.
     *
     * The anti-spam rule that matters most. Without it the same unanswered site
     * visit is a fresh question every hour, which is exactly how a helpful app
     * turns into one the rep swipes away on reflex.
     */
    fun getAskedToday(context: Context, isoDate: String): Set<String> =
        if (prefs(context).getString("asked_day", "") == isoDate)
            prefs(context).getStringSet("asked_keys", emptySet()) ?: emptySet()
        else emptySet()

    fun markAsked(context: Context, isoDate: String, key: String) {
        val keys = getAskedToday(context, isoDate).toMutableSet().also { it.add(key) }
        prefs(context).edit().putString("asked_day", isoDate).putStringSet("asked_keys", keys).apply()
    }

    fun getLastEmail(context: Context): String =
        prefs(context).getString(KEY_EMAIL, "") ?: ""

    fun setLastEmail(context: Context, email: String) =
        prefs(context).edit().putString(KEY_EMAIL, email).apply()

    fun getLastCrash(context: Context): String? =
        prefs(context).getString(KEY_CRASH, null)

    fun setLastCrash(context: Context, text: String) =
        prefs(context).edit().putString(KEY_CRASH, text).apply()

    fun clearLastCrash(context: Context) =
        prefs(context).edit().remove(KEY_CRASH).apply()

    // ---- The Coach card's own memory. NOT a scheduler: nothing here fires
    // anything. The card reads these only to decide whether it may expand
    // itself while the rep is idle on Home, and to keep Learning time to once
    // a day. ----

    /** When the coach last opened itself (ms). It may do so once every 3 hours. */
    fun getCoachRevealAt(context: Context): Long = prefs(context).getLong("coach_reveal_at", 0L)
    fun setCoachRevealAt(context: Context, v: Long) = prefs(context).edit().putLong("coach_reveal_at", v).apply()

    /** The last scored call the rep has already been shown, so a reveal is only ever for something new. */
    fun getCoachSeenCall(context: Context): String = prefs(context).getString("coach_seen_call", "") ?: ""
    fun setCoachSeenCall(context: Context, v: String) = prefs(context).edit().putString("coach_seen_call", v).apply()

    /** The day the rep closed Learning time ("Got it"). It stays closed until tomorrow. */
    fun getLearningDoneDay(context: Context): String = prefs(context).getString("coach_learning_done", "") ?: ""
    fun setLearningDoneDay(context: Context, v: String) = prefs(context).edit().putString("coach_learning_done", v).apply()

    /** The day Learning time last opened itself. At most once a day. */
    fun getLearningShownDay(context: Context): String = prefs(context).getString("coach_learning_shown", "") ?: ""
    fun setLearningShownDay(context: Context, v: String) = prefs(context).edit().putString("coach_learning_shown", v).apply()

    /** The day the morning greeting was shown. Once a day, on the first open. */
    fun getMorningDay(context: Context): String = prefs(context).getString("coach_morning_day", "") ?: ""
    fun setMorningDay(context: Context, v: String) = prefs(context).edit().putString("coach_morning_day", v).apply()

    /** Coaching time: today's call count when it last showed, as "yyyy-mm-dd|count". */
    fun getMomentBase(context: Context): String = prefs(context).getString("coach_moment_base", "") ?: ""
    fun setMomentBase(context: Context, v: String) = prefs(context).edit().putString("coach_moment_base", v).apply()

    /** When Coaching time last showed or last looked and found nothing scored (ms). */
    fun getMomentAt(context: Context): Long = prefs(context).getLong("coach_moment_at", 0L)
    fun setMomentAt(context: Context, v: Long) = prefs(context).edit().putLong("coach_moment_at", v).apply()

    private fun prefs(context: Context) =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
}
