package com.salesautocall.app.notify

import android.Manifest
import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import com.salesautocall.app.R
import com.salesautocall.app.data.AppPrefs
import com.salesautocall.app.ui.design.AppColors
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min

/**
 * THE LEAD CARD ON A CALL. Who is on the line, before the rep says hello.
 *
 * A known lead rings (or the rep dials one from the app): a dark card at the
 * top of the screen, the way Truecaller names a caller, but with what the CRM
 * knows: name, stage, temperature, budget and project, the last call and its
 * AI summary, what was promised, the next step and the site visit. Ten seconds
 * after the call is answered it folds to one chip, so it never sits on top of
 * a conversation. The call ends: it is gone, at once. A lead the rep MISSED
 * gets the same card with Call back and Dismiss.
 *
 * WHY THIS IS SAFE WHERE THE OLD OVERLAY WAS NOT. The old one (CallOverlay,
 * now a no-op) drew a whole in-call screen over the dialer and it lagged. This
 * is one small window of plain Android views, no Compose, no animation, no
 * network: it reads the on-device LeadRing map and is drawn in one pass.
 * - It never covers the native Answer and End buttons: it sits under the
 *   status bar and is capped at 35% of the screen. Rows that do not fit are
 *   dropped from the bottom, lowest priority first.
 * - It takes no focus and lets every touch outside itself fall through to the
 *   dialer (FLAG_NOT_FOCUSABLE + FLAG_NOT_TOUCH_MODAL).
 * - It never shows on a locked phone: anyone holding the phone would read the
 *   buyer's budget. The lock screen gets the private notification instead.
 * - No "Display over other apps" permission, or the rep switched it off in
 *   Settings: nothing is drawn and the notification does the job.
 *
 * Spec: docs/design/astra-lead-card.md (Astra, 13 Dec 2026), with the
 * founder's mockups: icons on each row, tags as pills, a drag handle.
 */
object LeadCallCard {

    private enum class Mode { CARD, CHIP, MISSED }

    private val main = Handler(Looper.getMainLooper())
    private var view: View? = null
    private var hit: LeadRing.Hit? = null
    private var number: String? = null
    private var dismissed = false
    private var collapseTask: Runnable? = null
    private var missedTask: Runnable? = null

    @Volatile private var outgoing: Pair<String, Long>? = null

    // ---- colours: the phone's own dark call surface (AppColors.Call) ----
    private val bg get() = AppColors.Call.BgElevated.toArgb()
    private val pill get() = AppColors.Call.Control.toArgb()
    private val ink get() = AppColors.Call.TextPrimary.toArgb()
    private val sub get() = AppColors.Call.TextSecondary.toArgb()
    private val faint get() = AppColors.Call.TextTertiary.toArgb()
    private val hair get() = AppColors.Call.Hairline.toArgb()
    private val red get() = AppColors.Call.End.toArgb()
    private val blue = 0xFF0A84FF.toInt()    // iOS dark-mode blue: icons and Call back
    private val amber = 0xFFFF9F0A.toInt()   // iOS dark-mode orange
    private val grey = 0xFF8E8E93.toInt()

    /** The app is about to place this call itself. Read once, on OFFHOOK. */
    fun noteOutgoing(phone: String) { outgoing = phone to SystemClock.elapsedRealtime() }

    fun takeOutgoing(): String? {
        val o = outgoing ?: return null
        outgoing = null
        return o.first.takeIf { SystemClock.elapsedRealtime() - o.second < 60_000L }
    }

    fun isShowing() = view != null

