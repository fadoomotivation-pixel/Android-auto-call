package com.salesautocall.app.notify

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.telephony.TelephonyManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.salesautocall.app.MainActivity
import kotlinx.coroutines.launch
import com.salesautocall.app.R

/**
 * Watches the SIM line for calls with leads. Three moments:
 *
 *  1. RINGING  → the lead card (LeadCallCard: one small window, plain views,
 *                no network) so the rep answers with the lead's name, budget
 *                and last call in front of her. Locked phone, no permission
 *                or switched off: a private heads-up notification instead.
 *  2. MISSED   → loud "Call back now" with a one-tap dial action.
 *  3. ANSWERED → after hang-up, "kya baat hui?" that opens the lead so the
 *                conversation gets logged instead of dying.
 *
 * Outbound calls never pass through RINGING. A call the app placed itself gets
 * the card on OFFHOOK (LeadCallCard.noteOutgoing); one dialled from the phone's
 * own dialer does not, because the broadcast does not say who it was. A number
 * that is not a lead gets one small "Not in your CRM" chip while it rings and
 * nothing else: no notification, no lookup, nothing saved.
 */
class LeadRingReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return
        val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return
        // Delivered only when READ_CALL_LOG is granted; the system also fires a
        // second copy of each broadcast without the number — we keep the first
        // non-blank one we see for the ringing episode.
        val number = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)

        when (state) {
            TelephonyManager.EXTRA_STATE_RINGING -> {
                if (!number.isNullOrBlank() && number != ringingNumber) {
                    ringingNumber = number
                    answered = false
                    val hit = LeadRing.lookup(context, number)
                    // The card on screen when it can be shown (unlocked, allowed);
                    // the private notification otherwise. Never both.
                    if (LeadCallCard.canShow(context)) {
                        if (hit != null) LeadCallCard.showLead(context, hit)
                        else LeadCallCard.showUnknown(context, number)
                    }
                    if (hit != null && !hit.multi && !LeadCallCard.isShowing()) {
                        notify(context, RING_ID, ringNotification(context, hit, number))
                    }
                }
            }
            TelephonyManager.EXTRA_STATE_OFFHOOK -> {
                if (ringingNumber != null) {
                    if (!answered) LeadCallCard.collapseLater(context)
                    answered = true
                    NotificationManagerCompat.from(context).cancel(RING_ID)
                } else if (!LeadCallCard.isShowing()) {
                    // Outgoing. The broadcast carries no number, so only a call
                    // the app placed itself (Call button, auto-dialler) gets a
                    // card. It folds after ten seconds — this is when the number
                    // starts ringing on their side, not when they pick up.
                    val out = LeadCallCard.takeOutgoing()
                    val hit = out?.let { LeadRing.lookup(context, it) }
                    if (hit != null && LeadCallCard.canShow(context)) {
                        LeadCallCard.showLead(context, hit)
                        LeadCallCard.collapseLater(context)
                    }
                }
            }
            TelephonyManager.EXTRA_STATE_IDLE -> {
                // SOME call just ended on this phone. Pull the call log in NOW —
                // before any question of who it was or which way it went.
                //
                // This used to sit below two early returns: `ringingNumber` is
                // only ever set in the RINGING branch, and outgoing calls never
                // pass through RINGING, so every call the rep dialled from the
                // phone's own dialer ended without a sync. A second return
                // skipped it again for any number not already a lead. The whole
                // point of off-CRM capture is calls the CRM doesn't know about
                // yet, so those two guards were switching off the feature for
                // exactly the calls it exists to catch. One company's calls were
                // reaching the dashboard a median of four and a half hours late,
                // all 123 of them dialled outside the app.
                //
                // The work is cheap, deduped (REPLACE) and already crash-guarded,
                // so it is safe on every call. The log lands in seconds and the
                // recording ~2 min later, once the phone finishes writing it.
                // The card goes the moment the call does, on every path.
                LeadCallCard.clear(context)
                scheduleImmediateSync(context)
                syncInlineNow(context)

                val num = ringingNumber ?: return
                val wasAnswered = answered
                ringingNumber = null
                answered = false
                NotificationManagerCompat.from(context).cancel(RING_ID)
                val hit = LeadRing.lookup(context, num)?.takeIf { !it.multi } ?: return
                if (wasAnswered) {
                    notify(context, LOG_ID, logNotification(context, hit))
                } else {
                    notify(context, MISSED_ID, missedNotification(context, hit, num))
                    // Unlocked and allowed: the card comes back with Call back /
                    // Dismiss, so the rep does not have to dig for the notification.
                    if (LeadCallCard.canShow(context)) LeadCallCard.showMissed(context, hit, num)
                }
            }
        }
    }

    // ---------- notifications ----------

    private fun openLeadPi(context: Context, contactId: String, req: Int): PendingIntent =
        PendingIntent.getActivity(
            context, req,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra("open_contact_id", contactId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun who(hit: LeadRing.Hit): String = hit.name

    /** "Interested · Warm", then the promise or the one-line hint. */
    private fun subtitle(hit: LeadRing.Hit): String = buildString {
        if (hit.dnc) { append("Do Not Call. Do not make follow-up calls."); return@buildString }
        (hit.stage ?: hit.status)?.takeIf { it.isNotBlank() }?.let {
            append(it.replace('_', ' ').replaceFirstChar { c -> c.uppercase() })
        }
        hit.temperature?.let { if (isNotEmpty()) append(" · "); append(it.replaceFirstChar { c -> c.uppercase() }) }
        val more = hit.promise?.let { "Promised: $it" } ?: hit.summary ?: hit.hint
        more?.let { if (isNotEmpty()) append("\n"); append(it) }
        if (isEmpty()) append("Your lead is calling")
    }

    /** What a locked phone shows: that a lead called, and nothing about them. */
    private fun publicVersion(context: Context, channel: String, title: String) =
        NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .build()

    private fun ringNotification(context: Context, hit: LeadRing.Hit, number: String) =
        NotificationCompat.Builder(context, LeadRing.CHANNEL_RING)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("${who(hit)} is calling")
            .setContentText(subtitle(hit))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion(context, LeadRing.CHANNEL_RING, "Lead calling"))
            .setStyle(NotificationCompat.BigTextStyle().bigText(subtitle(hit)))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            // The phone is already ringing out loud — stay silent, just be seen.
            .setSilent(true)
            .setAutoCancel(true)
            .setTimeoutAfter(60_000L)
            .setContentIntent(openLeadPi(context, hit.contactId, number.hashCode()))
            .build()

    private fun missedNotification(context: Context, hit: LeadRing.Hit, number: String) =
        NotificationCompat.Builder(context, LeadRing.CHANNEL_MISSED)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Missed call from ${who(hit)}")
            .setContentText(subtitle(hit))
            .setStyle(NotificationCompat.BigTextStyle().bigText(
                if (hit.dnc) subtitle(hit)
                else subtitle(hit) + "\nThey called you themselves. Call back soon.",
            ))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setCategory(NotificationCompat.CATEGORY_MISSED_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion(context, LeadRing.CHANNEL_MISSED, "Missed lead call"))
            .setAutoCancel(true)
            .setContentIntent(openLeadPi(context, hit.contactId, number.hashCode()))
            .apply { if (!hit.dnc) addAction(
                R.drawable.ic_launcher_foreground, "Call back",
                PendingIntent.getActivity(
                    context, number.hashCode() + 1,
                    Intent(Intent.ACTION_CALL, Uri.parse("tel:$number")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                ),
            ) }
            .build()

    private fun logNotification(context: Context, hit: LeadRing.Hit) =
        NotificationCompat.Builder(context, LeadRing.CHANNEL_RING)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Talked to ${hit.name}. What happened?")
            .setContentText("Tap to save the outcome so nothing is forgotten.")
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion(context, LeadRing.CHANNEL_RING, "Lead call ended"))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setSilent(true)
            .setAutoCancel(true)
            .setTimeoutAfter(30 * 60_000L)
            .setContentIntent(openLeadPi(context, hit.contactId, hit.contactId.hashCode()))
            .build()

    private fun notify(context: Context, id: Int, n: android.app.Notification) {
        val nm = NotificationManagerCompat.from(context)
        if (nm.areNotificationsEnabled()) runCatching { nm.notify(id, n) }
    }

    /**
     * Sync the call log HERE, in the receiver, not only via WorkManager.
     *
     * scheduleImmediateSync() below does the right thing and it is not enough.
     * It ENQUEUES work; whether that work ever runs is the OEM's decision, and
     * on the handsets the reps actually carry the answer is often no. Ankita's
     * Xiaomi went 3h07m without a single sync today (last 15:28 IST, checked at
     * 18:35) while she worked her way down her call log. Every lead she rang in
     * those three hours — Vicky, Sunil Mishra, Rajvir Panwar, twenty more — was
     * sitting on the handset, so the founder's Pulse showed her with 0 calls
     * and 0 minutes. Nothing was mislabelled; the rows simply never arrived.
     *
     * goAsync() takes the work out of WorkManager's hands entirely: the system
     * keeps the process alive for a short window (~10s) for this broadcast, and
     * PHONE_STATE is delivered to a manifest receiver even when the app is not
     * running. A delta sync now takes one request rather than one per call, so
     * it comfortably fits.
     *
     * The enqueue STAYS. This is a fast path, not a replacement: if the window
     * closes first, or there is no network this second, WorkManager and the
     * 15-minute periodic job are still the safety net. Bounded and
     * crash-guarded, because this runs while a call is being torn down and a
     * throw here would take the app down on every single call.
     */
    private fun syncInlineNow(context: Context) = runCatching {
        val pending = goAsync()
        val app = context.applicationContext
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            try {
                kotlinx.coroutines.withTimeoutOrNull(9_000L) {
                    com.salesautocall.app.data.Repository.syncCallLogs(app)
                }
            } catch (_: Throwable) {
                // WorkManager still has it. Never let a teardown-time failure
                // surface as a crash on the rep's phone.
            } finally {
                runCatching { pending.finish() }
            }
        }
    }.getOrElse { }

    /** One-shot call-log sync right away + a recording harvest ~2 minutes later
     *  (the phone's recorder needs a moment to close the file). Unique names
     *  coalesce bursts, e.g. a missed call followed by an instant retry. */
    private fun scheduleImmediateSync(context: Context) = runCatching {
        val net = androidx.work.Constraints.Builder()
            .setRequiredNetworkType(androidx.work.NetworkType.CONNECTED).build()
        val wm = androidx.work.WorkManager.getInstance(context)
        wm.enqueueUniqueWork(
            "lead_call_ended_log",
            androidx.work.ExistingWorkPolicy.REPLACE,
            androidx.work.OneTimeWorkRequestBuilder<com.salesautocall.app.data.CallLogSyncWorker>()
                .setConstraints(net).build(),
        )
        wm.enqueueUniqueWork(
            "lead_call_ended_recording",
            androidx.work.ExistingWorkPolicy.REPLACE,
            androidx.work.OneTimeWorkRequestBuilder<com.salesautocall.app.data.RecordingSyncWorker>()
                .setConstraints(net)
                .setInputData(
                    androidx.work.Data.Builder()
                        .putBoolean(com.salesautocall.app.data.RecordingSyncWorker.KEY_FORCE, true).build(),
                )
                .setInitialDelay(2, java.util.concurrent.TimeUnit.MINUTES).build(),
        )
    }

    companion object {
        private const val RING_ID = 4101
        private const val MISSED_ID = 4102
        private const val LOG_ID = 4103

        // One ringing episode at a time; broadcasts arrive on the main thread
        // so plain vars are safe.
        private var ringingNumber: String? = null
        private var answered = false
    }
}
