package com.salesautocall.app.notify

import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.ui.graphics.toArgb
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
 * A known lead rings (or the rep dials one from the app): a small dark card at
 * the top of the screen with the name, stage, budget, the last call in one
 * line, what was promised, the next callback and the site visit. Ten seconds
 * after the call is answered it folds to one chip, so it never sits on top of
 * a conversation. The call ends: it is gone, at once.
 *
 * WHY THIS IS SAFE WHERE THE OLD OVERLAY WAS NOT. The old one (CallOverlay,
 * now a no-op) drew a whole in-call screen over the dialer and it lagged. This
 * is one small window of plain Android views, no Compose, no animation, no
 * network: it reads the on-device LeadRing map and is drawn in one pass.
 * - It never covers the native Answer and End buttons: it sits under the
 *   status bar and is capped at 35% of the screen (248dp at most). Rows that do
 *   not fit are dropped from the bottom, lowest priority first.
 * - It takes no focus and lets every touch outside itself fall through to the
 *   dialer (FLAG_NOT_FOCUSABLE + FLAG_NOT_TOUCH_MODAL).
 * - It never shows on a locked phone: anyone holding the phone would read the
 *   buyer's budget. The lock screen gets the private notification instead.
 * - No "Display over other apps" permission, or the rep switched it off in
 *   Settings: nothing is drawn and the notification does the job.
 *
 * Spec: docs/design/astra-lead-card.md (Astra, 13 Dec 2026).
 */
object LeadCallCard {

    private val main = Handler(Looper.getMainLooper())
    private var view: View? = null
    private var hit: LeadRing.Hit? = null
    private var unknownNumber: String? = null
    private var dismissed = false
    private var collapseTask: Runnable? = null

    @Volatile private var outgoing: Pair<String, Long>? = null