    /** Prefs on, permission granted, phone unlocked. Anything else: notification only. */
    fun canShow(context: Context): Boolean {
        if (!AppPrefs.getLeadCard(context)) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(context)) return false
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        return km?.isKeyguardLocked != true
    }

    fun showLead(context: Context, lead: LeadRing.Hit) {
        if (dismissed || (hit?.contactId == lead.contactId && view != null)) return
        hit = lead; number = null
        render(context.applicationContext, Mode.CARD)
    }

    /** A number the CRM does not have. Shown while it rings; gone on answer. */
    fun showUnknown(context: Context, phone: String?) {
        if (dismissed || view != null) return
        hit = null; number = phone
        render(context.applicationContext, Mode.CARD)
    }

    /**
     * A lead rang and nobody answered. The card comes back with Call back and
     * Dismiss, and leaves on its own after two minutes; the missed-call
     * notification stays for later.
     */
    fun showMissed(context: Context, lead: LeadRing.Hit, phone: String) {
        hit = lead; number = phone; dismissed = false
        val app = context.applicationContext
        render(app, Mode.MISSED)
        missedTask?.let { main.removeCallbacks(it) }
        missedTask = Runnable { clear(app) }.also { main.postDelayed(it, 120_000L) }
    }

    /** The call was answered (or an outgoing one started). Fold in [ms]. */
    fun collapseLater(context: Context, ms: Long = 10_000L) {
        if (hit == null) { clear(context); return }   // the unknown card goes on answer
        collapseTask?.let { main.removeCallbacks(it) }
        val app = context.applicationContext
        collapseTask = Runnable { if (view != null && !dismissed) render(app, Mode.CHIP) }
            .also { main.postDelayed(it, ms) }
    }

    /** The call is over. Everything goes, and the next call starts clean. */
    fun clear(context: Context) {
        collapseTask?.let { main.removeCallbacks(it) }
        missedTask?.let { main.removeCallbacks(it) }
        collapseTask = null; missedTask = null
        removeView(context.applicationContext)
        hit = null; number = null; dismissed = false
    }

    private fun dismiss(context: Context) {
        dismissed = true            // stays gone for the rest of this call
        missedTask?.let { main.removeCallbacks(it) }
        removeView(context)
    }

    private fun removeView(context: Context) {
        val v = view ?: return
        view = null
        runCatching { (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager).removeView(v) }
    }

    /** The card or chip as a plain view, for the screenshot test. No window. */
    internal fun preview(
        context: Context, lead: LeadRing.Hit?, expanded: Boolean,
        missed: Boolean = false, phone: String? = null,
    ): View {
        hit = lead; number = phone
        val (w, maxH) = bounds(context)
        return when {
            missed -> buildCard(context, w, missedCap(context), missed = true)
            expanded -> buildCard(context, w, maxH, missed = false)
            else -> buildChip(context)
        }
    }

    // ------------------------------------------------------------------ draw

    /** Card width (12dp gutters, 400dp max) and the 35%-of-screen height cap. */
    private fun bounds(context: Context): Pair<Int, Int> {
        val dm = context.resources.displayMetrics
        val w = min(dm.widthPixels - dp(context, 24), dp(context, 400))
        val maxH = min(dp(context, 320), (dm.heightPixels * 0.35f).toInt())
        return w to maxH
    }

    /** After a missed call there are no Answer/End buttons to protect: more room. */
    private fun missedCap(context: Context) = (context.resources.displayMetrics.heightPixels * 0.6f).toInt()

    private fun render(context: Context, mode: Mode) {
        runCatching {
            removeView(context)
            val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val (cardW, maxH) = bounds(context)
            val v = when (mode) {
                Mode.CARD -> buildCard(context, cardW, maxH, missed = false)
                Mode.MISSED -> buildCard(context, cardW, missedCap(context), missed = true)
                Mode.CHIP -> buildChip(context)
            }
            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
            val lp = WindowManager.LayoutParams(
                if (mode == Mode.CHIP) WindowManager.LayoutParams.WRAP_CONTENT else cardW,
                WindowManager.LayoutParams.WRAP_CONTENT,
                type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                y = statusBar(context) + dp(context, 8)
            }
            wm.addView(v, lp)
            view = v
        }.onFailure { view = null }
    }

    private fun buildCard(context: Context, width: Int, maxH: Int, missed: Boolean): View {
        val h = hit
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = round(context, bg, 16)
            setPadding(dp(context, 16), dp(context, 6), dp(context, 8), dp(context, 14))
        }
        // Drag handle: says "swipe me away" without a word.
        col.addView(View(context).apply { background = round(context, faint, 2) },
            LinearLayout.LayoutParams(dp(context, 36), dp(context, 4)).apply {
                gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = dp(context, 2)
            })

        // Title row: name (or "Not in your CRM") and a 44dp close slot.
        val head = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = when {
            h == null -> "Not in your CRM"
            missed -> "Missed call from ${h.name}"
            else -> h.name
        }
        head.addView(text(context, title, 22f, ink, bold = true, lines = 2),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        head.addView(text(context, "✕", 17f, sub).apply {
            gravity = Gravity.CENTER
            contentDescription = "Close lead card"
            setOnClickListener { dismiss(context) }
        }, LinearLayout.LayoutParams(dp(context, 44), dp(context, 44)))
        col.addView(head)

        val body = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, dp(context, 8), 0)
        }
        col.addView(body)

        if (h == null) {
            body.addView(text(context, "No saved lead found for this number.", 15f, ink))
            divider(context, body)
            number?.let { body.addView(row(context, R.drawable.ic_card_call, "Number", it)) }
            body.addView(row(context, R.drawable.ic_card_event, "After the call", "Save as lead from Calls"))
            fitHeight(col, body, width, maxH)
            swipeAndTap(context, col, onTap = null)
            return col
        }
        if (h.multi) {
            body.addView(text(context, "Two leads have this number. Check which one after the call.", 15f, sub))
            fitHeight(col, body, width, maxH)
            swipeAndTap(context, col, onTap = null)
            return col
        }

        // Tags as quiet pills: graphite fill, colour only on the dot.
        val tags = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        if (h.dnc) tags.addView(tagPill(context, "Do Not Call", red))
        else {
            tags.addView(tagPill(context, stageLabel(h.stage), blue))
            tempColor(h.temperature)?.let { c ->
                tags.addView(tagPill(context, h.temperature!!.replaceFirstChar { it.uppercase() }, c))
            }
        }
        body.addView(tags, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply { topMargin = dp(context, 6) })

        val money = listOfNotNull(
            h.budget?.let { b -> "₹" + b.replace('_', ' ').trim().trimStart('₹').trim() },
            h.project,
        ).joinToString(" · ")
        if (money.isNotBlank()) body.addView(text(context, money, 17f, ink, lines = 1).apply {
            setPadding(0, dp(context, 10), 0, 0)
        })
        divider(context, body)

        // Details, highest priority first. Anything that does not fit under
        // the 35% cap is dropped from the bottom up.
        val rows = ArrayList<View>()
        if (h.dnc) {
            rows += row(context, R.drawable.ic_card_warning, "Warning", "Do not make follow-up calls.", iconTint = red)
        }
        if (h.lastCallAt != null || h.summary != null) {
            rows += row(context, R.drawable.ic_card_call, "Last call",
                h.lastCallAt?.let { dayLabel(it) } ?: "Not yet",
                second = h.summary?.let { "AI summary: $it" })
        }
        if (h.dnc) {
            rows += row(context, R.drawable.ic_card_event, "Next step", "Do not call")
        } else {
            h.promise?.let { rows += row(context, R.drawable.ic_card_note, "Promised", it) }
            h.nextAt?.let { at ->
                rows += row(context, R.drawable.ic_card_event, "Next step",
                    "Call back ${whenLabel(at).replaceFirstChar { it.lowercase() }}", late = isPast(at))
            }
            if (!missed) h.visitAt?.let { rows += row(context, R.drawable.ic_card_place, "Site visit", whenLabel(it, weekday = true)) }
        }
        rows.forEach { r ->
            r.tag = OPTIONAL
            body.addView(r, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(context, 8) })
        }

        if (missed) {
            // Call back sits below the rows and is never dropped by the cap.
            val actions = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(context, 14), 0, 0)
            }
            if (!h.dnc) {
                actions.addView(text(context, "Call back", 17f, 0xFFFFFFFF.toInt(), bold = true).apply {
                    gravity = Gravity.CENTER
                    background = round(context, blue, 12)
                    setOnClickListener { callBack(context, number) }
                }, LinearLayout.LayoutParams(0, dp(context, 48), 1f))
            }
            actions.addView(text(context, "Dismiss", 17f, blue, bold = true).apply {
                gravity = Gravity.CENTER
                setOnClickListener { dismiss(context) }
            }, LinearLayout.LayoutParams(0, dp(context, 48), if (h.dnc) 1f else 0.8f))
            col.addView(actions)
        }

        fitHeight(col, body, width, maxH)
        swipeAndTap(context, col, onTap = if (missed) null else ({ render(context, Mode.CHIP) }))
        return col
    }

    private fun buildChip(context: Context): View {
        val h = hit
        val late = h?.nextAt != null && isPast(h.nextAt)
        val label = when {
            h == null -> "Not in your CRM"
            h.multi -> "Multiple matching leads"
            h.dnc -> "Do Not Call · ${first(h.name)}"
            late -> "${first(h.name)} · Callback late"
            h.promise != null -> "${first(h.name)} · ${h.promise}"
            else -> h.name
        }
        val s = SpannableStringBuilder()
        if (h?.dnc == true || late) dot(s, red)
        s.append(label)
        val chip = text(context, s, 15f, ink, lines = 1).apply {
            maxWidth = dp(context, 320)
            gravity = Gravity.CENTER_VERTICAL
            minHeight = dp(context, 48)
            setPadding(dp(context, 16), 0, dp(context, 16), 0)
            background = round(context, bg, 24)
        }
        // The unknown chip has nothing more to show; a lead chip opens back up.
        swipeAndTap(context, chip, onTap = if (h == null) null else ({ render(context, Mode.CARD) }))
        return chip
    }

    /** Ring the lead back from the missed card, through the same CALL path as the notification. */
    private fun callBack(context: Context, phone: String?) {
        val p = phone ?: return
        dismiss(context)
        noteOutgoing(p)
        val canCall = ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) ==
            PackageManager.PERMISSION_GRANTED
        runCatching {
            context.startActivity(
                Intent(if (canCall) Intent.ACTION_CALL else Intent.ACTION_DIAL, Uri.parse("tel:$p"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    /** Drop optional rows from the bottom until the card fits under the cap. */
    private fun fitHeight(col: LinearLayout, body: LinearLayout, width: Int, maxH: Int) {
        val wSpec = View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY)
        val hSpec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        col.measure(wSpec, hSpec)
        var i = body.childCount - 1
        while (col.measuredHeight > maxH && i >= 0) {
            val c = body.getChildAt(i)
            if (c.tag == OPTIONAL && c.visibility == View.VISIBLE) {
                c.visibility = View.GONE
                col.measure(wSpec, hSpec)
            }
            i--
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun swipeAndTap(context: Context, v: View, onTap: (() -> Unit)?) {
        var x0 = 0f; var y0 = 0f
        val slop = dp(context, 12)
        v.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { x0 = e.rawX; y0 = e.rawY; true }
                MotionEvent.ACTION_UP -> {
                    val dx = e.rawX - x0; val dy = e.rawY - y0
                    when {
                        abs(dx) > dp(context, 60) || dy < -dp(context, 40) -> dismiss(context)
                        abs(dx) < slop && abs(dy) < slop -> onTap?.invoke()
                    }
                    true
                }
                else -> true
            }
        }
    }

    // ------------------------------------------------------------- pieces

    private val OPTIONAL = Any()

    /** Icon, "Label: value", optional second line in grey. */
    private fun row(
        context: Context, icon: Int, label: String, value: String,
        second: String? = null, late: Boolean = false, iconTint: Int = blue,
    ): View {
        val r = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        r.addView(ImageView(context).apply {
            setImageResource(icon)
            setColorFilter(iconTint)
        }, LinearLayout.LayoutParams(dp(context, 22), dp(context, 22)).apply {
            rightMargin = dp(context, 14); topMargin = dp(context, 1)
        })
        val t = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val s = SpannableStringBuilder()
        s.append("$label: ")
        s.setSpan(StyleSpan(Typeface.BOLD), 0, s.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        s.append(value)
        if (late) { s.append("  "); dot(s, red); s.append("Late") }
        t.addView(text(context, s, 15f, ink, lines = 2))
        // The second line (AI summary) is one quiet line at AppType.meta, 12/16sp:
        // the card is read in a glance while the phone rings, not studied.
        second?.let {
            t.addView(text(context, it, 12f, sub, lines = 1).apply {
                setLineSpacing(0f, 16f / 12f)
                setPadding(0, dp(context, 3), 0, 0)
            })
        }
        r.addView(t, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        return r
    }

    private fun tagPill(context: Context, label: String, dotColor: Int): View {
        val s = SpannableStringBuilder()
        dot(s, dotColor)
        s.append(label)
        return text(context, s, 14f, ink, lines = 1).apply {
            background = round(context, pill, 14)
            setPadding(dp(context, 12), dp(context, 5), dp(context, 12), dp(context, 5))
        }.also {
            it.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { rightMargin = dp(context, 8) }
        }
    }

    private fun divider(context: Context, parent: LinearLayout) {
        parent.addView(View(context).apply { setBackgroundColor(hair) },
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1).apply {
                topMargin = dp(context, 10); bottomMargin = dp(context, 2)
            })
    }

    private fun dot(s: SpannableStringBuilder, color: Int) {
        val start = s.length
        s.append("● ")
        s.setSpan(ForegroundColorSpan(color), start, start + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        s.setSpan(android.text.style.RelativeSizeSpan(0.85f), start, start + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    private fun text(
        context: Context, value: CharSequence, sp: Float, color: Int,
        bold: Boolean = false, lines: Int = 0,
    ) = TextView(context).apply {
        text = value
        setTextColor(color)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        if (bold) typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        if (lines > 0) { maxLines = lines; ellipsize = TextUtils.TruncateAt.END }
        includeFontPadding = false
    }

    private fun round(context: Context, color: Int, radiusDp: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(context, radiusDp).toFloat()
    }

    private fun dp(context: Context, v: Int) = (v * context.resources.displayMetrics.density).toInt()

    @SuppressLint("InternalInsetResource", "DiscouragedApi")
    private fun statusBar(context: Context): Int {
        val id = context.resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) context.resources.getDimensionPixelSize(id) else dp(context, 24)
    }

    private fun first(name: String) = name.trim().substringBefore(' ').take(14)

    private fun stageLabel(stage: String?): String = when (stage?.lowercase()) {
        null, "" -> "Lead"
        "site_visit" -> "Site visit"
        "token_paid" -> "Token paid"
        "won" -> "Booked"
        "dnc" -> "Do Not Call"
        else -> stage.replace('_', ' ').replaceFirstChar { it.uppercase() }
    }

    private fun tempColor(t: String?): Int? = when (t?.lowercase()) {
        "hot" -> red
        "warm" -> amber
        "cold" -> grey
        else -> null
    }

    // ------------------------------------------------------------- time

    private val zone: ZoneId get() = ZoneId.systemDefault()

    private fun instant(iso: String): Instant? = runCatching { OffsetDateTime.parse(iso).toInstant() }
        .recoverCatching { Instant.parse(iso) }.getOrNull()

    private fun isPast(iso: String) = instant(iso)?.isBefore(Instant.now()) == true

    /** "Today", "Yesterday", "12 Dec". */
    private fun dayLabel(iso: String): String {
        val d = instant(iso)?.atZone(zone)?.toLocalDate() ?: return "Earlier"
        val today = LocalDate.now(zone)
        return when (d) {
            today -> "Today"
            today.minusDays(1) -> "Yesterday"
            else -> d.format(DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH))
        }
    }

    /** "Today, 11 AM", "Tomorrow, 4:30 PM", "15 Dec, 4 PM" (or "Sun, 15 Dec · 4 PM"). */
    private fun whenLabel(iso: String, weekday: Boolean = false): String {
        val z = instant(iso)?.atZone(zone) ?: return "Booked"
        val today = LocalDate.now(zone)
        val near = when (z.toLocalDate()) {
            today -> "Today"
            today.plusDays(1) -> "Tomorrow"
            today.minusDays(1) -> "Yesterday"
            else -> null
        }
        val time = (if (z.minute == 0) z.format(DateTimeFormatter.ofPattern("h a", Locale.ENGLISH))
        else z.format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH))).uppercase()
        return when {
            near != null -> "$near, $time"
            weekday -> z.format(DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH)) + " · " + time
            else -> z.format(DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)) + ", " + time
        }
    }
}