    // ---- colours: the phone's own dark call surface (AppColors.Call) ----
    private val bg get() = AppColors.Call.BgElevated.toArgb()
    private val ink get() = AppColors.Call.TextPrimary.toArgb()
    private val sub get() = AppColors.Call.TextSecondary.toArgb()
    private val hair get() = AppColors.Call.Hairline.toArgb()
    private val red get() = AppColors.Call.End.toArgb()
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
        hit = lead; unknownNumber = null
        render(context.applicationContext, expanded = true)
    }

    /** A number the CRM does not have. Only a chip, and only while it rings. */
    fun showUnknown(context: Context, number: String?) {
        if (dismissed || view != null) return
        hit = null; unknownNumber = number
        render(context.applicationContext, expanded = false)
    }

    /** The call was answered (or an outgoing one started). Fold in [ms]. */
    fun collapseLater(context: Context, ms: Long = 10_000L) {
        if (hit == null) { clear(context); return }   // the unknown chip goes on answer
        collapseTask?.let { main.removeCallbacks(it) }
        val app = context.applicationContext
        collapseTask = Runnable { if (view != null && !dismissed) render(app, expanded = false) }
            .also { main.postDelayed(it, ms) }
    }

    /** The call is over. Everything goes, and the next call starts clean. */
    fun clear(context: Context) {
        collapseTask?.let { main.removeCallbacks(it) }
        collapseTask = null
        removeView(context.applicationContext)
        hit = null; unknownNumber = null; dismissed = false
    }

    private fun dismiss(context: Context) {
        dismissed = true            // stays gone for the rest of this call
        removeView(context)
    }

    private fun removeView(context: Context) {
        val v = view ?: return
        view = null
        runCatching { (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager).removeView(v) }
    }

    /** The card or chip as a plain view, for the screenshot test. No window. */
    internal fun preview(context: Context, lead: LeadRing.Hit?, expanded: Boolean): View {
        hit = lead; unknownNumber = null
        val dm = context.resources.displayMetrics
        val w = min(dm.widthPixels - dp(context, 24), dp(context, 400))
        val maxH = min(dp(context, 248), (dm.heightPixels * 0.35f).toInt())
        return if (expanded) buildCard(context, w, maxH) else buildChip(context)
    }

    // ------------------------------------------------------------------ draw

    private fun render(context: Context, expanded: Boolean) {
        runCatching {
            removeView(context)
            val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val dm = context.resources.displayMetrics
            val screenW = dm.widthPixels
            val cardW = min(screenW - dp(context, 24), dp(context, 400))
            val maxH = min(dp(context, 248), (dm.heightPixels * 0.35f).toInt())

            val v = if (expanded) buildCard(context, cardW, maxH) else buildChip(context)
            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
            val lp = WindowManager.LayoutParams(
                if (expanded) cardW else WindowManager.LayoutParams.WRAP_CONTENT,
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

    private fun buildCard(context: Context, width: Int, maxH: Int): View {
        val h = hit
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = round(context, bg, 16)
            setPadding(dp(context, 12), dp(context, 8), dp(context, 4), dp(context, 12))
        }
        // Header: name + tags on the left, a 48dp close slot on the right.
        val head = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val idCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(context, 4), 0, 0)
        }
        idCol.addView(text(context, h?.name ?: "Not in your CRM", 17f, ink, bold = true, lines = 1))
        if (h != null && !h.multi) {
            val tags = SpannableStringBuilder()
            if (h.dnc) {
                dot(tags, red); tags.append("Do Not Call")
            } else {
                tags.append(stageLabel(h.stage))
                tempColor(h.temperature)?.let { c ->
                    tags.append("   "); dot(tags, c)
                    tags.append(h.temperature!!.replaceFirstChar { it.uppercase() })
                }
            }
            idCol.addView(text(context, tags, 12f, sub, lines = 1).apply { setPadding(0, dp(context, 2), 0, 0) })
        }
        head.addView(idCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        head.addView(text(context, "✕", 18f, sub).apply {
            gravity = Gravity.CENTER
            contentDescription = "Close lead card"
            setOnClickListener { dismiss(context) }
        }, LinearLayout.LayoutParams(dp(context, 48), dp(context, 48)))
        col.addView(head)

        val body = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, dp(context, 8), 0)
        }
        when {
            h == null -> body.addView(text(context, "After the call, add them as a lead from Calls.", 12f, sub))
            h.multi -> body.addView(text(context, "Two leads have this number. Check which one after the call.", 12f, sub))
            else -> {
                if (h.dnc) {
                    body.addView(text(context, "Do not make follow-up calls.", 15f, ink).apply {
                        setPadding(0, dp(context, 6), 0, 0)
                    })
                }
                val money = listOfNotNull(
                    h.budget?.let { b -> "₹ " + b.replace('_', ' ').trim().trimStart('₹').trim() },
                    h.project,
                ).joinToString(" · ")
                if (money.isNotBlank()) body.addView(text(context, money, 15f, ink, lines = 1).apply {
                    setPadding(0, dp(context, 6), 0, 0)
                })
                // Details, highest priority first. Anything that does not fit
                // under the 35% cap is dropped from the bottom up.
                val rows = ArrayList<View>()
                if (h.lastCallAt != null || h.summary != null) {
                    rows += labelled(context, "Last call", h.lastCallAt?.let { dayLabel(it) } ?: "Not yet")
                    h.summary?.let { rows += text(context, it, 12f, ink, lines = 2) }
                }
                if (!h.dnc) {
                    h.promise?.let { rows += labelled(context, "Promised", it) }
                    h.nextAt?.let { at ->
                        val late = isPast(at)
                        rows += labelled(context, "Callback", whenLabel(at), late = late)
                    }
                    h.visitAt?.let { rows += labelled(context, "Site visit", whenLabel(it)) }
                }
                if (rows.isNotEmpty()) {
                    body.addView(View(context).apply { setBackgroundColor(hair) },
                        LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1).apply {
                            topMargin = dp(context, 8); bottomMargin = dp(context, 4)
                        })
                    rows.forEach { r ->
                        r.tag = OPTIONAL
                        body.addView(r, LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT,
                        ).apply { topMargin = dp(context, 4) })
                    }
                }
            }
        }
        col.addView(body)
        fitHeight(col, body, width, maxH)
        swipeAndTap(context, col, onTap = { render(context, expanded = false) })
        return col
    }

    private fun buildChip(context: Context): View {
        val h = hit
        val label = when {
            h == null -> "Not in your CRM"
            h.multi -> "Multiple matching leads"
            h.dnc -> "Do Not Call · ${first(h.name)}"
            h.nextAt != null && isPast(h.nextAt) -> "${first(h.name)} · Callback late"
            h.promise != null -> "${first(h.name)} · ${h.promise}"
            else -> h.name
        }
        val s = SpannableStringBuilder()
        if (h?.dnc == true || (h?.nextAt != null && isPast(h.nextAt))) dot(s, red)
        s.append(label)
        val chip = text(context, s, 15f, ink, lines = 1).apply {
            maxWidth = dp(context, 320)
            gravity = Gravity.CENTER_VERTICAL
            minHeight = dp(context, 48)
            setPadding(dp(context, 16), 0, dp(context, 16), 0)
            background = round(context, bg, 24)
        }
        // The unknown chip has nothing more to show; a lead chip opens back up.
        swipeAndTap(context, chip, onTap = if (h == null) null else ({ render(context, expanded = true) }))
        return chip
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

    private fun labelled(context: Context, label: String, value: String, late: Boolean = false): TextView {
        val s = SpannableStringBuilder()
        val start = s.length
        s.append("$label: ")
        s.setSpan(ForegroundColorSpan(sub), start, s.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        s.append(value)
        if (late) { s.append("  "); dot(s, red); s.append("Late") }
        return text(context, s, 12f, ink, lines = 1)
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

    /** "Today, 11 AM", "Tomorrow, 4:30 PM", "15 Dec, 4 PM". */
    private fun whenLabel(iso: String): String {
        val z = instant(iso)?.atZone(zone) ?: return "Booked"
        val today = LocalDate.now(zone)
        val day = when (z.toLocalDate()) {
            today -> "Today"
            today.plusDays(1) -> "Tomorrow"
            today.minusDays(1) -> "Yesterday"
            else -> z.format(DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH))
        }
        val time = if (z.minute == 0) z.format(DateTimeFormatter.ofPattern("h a", Locale.ENGLISH))
        else z.format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH))
        return "$day, ${time.uppercase()}"
    }
}
