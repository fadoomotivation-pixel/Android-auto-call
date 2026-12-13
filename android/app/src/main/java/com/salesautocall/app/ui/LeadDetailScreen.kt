package com.salesautocall.app.ui

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Info
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.salesautocall.app.data.CallLog
import com.salesautocall.app.data.Contact
import com.salesautocall.app.data.LeadStage
import com.salesautocall.app.data.Repository
import com.salesautocall.app.data.Wada
import com.salesautocall.app.ui.design.softCard
import com.salesautocall.app.ui.design.gradientCard
import com.salesautocall.app.ui.design.AppColors
import com.salesautocall.app.ui.design.AppType
import com.salesautocall.app.ui.design.Radii
import com.salesautocall.app.ui.design.Space
import com.salesautocall.app.ui.design.StatusTag
import com.salesautocall.app.ui.design.StatusTone
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import com.salesautocall.app.ui.design.*

// ---- Palette: paper & ink, ONE jade accent — same language as the Leads page.
// The old rainbow constants keep their names but now resolve to ink/jade (with
// muted terracotta/amber reserved for genuine heat & warnings), so every
// call-site collapses to the calm palette without structural edits.
private val ScreenBg = AppColors.Canvas
private val CardBg = AppColors.Surface
private val Ink = AppColors.TextPrimary
private val SubInk = AppColors.TextSecondary
private val Hair = AppColors.Border
private val JadeL = AppColors.Indigo
// GreenL, IndigoL and PurpleL were all aliases of JadeL — one colour wearing
// three names. That collapsed the funnel: a COMPLETED step and the CURRENT step
// were painted identically, so the one thing the pipeline exists to show — where
// this lead has got to — could only be read from the tick glyph, not the colour.
//
// Done is now Positive and current is Indigo, which is the same green/indigo
// pairing Analytics uses for Done vs In progress. Two states, two colours.
private val GreenL = AppColors.Positive   // a step that is behind us
private val IndigoL = JadeL               // primary accent
private val PurpleL = JadeL               // the step we are on NOW
private val BlueL = JadeL           // call actions = jade
private val AmberL = AppColors.Warning   // muted amber: warnings + "warm"
private val RedL = AppColors.Danger     // muted terracotta: overdue, "hot", destructive
private val ColdL = AppColors.Slate    // quiet warm slate: "cold" temperature
private val WhatsGreen = Color(0xFF25D366) // brand — recognisable, kept

private val SETTABLE = listOf(
    "interested" to "Interested", "site_visit" to "Site Visit", "negotiation" to "Negotiation",
    "token_paid" to "Token Paid", "booked" to "Booked / Won", "callback" to "Callback",
    "not_interested" to "Not interested", "lost" to "Lost", "dnc" to "Do Not Call",
)
private val TEMPS = listOf("hot" to "Hot", "warm" to "Warm", "cold" to "Cold")

/** The real-estate journey, top to bottom. First two steps are milestones the
 *  system stamps itself; from "Interested" onward the rep moves the lead. */
private data class FunnelStep(val key: String, val label: String, val settable: Boolean)

/**
 * The journey drawn on the lead page.
 *
 * `key` IS the canonical stage code, so a lead's position is `contact.stage`
 * matched directly — no status sets. This list used to repeat the whole
 * disposition-to-stage mapping, making it the fifth copy in the codebase and
 * the one most likely to drift, because it also carried the drawing order.
 * Labels shown to a rep still live here; membership does not.
 */
private val FUNNEL = listOf(
    FunnelStep("new", "New enquiry", false),
    FunnelStep("contacted", "Contacted", false),
    FunnelStep("interested", "Interested", true),
    FunnelStep("site_visit", "Site Visit", true),
    FunnelStep("negotiation", "Negotiation", true),
    FunnelStep("token_paid", "Token Paid", true),
    FunnelStep("won", "Booked", true),
)

/**
 * Last-resort short words for the compact funnel.
 *
 * The real ones are `lead_stages.short_label`, set by the admin and shared with
 * the dashboard. These only render in the seconds before that table has loaded,
 * or if a tenant left a short label blank — never as a competing taxonomy.
 */
private val FALLBACK_SHORT = mapOf(
    "new" to "New", "contacted" to "Contacted", "interested" to "Interested",
    "site_visit" to "Visit", "negotiation" to "Nego", "token_paid" to "Token",
    "won" to "Booked",
)

/** Ways a lead leaves the funnel (or loops back for another call). */
private val EXITS = listOf(
    "callback" to "Callback", "not_interested" to "Not interested",
    "lost" to "Lost", "dnc" to "Do Not Call",
)

private val QUICK_NOTES = listOf(
    "Didn't pick up", "Call back later", "Site visit fixed", "Budget too low",
    "Needs a loan", "Will discuss with family", "Liked the location", "Found price high",
    "Ready to book", "Not interested right now", "Sent details on WhatsApp", "Do not call again",
)

// Order matters for speed, not just correctness: the API's "+00:00" makes
// Instant.parse throw, and a thrown exception per timestamp is expensive. The
// shape we actually receive is tried first; the others stay as fallbacks.
private fun isoMs(iso: String?): Long? = iso?.let {
    runCatching { java.time.OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull()
        ?: runCatching { java.time.Instant.parse(it).toEpochMilli() }.getOrNull()
        ?: runCatching {
            java.time.LocalDateTime.parse(it).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        }.getOrNull()
}

/** Same calendar day as right now, in the phone's own zone. */
private fun isSameDayAsNow(ms: Long): Boolean {
    val zone = java.time.ZoneId.systemDefault()
    return java.time.Instant.ofEpochMilli(ms).atZone(zone).toLocalDate() == java.time.LocalDate.now(zone)
}

private fun fmtWhen(ms: Long): String {
    val zone = java.time.ZoneId.systemDefault()
    val d = java.time.Instant.ofEpochMilli(ms).atZone(zone)
    val today = java.time.LocalDate.now(zone)
    val day = when (d.toLocalDate()) {
        today -> "Today"
        today.plusDays(1) -> "Tomorrow"
        today.minusDays(1) -> "Yesterday"
        else -> "${d.dayOfMonth} ${d.month.name.take(3).lowercase().replaceFirstChar { c -> c.uppercase() }}"
    }
    val h12 = ((d.hour + 11) % 12) + 1
    return "$day, $h12:${"%02d".format(d.minute)} ${if (d.hour < 12) "AM" else "PM"}"
}

/**
 * Label for a canonical STAGE code. lead_stages WINS.
 *
 * FUNNEL carries a hardcoded label per step ("Booked 🏆", "Site Visit"), and
 * lead_stages carries the real one the admin configured. When those disagreed
 * the phone quietly showed its own wording while the dashboard showed the
 * admin's — the exact drift the stage table exists to prevent. Rename a stage
 * on the web and the handset follows it now.
 *
 * FUNNEL keeps the drawing ORDER and which steps a rep may set, because those
 * are product rules the table does not express. Only the words come from data.
 */
private fun stageLabel(stages: List<LeadStage>, stage: String): String =
    stages.firstOrNull { it.code == stage }?.label?.takeIf { it.isNotBlank() }
        ?: FUNNEL.firstOrNull { it.key == stage }?.label?.removeSuffix(" 🏆")
        ?: SETTABLE.firstOrNull { it.first == stage }?.second
        ?: stage.replaceFirstChar { it.uppercase() }

/** Full-screen 360° view of one lead — the premium, card-based cockpit. */
@Composable
fun LeadDetailScreen(vm: MainViewModel) {
    val app by vm.state.collectAsState()
    // The lead can vanish from the list (reassigned, list refreshed). Closing
    // is a state write, so it runs as an effect, never mid-composition.
    val contact = app.leads.find { it.id == app.leadDetailId }
    if (contact == null) {
        LaunchedEffect(app.leadDetailId) { vm.closeLeadDetail() }
        return
    }
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    BackHandler { vm.closeLeadDetail() }
    // The coach's playbook lines (read-only; throttled inside).
    LaunchedEffect(Unit) { vm.loadCoachFeed() }
    LaunchedEffect(Unit) { vm.loadFollowUps() }

    var note by remember(contact.id) { mutableStateOf(contact.notes ?: "") }
    var token by remember(contact.id) {
        mutableStateOf(contact.tokenAmount?.let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() } ?: "")
    }
    var scheduleOpen by remember { mutableStateOf(false) }
    var visitOpen by remember { mutableStateOf(false) }
    var confirmMoveKey by remember { mutableStateOf<String?>(null) }
    var confirmClearVisit by remember { mutableStateOf(false) }
    var moreOpen by remember { mutableStateOf(false) }
    var handOverOpen by remember { mutableStateOf(false) }
    var editIdentityOpen by remember { mutableStateOf(false) }
    // The outcome strip asked "when next?". A reminder opened from the
    // banner must not jump her to another lead.
    var advanceWhenBooked by remember { mutableStateOf(false) }
    var funnelExpanded by remember { mutableStateOf(false) }
    var journeyExpanded by remember { mutableStateOf(false) }

    val followUp = app.followUpList.firstOrNull {
        (it.contactId != null && it.contactId == contact.id) || it.phone == contact.phone
    }

    // The call the rep is being asked about, in their own words. Only today's:
    // "Talked 3m 20s" next to a call from last Tuesday would be answering a
    // different question. Under 30 seconds is a ring-out, not a conversation —
    // the same line the lead cards draw, and the same threshold.
    val lastCallLineToday = remember(app.leadDetailCalls) {
        val c = app.leadDetailCalls.firstOrNull()
        val ms = isoMs(c?.startedAt)
        if (c == null || ms == null || !isSameDayAsNow(ms)) null
        else {
            val s = c.durationSeconds
            val len = if (s >= 60) "${s / 60}m ${s % 60}s" else "${s}s"
            if (s >= 30) "Talked $len · ${fmtWhen(ms)}" else "No talk ($len) · ${fmtWhen(ms)}"
        }
    }

    // "Last talk" for the hero: the latest call that was a real conversation
    // (30s+, the same line the lead cards draw). A failed read says so; it is
    // never shown as "never called".
    // (value, warn, how long). The length goes on the label line, "Last talk
    // · 1m 0s", so the value is one line: "1m 0s · Today, 11:23 AM" broke over
    // three lines and left an empty strip under Budget beside it.
    val lastTalk: Triple<String, Boolean, String?> = remember(app.leadDetailCalls, app.leadDetailLoading, app.leadDetailCallsFailed) {
        val calls = app.leadDetailCalls
        when {
            app.leadDetailLoading -> Triple("Loading…", false, null)
            app.leadDetailCallsFailed -> Triple("Could not load calls", true, null)
            calls.isEmpty() -> Triple("Never called", false, null)
            else -> {
                val talk = calls.firstOrNull { it.durationSeconds >= 30 }
                val ms = isoMs(talk?.startedAt)
                if (talk != null) {
                    val s = talk.durationSeconds
                    val len = if (s >= 60) "${s / 60}m ${s % 60}s" else "${s}s"
                    if (ms != null) Triple(fmtWhen(ms), false, len) else Triple(len, false, null)
                } else {
                    // The list is capped at 50, so a full list says "last 50".
                    val n = if (calls.size >= 50) "last ${calls.size}" else "${calls.size}"
                    Triple("No real talk yet · $n calls, all under 30s", true, null)
                }
            }
        }
    }

    // Voice-to-text for the "Add Note" shortcut in Quick Notes.
    val latestNote by rememberUpdatedState(note)
    val voiceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val spoken = result.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) note = if (latestNote.isBlank()) spoken else "$latestNote $spoken"
        }
    }
    fun startVoice() {
        val intent = android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
            putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "Speak your note…")
        }
        runCatching { voiceLauncher.launch(intent) }
            .onFailure { android.widget.Toast.makeText(context, "Voice typing not available on this phone", android.widget.Toast.LENGTH_SHORT).show() }
    }

    fun doCallNumber(number: String) {
        if (app.callerdeskCalling) vm.cloudCall(number, contact.id, contact.campaignId) else vm.dialManual(number)
    }
    fun doCall() = doCallNumber(contact.phone)
    fun doWhats() {
        val id = contact.id
        val work = id?.let { app.workByLead[it] }
        val owed = work?.waitingSince != null ||
            (work?.promiseDueSince != null && !work.promiseText.isNullOrBlank())
        val ready = app.messageDraft?.takeIf {
            app.messageVerdict == "draft" && app.leadDetailId == id && it.isNotBlank()
        }
        when {
            // The draft is already on this lead. Open it. Don't write a second one.
            ready != null -> {
                vm.markDraftOpened()
                openWhatsAppLocal(context, contact.phone, ready)
            }
            // owed is only true when this lead has a work row, so id is present.
            owed -> vm.sendOwedWhatsApp(id!!, contact.phone)
            else -> openWhatsAppLocal(
                context, contact.phone,
                waTemplateLocal(contact.name, contact.companyName, app.profile?.fullName, app.company?.name, app.profile?.speaksAs),
            )
        }
    }
    fun copyNumber() {
        clipboard.setText(AnnotatedString(contact.phone))
        android.widget.Toast.makeText(context, "Number copied", android.widget.Toast.LENGTH_SHORT).show()
    }

    // Measured, not guessed. The outcome bar grows when it has a question to
    // ask and shrinks again after; a hardcoded bottom padding would either
    // leave a gap or hide the last card exactly when the strip is open.
    var bottomBarsPx by remember { mutableIntStateOf(0) }
    val bottomInset = with(LocalDensity.current) { bottomBarsPx.toDp() }

    Box(Modifier.fillMaxSize().background(ScreenBg)) {
        Refreshable(onRefresh = { vm.refreshLeadDetail(); vm.refreshVoiceNotes(); vm.loadFollowUps(force = true) }) {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    bottom = (if (bottomBarsPx == 0) 96.dp else bottomInset) + 12.dp,
                ),
                // iOS groups breathe: 16dp between cards, not 12.
                verticalArrangement = Arrangement.spacedBy(Space.l),
            ) {
                // ---- Top bar: back · title · quick call / whatsapp / more ----
                item {
                    Row(
                        Modifier.fillMaxWidth()
                            .background(ScreenBg)
                            .heightIn(min = 44.dp)
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // iOS back: a blue chevron and the word, not a Material arrow.
                        // The lead's name below is this page's large title.
                        Row(
                            Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(8.dp)).iosPress { vm.closeLeadDetail() }.padding(end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Back", tint = AppColors.Indigo, modifier = Modifier.size(28.dp))
                            Text("Leads", style = AppType.body, color = AppColors.Indigo)
                        }
                        Spacer(Modifier.weight(1f))
                        // ONE Call on this page. The title bar had a second Call
                        // and a second WhatsApp, the same two buttons the bar
                        // pinned at the bottom always shows. Two blue phones on
                        // one screen made the rep stop and choose. More stays:
                        // it holds the things that are not anywhere else.
                        // Coach in the bar, not a floating orb over the lead.
                        if (app.coachOn) com.salesautocall.app.ui.design.GlassBox {
                            Box(Modifier.size(44.dp).clip(CircleShape).iosPress { vm.openAskCoach() }, contentAlignment = Alignment.Center) {
                                SparkleGlyph(20.dp, tint = AppColors.TextPrimary)
                            }
                        }
                        com.salesautocall.app.ui.design.GlassIconButton(Icons.Default.MoreHoriz, "More") { moreOpen = true }
                        // An iOS action sheet, not Material's dropdown. Same six
                        // actions, same order. The three that close the lead are
                        // red, the way iOS marks a destructive choice.
                        if (moreOpen) {
                            IosActionSheet(
                                title = prettyName(contact.name) ?: contact.phone,
                                onDismiss = { moreOpen = false },
                                actions = listOf(
                                    SheetAction("Copy number") { copyNumber() },
                                    SheetAction("Set reminder") { scheduleOpen = true },
                                    // WHERE A REP ACTUALLY LOOKS FOR IT: the hand-over
                                    // also lives at the bottom of the Update sheet,
                                    // but this menu holds every other thing you DO
                                    // to a lead rather than type into it.
                                    SheetAction("Give to a teammate") { handOverOpen = true },
                                    SheetAction("Not interested", destructive = true) {
                                        contact.id?.let { vm.applyLead(it, "not_interested", null, null, null, null, null, null) }
                                    },
                                    SheetAction("Mark Lost", destructive = true) {
                                        contact.id?.let { vm.applyLead(it, "lost", null, null, null, null, null, null) }
                                    },
                                    SheetAction("Do Not Call", destructive = true) {
                                        contact.id?.let { vm.applyLead(it, "dnc", null, null, null, null, null, null) }
                                    },
                                ),
                            )
                        }
                    }
                }

                // ---- Hero ----
                item {
                    IdentityBlock(
                        contact,
                        stages = app.leadStages,
                        onCopy = { copyNumber() },
                        onNextTap = { scheduleOpen = true },
                        onEdit = { editIdentityOpen = true },
                        onCallAlt = { contact.altPhone?.let { doCallNumber(it) } },
                        lastTalk = lastTalk,
                        voiceRecording = app.voiceRecording,
                        voiceUploading = app.voiceUploading,
                        onVoiceStart = { vm.startVoiceNote() },
                        onVoiceSave = { vm.finishVoiceNote() },
                        onVoiceDiscard = { vm.cancelVoiceNote() },
                    )
                }

                // ---- Sales funnel ----
                item {
                    // "Show steps" sits on the header line, like "More" on the AI
                    // card below. Inside the card it had a row of its own with
                    // nothing on the left: an empty strip at the top of the card.
                    SectionCard(header = "Sales funnel", headerAction = {
                        Text(if (funnelExpanded) "Hide steps" else "Show steps", color = IndigoL,
                            style = AppType.metaStrong,
                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { funnelExpanded = !funnelExpanded }
                                .padding(horizontal = 6.dp, vertical = 4.dp))
                    }) {
                        FunnelNowLine(contact, app.leadStages)
                        Spacer(Modifier.height(14.dp))
                        HorizontalFunnel(contact, app.leadStages) { key ->
                            when (key) {
                                "site_visit" -> visitOpen = true
                                else -> {
                                    val idx = FUNNEL.indexOfFirst { it.key == contact.stage }
                                    val tapped = FUNNEL.indexOfFirst { it.key == key }
                                    if (tapped in 0 until idx) confirmMoveKey = key
                                    else contact.id?.let {
                                        vm.applyLead(it, key, null, null, null, null, null,
                                            if (key == "token_paid") token.ifBlank { null } else null)
                                    }
                                }
                            }
                        }
                        if (funnelExpanded) {
                            Spacer(Modifier.height(14.dp))
                            Box(Modifier.fillMaxWidth().height(1.dp).background(Hair))
                            Spacer(Modifier.height(6.dp))
                            FunnelStepper(
                                contact = contact,
                                stages = app.leadStages,
                                onSet = { key -> if (key == "site_visit") visitOpen = true else contact.id?.let {
                                    vm.applyLead(it, key, null, null, null, null, null,
                                        if (key == "token_paid") token.ifBlank { null } else null)
                                } },
                                onMoveBack = { key -> confirmMoveKey = key },
                                onEditVisit = { visitOpen = true },
                                onClearVisit = { confirmClearVisit = true },
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                        FunnelExits(contact.status, closeRow = false) { key ->
                            if (key == "callback") scheduleOpen = true
                            else contact.id?.let { vm.applyLead(it, key, null, null, null, null, null, null) }
                        }
                    }
                }

                // ---- Close this lead: right under the funnel, near the top ----
                // ---- AI recommendation: same block as the Next call card ----
                item {
                    val work = contact.id?.let { app.workByLead[it] }
                    val reco = buildAiReco(contact, work, contact.id?.let { app.memoryByLead[it] })
                    val first = (prettyName(contact.name) ?: contact.phone).trim().substringBefore(' ')
                    Box(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(12.dp)).background(Color.White)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        AiRecommendationBlock(
                            reco = reco, firstName = first,
                            busy = contact.id != null && contact.id == app.waDraftingId,
                            onCall = { vm.dialManual(contact.phone) },
                            onWhatsApp = { contact.id?.let { vm.sendOwedWhatsApp(it, contact.phone) } },
                        )
                    }
                }

                // ---- Next step, right under who they are ----
                //
                // "What do I do now" sat below the whole coaching card, a
                // scroll away. It is the first question after "who is this",
                // so it is the second thing on the page.
                item {
                    val visitMs = isoMs(contact.siteVisitAt)
                    val nowMs = System.currentTimeMillis()
                    val fuMs = followUp?.let { isoMs(it.dueAt) }
                    // Terminal is a STAGE question, and it now includes `invalid` — a bad
                    // number was previously treated as still-live work here.
                    val terminal = app.leadStages.firstOrNull { it.code == contact.stage }?.isTerminal ?: false
                    when {
                        followUp != null -> NextStepBanner(
                            color = if (fuMs != null && fuMs <= nowMs) RedL else IndigoL,
                            title = if (fuMs != null && fuMs <= nowMs) "Call back — DUE NOW" else "Next: call back",
                            detail = listOfNotNull(fuMs?.let { fmtWhen(it) }, followUp.note).joinToString(" · ").ifBlank { "Reminder set" },
                            cta = "Change", onCta = { scheduleOpen = true }, onDelete = { followUp.id?.let { vm.completeFollowUp(it) } },
                        )
                        visitMs != null && visitMs >= nowMs -> NextStepBanner(
                            color = PurpleL, title = "Next: site visit",
                            detail = listOfNotNull(fmtWhen(visitMs), contact.siteVisitProject?.takeIf { it.isNotBlank() }).joinToString(" · "),
                            cta = "Change", onCta = { visitOpen = true }, onDelete = { confirmClearVisit = true },
                        )
                        !terminal -> NextStepBanner(
                            color = AmberL, title = "No next step planned",
                            detail = "Set a reminder so this lead is never forgotten",
                            cta = "Set Reminder", onCta = { scheduleOpen = true }, onDelete = null,
                        )
                    }
                }

                item {
                    SectionCard(header = "Close this lead", footer = "Use only when the buyer is truly done. Notes and calls stay safe.") {
                        FunnelExits(contact.status, closeRow = true) { key ->
                            contact.id?.let { vm.applyLead(it, key, null, null, null, null, null, null) }
                        }
                    }
                }


                // THE QUAD OF ACTION TILES IS GONE, BECAUSE ALL FOUR NOW EXIST
                // TWICE ELSEWHERE.
                //
                // "Bohot jada chije faili hui h — smjh nahi aata kaha kya h."
                // This row was the clearest case of it. Call Now, WhatsApp and
                // More were already the three icons in the title bar directly
                // above, and Call and WhatsApp are also the two buttons in the
                // action bar pinned at the bottom — three routes to the same
                // dial on one screen. Set Reminder is the button on the "No
                // next step planned" card a few hundred pixels down, and a menu
                // item in More.
                //
                // Nothing is lost: `scheduleOpen` and `moreOpen` are still
                // driven from the title bar and that card. What goes is ~100dp
                // at the top of the page and the impression that four different
                // things are on offer when there are two.

                if (app.leadCoachLoading || app.leadCoach != null) {
                    item {
                        val coach = app.leadCoach
                        SectionCard(header = "How that call went") {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CoachOrb(size = 28.dp, active = coach == null, face = true)
                                Spacer(Modifier.width(8.dp))
                                Text("Coach", style = AppType.headline, color = AppColors.TextPrimary,
                                    modifier = Modifier.weight(1f))
                                coach?.rating?.let { r ->
                                    Text("$r/5",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold, color = IndigoL)
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            if (coach == null) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                                    Spacer(Modifier.width(10.dp))
                                    Text("Listening to your last call…",
                                        style = MaterialTheme.typography.bodySmall, color = SubInk)
                                }
                            } else {
                                coach.good?.takeIf { it.isNotBlank() }?.let {
                                    Text("$it", style = MaterialTheme.typography.bodyMedium)
                                }
                                coach.improve?.takeIf { it.isNotBlank() }?.let {
                                    Spacer(Modifier.height(6.dp))
                                    Text("$it", style = MaterialTheme.typography.bodyMedium)
                                }
                                if ((coach.rating ?: 0) >= 4 && coach.improve.isNullOrBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text("Great call. Keep going like this.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold, color = IndigoL)
                                }
                                // One exact line from the company playbook, matched to
                                // this lead's objection or the coach's "improve" note.
                                val reply = replyForCall(coach.improve, contact.id?.let { app.memoryByLead[it] }, app.coachPlaybook)
                                if (reply != null) {
                                    Spacer(Modifier.height(10.dp))
                                    SayThisNext(reply, null)
                                }
                            }
                        }
                    }
                }

                // ---- ONE AI on the lead — a single "AI Coach" card that covers
                // the whole call, before → during → after (RAG v12):
                //   🎯 Pitch    — the pre-call brief (RAG v4)
                //   🛡️ Objection — customer said no; get the exact counter (RAG v9)
                //   💬 Message   — a ready-to-send WhatsApp follow-up (RAG v12)
                // Merged so the rep never wonders which AI to use; collapsed by
                // default, one section open at a time. ----
                item {
                    val stored = storedCoach(
                        contact.id?.let { app.memoryByLead[it] },
                        contact.id?.let { app.workByLead[it] },
                        app.coachPicks,
                        contact.id,
                    )
                    AiCoachCard(
                        stored = stored,
                        brief = app.leadBrief,
                        briefLoading = app.leadBriefLoading,
                        onGenerate = { contact.id?.let { vm.loadLeadBrief(it) } },
                        answer = app.rebuttal,
                        rebuttalLoading = app.rebuttalLoading,
                        onAsk = { objection -> vm.getRebuttal(contact, objection) },
                        onClear = { vm.clearRebuttal() },
                        draft = app.messageDraft,
                        draftLoading = app.messageDraftLoading,
                        draftReason = app.messageDraftReason,
                        draftVerdict = app.messageVerdict,
                        draftSentCount = app.messageSentCount,
                        onDraft = { vm.draftMessage(contact) },
                        onSend = { msg ->
                            // Opened is written only when capture is live.
                            // Writing it while the watcher is down is how the
                            // learning job later marks the draft skipped — a
                            // send it never saw, called "she did not send it".
                            vm.markDraftOpened()
                            openWhatsAppLocal(context, contact.phone, msg)
                        },
                        onCallInstead = { doCall() },
                        onClearDraft = { vm.skipDraft() },
                        error = app.coachError,
                        draftSource = app.messageDraftSource,
                        sending = app.messageSending,
                        onApprove = { msg -> vm.approveDraft(contact.phone, msg) },
                    )
                }

                // ══ THE ASSISTANT, IN ONE BREATH ═════════════════════════════
                //
                // These four blocks used to be scattered down the screen with a
                // funnel and a voice recorder between them: AI Coach at position
                // 5, Wada at 6, Next step at 7, Call Coach at 10. Four cards, four
                // headers, four different robots — and a rep who has just hung up
                // has to work out which one to open.
                //
                // They are now contiguous and in the order a person actually
                // thinks after a call:
                //
                //     what was said        → Wada
                //     how it went          → Call Coach
                //     what to say next     → the three tabs
                //     what to do, and when → Next step
                //
                // Nothing merged into anything, nothing lost — the same four
                // composables with the same inputs, read as one voice instead of
                // four products. The two that announced themselves as tools
                // ("AI COACH", "CALL COACH") now say what they are FOR.
                //
                // ---- Wada: what the AI heard on the latest call. It applies
                // ITSELF (server-side, or on open) — the card just shows the
                // receipt: promise set, facts saved, zero typing. ----
                run {
                    val wadaCall = app.leadDetailCalls.firstOrNull {
                        it.aiActions != null && it.wadaState in setOf("pending", "applied")
                    }
                    if (wadaCall != null) {
                        item {
                            WadaCard(
                                call = wadaCall,
                                onDismiss = { vm.dismissWada(wadaCall) },
                            )
                        }
                    }
                }

                // ---- Call Coach — honest rating + guidance from THIS lead's last
                // real recording. The coach "observes" the call and rates it; a
                // good call only gets motivation, no forced suggestion. ----
                // Coach: did the site visit happen? Only when the server's
                // pending-visit list has this lead. Same writes as the Home card.
                val visitRow = app.pendingVisits.rows.firstOrNull { it.contactId == contact.id }
                if (visitRow != null && contact.id != null && contact.siteVisitArrivedAt == null) {
                    item(key = "coach-visit") {
                        val cid = contact.id
                        val phone = visitRow.phone.ifBlank { contact.phone }
                        val nm = visitRow.name.ifBlank { prettyName(contact.name) ?: phone }
                        Column(Modifier.fillMaxWidth().clip(Radii.card).background(AppColors.Surface)) {
                            Row(Modifier.padding(start = Space.l, top = 12.dp, end = Space.l), verticalAlignment = Alignment.CenterVertically) {
                                CoachOrb(size = 32.dp, active = true, face = true)
                                Spacer(Modifier.width(10.dp))
                                Text("Coach", style = AppType.headline, color = AppColors.TextPrimary)
                            }
                            VisitCheckBlock(
                                CoachVisit(cid, phone, nm, contact.siteVisitProject,
                                    if (visitRow.daysWaiting <= 0) "Today" else "${visitRow.daysWaiting}d ago"),
                                more = 0,
                                onYes = { vm.answerVisitHappened(cid, phone, nm, true) },
                                onNo = { vm.answerVisitHappened(cid, phone, nm, false) },
                                onMoved = { ms -> vm.coachVisitRescheduled(cid, phone, nm, ms) },
                                onOpen = null,
                            )
                        }
                    }
                }
                // ---- Buyer touch: one-tap professional site-visit confirmation ----
                // When a visit is fixed, let the rep send the customer a clean
                // WhatsApp confirmation (date, time, project) — the kind of polish
                // big brands do and small builders never get around to.
                run {
                    val visitMs = isoMs(contact.siteVisitAt)
                    if (visitMs != null && visitMs >= System.currentTimeMillis()) {
                        item {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = Space.l)
                                    .clip(Radii.card).background(WhatsGreen.copy(alpha = 0.10f))
                                    .clickable {
                                        openWhatsAppLocal(context, contact.phone,
                                            visitConfirmationMessage(contact, fmtWhen(visitMs), app.profile?.fullName, app.company?.name))
                                    }
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(Modifier.size(38.dp).clip(CircleShape).background(WhatsGreen), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.Chat, null, tint = Color.White, modifier = Modifier.size(19.dp))
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text("Send visit confirmation", style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold, color = JadeL)
                                    Text("WhatsApp the buyer a clean date/time/project confirmation",
                                        style = MaterialTheme.typography.labelSmall, color = SubInk, maxLines = 2)
                                }
                                Icon(Icons.Default.KeyboardArrowRight, null, tint = JadeL, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }

                // ---- Voice note ----
                item { VoiceNoteCard(vm, recording = app.voiceRecording, uploading = app.voiceUploading) }
                // Keyed by position as well as id. Two rows with the same id or
                // file (an upload seen twice during a refresh) used to be a
                // duplicate LazyColumn key, which crashes the whole page.
                itemsIndexed(app.voiceNotes, key = { i, n -> "vn:$i:${n.id ?: n.audioPath}" }) { _, n ->
                    Box(Modifier.padding(horizontal = 16.dp)) {
                        VoiceNoteRow(
                            n = n,
                            playing = n.id != null && n.id == app.playingNoteId,
                            onPlay = { vm.playVoiceNote(n) },
                            onStop = { vm.stopVoiceNotePlayback() },
                            onRefreshAi = { vm.refreshVoiceNotes() },
                            onApplyDisposition = { key -> contact.id?.let { vm.applyLead(it, key, null, null, null, null, null, null) } },
                        )
                    }
                }

                // ---- Activity: ONE filterable timeline (Lead detail D) ----
                //
                // Calls (with their recordings — same LeadCallRow, same play /
                // stop), WhatsApp, notes and visits used to live in three
                // places: Calls & recordings, the Journey card, and the saved
                // notes. Same data, now one list, newest first, with a filter.
                item {
                    LeadTimeline(
                        contact = contact,
                        calls = app.leadDetailCalls,
                        activities = app.leadDetailActivities,
                        loading = app.leadDetailLoading,
                        callsFailed = app.leadDetailCallsFailed,
                        playingCallId = app.playingCallId,
                        onPlay = { vm.playRecording(it) },
                        onStop = { vm.stopRecording() },
                        onAddNote = { startVoice() },
                    )
                }

                // ---- Token amount (only when at Token Paid) ----
                if (contact.status == "token_paid") {
                    item {
                        SectionCard {
                            OutlinedTextField(
                                token, { v -> token = v.filter { it.isDigit() } },
                                label = { Text("Token / booking amount (₹)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true, modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }

                // ---- Quick notes ----
                item {
                    SectionCard(header = "Quick notes") {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Spacer(Modifier.weight(1f))
                            Row(
                                Modifier.clip(RoundedCornerShape(10.dp)).background(IndigoL.copy(alpha = 0.10f))
                                    .clickable { startVoice() }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Default.Mic, "Voice note", tint = IndigoL, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Add Note", color = IndigoL, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        QuickNoteChips { q -> note = if (note.isBlank()) q else "$note, $q" }
                    }
                }

                // ---- Temperature (the Journey now lives in the Activity timeline) ----
                item {
                    SectionCard(header = "Temperature") {
                        TempChips(contact.temperature ?: "") { key -> contact.id?.let { vm.setLeadTemperature(it, key) } }
                    }
                }

                // ---- Add note + Save ----
                item {
                    SectionCard(header = "Add note") {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                note, { note = it }, placeholder = { Text("Add custom note…") },
                                modifier = Modifier.weight(1f), minLines = 1,
                            )
                            Spacer(Modifier.width(10.dp))
                            Row(
                                Modifier.clip(RoundedCornerShape(12.dp)).background(IndigoL).clickable {
                                    contact.id?.let {
                                        vm.applyLead(it, null, null, null,
                                            note.trim().ifBlank { null }.takeIf { n -> n != contact.notes },
                                            tokenAmount = if (contact.status == "token_paid") token.ifBlank { null } else null)
                                    }
                                }.padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Default.Save, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Save Details", color = Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }

        // ---- Outcome bar, then the app's real bottom navigation ----
        //
        // Stacked, never overlaid. The nav bar was already the bottom of this
        // screen; the outcome bar sits on top of it and the list's bottom
        // padding is measured from the pair, so nothing the rep needs ever ends
        // up underneath either one.
        Column(
            Modifier.align(Alignment.BottomCenter)
                .onSizeChanged { bottomBarsPx = it.height },
        ) {
            // The lead page draws its own bottom stack, so it needs its own
            // copy — an outcome recorded here usually leaves the rep sitting on
            // this very page, which is where the undo has to be.
            UndoOutcomeBar(vm)
            LeadActionBar(
                contact = contact,
                pending = app.pendingUpdates.firstOrNull { it.contactId == contact.id },
                callLine = lastCallLineToday,
                recordingWarning = contact.id?.let { app.recordingWarnings[it] },
                onCall = { doCall() },
                onWhatsApp = { doWhats() },
                onOpenUpdate = {
                    vm.openFollowUpUpdate(contact.id, contact.phone, contact.name, followUp?.id)
                },
                onOutcome = { status ->
                    // Connected and Interested save, then the strip asks when.
                    // Leaving before that drops the callback she was about to book.
                    val stayForNext = status == "called" || status == "interested"
                    contact.id?.let {
                        vm.disposeFromLead(
                            it, contact.phone, contact.name, status, followUp?.id,
                            advance = !stayForNext,
                        )
                    }
                },
                onBookCallback = { advanceWhenBooked = true; scheduleOpen = true },
                onBookVisit = { advanceWhenBooked = true; visitOpen = true },
                onBookVisitAt = { millis ->
                    contact.id?.let {
                        vm.applyLead(it, "site_visit", null, null, null, null, java.time.Instant.ofEpochMilli(millis).toString(), null)
                        vm.advanceAfter(it)
                    }
                },
                onQuickCallback = { millis ->
                    vm.scheduleFollowUp(contact.id, contact.phone, contact.name, millis, null)
                    contact.id?.let { vm.advanceAfter(it) }
                },
                onDoneWithLead = { contact.id?.let { vm.advanceAfter(it) } },
                visitPromise = isVisitPromise(contact.id?.let { app.workByLead[it]?.promiseText }),
                whyDue = dueSignal(
                    contact.id?.let { app.workByLead[it] },
                    app.coachPicks.firstOrNull { it.contactId == contact.id }?.reason,
                ),
            )
            // The nav bar is a floating pill inside an 88dp transparent box,
            // so the page used to show through the gap between it and the
            // action bar (a Quick-notes chip sat between Call and Home in the
            // founder's screenshot). Paint the gap; the list's bottom padding
            // already reserves this whole stack.
            Box(Modifier.fillMaxWidth().background(ScreenBg)) {
            FloatingCallBar(
                current = "leads",
                onTab = { vm.goToTab(it) },
                onDial = { vm.goToTab("dialer") },
                onMore = { vm.openDrawerFromOverlay() },
                // No raised Dial here. The action bar directly above it already
                // has a Call, for the lead this page is about; the raised one
                // opens a keypad to type some other number. Two indigo phone
                // buttons forty pixels apart, and the top one was the wrong
                // guess nine times out of ten.
                showDial = false,
            )
            }
        }
    }

    if (handOverOpen) HandOverDialog(vm = vm, c = contact, onDismiss = { handOverOpen = false })

    if (scheduleOpen) PickWhenDialog(
        title = "Follow-up · ${contact.name ?: contact.phone}",
        onDismiss = { scheduleOpen = false; advanceWhenBooked = false },
        onPick = { millis ->
            scheduleOpen = false
            vm.scheduleFollowUp(contact.id, contact.phone, contact.name, millis, null)
            if (contact.status !in setOf("interested", "site_visit", "negotiation", "token_paid", "booked")) {
                contact.id?.let { vm.applyLead(it, "callback", null, null, null, null, null, null) }
            }
            if (advanceWhenBooked) {
                advanceWhenBooked = false
                contact.id?.let { vm.advanceAfter(it) }
            }
        },
    )
    if (visitOpen) PickWhenDialog(
        title = "Site visit · ${contact.name ?: contact.phone}", visitMode = true,
        onDismiss = { visitOpen = false; advanceWhenBooked = false },
        onPick = { millis ->
            visitOpen = false
            contact.id?.let { vm.applyLead(it, "site_visit", null, null, null, null, java.time.Instant.ofEpochMilli(millis).toString(), null) }
            if (advanceWhenBooked) {
                advanceWhenBooked = false
                contact.id?.let { vm.advanceAfter(it) }
            }
        },
    )
    confirmMoveKey?.let { key ->
        val label = stageLabel(app.leadStages, key)
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmMoveKey = null },
            title = { Text("Move back to $label?") },
            text = { Text("Buyer changed their mind? The lead will go back to \"$label\" — notes and call history stay safe.") },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    confirmMoveKey = null
                    val status = when (key) { "new" -> "new"; "contacted" -> "called"; else -> key }
                    contact.id?.let { vm.applyLead(it, status, null, null, null, null, null, null) }
                }) { Text("Move back") }
            },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { confirmMoveKey = null }) { Text("Cancel") } },
        )
    }
    if (confirmClearVisit) androidx.compose.material3.AlertDialog(
        onDismissRequest = { confirmClearVisit = false },
        title = { Text("Cancel site visit?") },
        text = { Text("The visit date will be removed. If the lead was at Site Visit it moves back to Interested.") },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = { confirmClearVisit = false; contact.id?.let { vm.clearSiteVisit(it) } }) {
                Text("Yes, cancel visit", color = RedL)
            }
        },
        dismissButton = { androidx.compose.material3.TextButton(onClick = { confirmClearVisit = false }) { Text("Keep it") } },
    )

    if (editIdentityOpen) EditIdentityDialog(
        contact = contact,
        onDismiss = { editIdentityOpen = false },
        onSave = { name, alt ->
            editIdentityOpen = false
            contact.id?.let { vm.updateLeadIdentity(it, name, alt) }
        },
    )
}

// ---------------- Building blocks ----------------

@Composable
private fun SectionCard(
    header: String? = null,
    footer: String? = null,
    /** A small action on the header line, iOS-style ("Show steps"). */
    headerAction: (@Composable () -> Unit)? = null,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    // iOS inset-grouped: small grey uppercase header OUTSIDE the white card,
    // optional grey footnote under it.
    Column(Modifier.fillMaxWidth()) {
    if (!header.isNullOrBlank()) {
        com.salesautocall.app.ui.design.AccentHeader(header,
            Modifier.padding(start = Space.l, end = Space.l, bottom = Space.s), trailing = headerAction)
    }
    Column(
        // iOS grouped-inset: a white card on the grey canvas, no outline.
        // One radius (Radii.card), one inset (16dp), one inner padding (16dp)
        // for every card on this page, so the edges line up down the screen.
        Modifier.fillMaxWidth().padding(horizontal = Space.l)
            .clip(Radii.card).background(CardBg)
            .padding(Space.l),
        content = content,
    )
    if (!footer.isNullOrBlank()) {
        Text(footer, style = AppType.footnote, color = AppColors.TextSecondary,
            modifier = Modifier.padding(start = Space.l + Space.l, end = Space.l, top = 6.dp))
    }
    }
}

@Composable
private fun MiniCard(title: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(
        modifier
            .clip(Radii.card).background(CardBg)
            .heightIn(min = 96.dp).padding(Space.m),
    ) {
        Text(title, style = AppType.label, color = AppColors.TextSecondary, maxLines = 1)
        Spacer(Modifier.height(10.dp))
        content()
    }
}

@Composable
private fun TopIconButton(icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color, size: Int = 44, onClick: () -> Unit) {
    Box(
        Modifier.size(size.dp)
            .softCard(RoundedCornerShape((size * 0.32f).dp), elevation = 4.dp, color = CardBg)
            .iosPress(scaleTo = 0.92f) { onClick() },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = tint, modifier = Modifier.size((size * 0.46f).dp)) }
}

// ActionTile went with the quad row it drew. Its last caller was that row, and
// every one of those four actions now lives in the title bar or the pinned
// action bar instead.

/** Groups an Indian 10-digit number as "92680 96331" for calm reading. */
private fun prettyNum(raw: String): String {
    val d = raw.filter { it.isDigit() }
    return when {
        d.length == 10 -> "${d.substring(0, 5)} ${d.substring(5)}"
        d.length == 12 && d.startsWith("91") -> "+91 ${d.substring(2, 7)} ${d.substring(7)}"
        else -> raw
    }
}

private fun tempRing(t: String?): Color = when (t) {
    "hot" -> RedL; "warm" -> AmberL; "cold" -> ColdL; else -> SubInk
}

/**
 * The lead's identity — a big typographic block on paper (no gradient box). The
 * name is editable (pencil), the number taps to copy, and a second number can be
 * added right here; the monogram ring is tinted by the lead's temperature.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IdentityBlock(
    contact: Contact,
    /** Canonical stages — the chip renders the admin's label, never its own. */
    stages: List<LeadStage>,
    onCopy: () -> Unit,
    onNextTap: () -> Unit,
    onEdit: () -> Unit,
    onCallAlt: () -> Unit,
    /** "3m 4s · 16 Aug, 8:50 PM", or why there is none. Second = show it as a warning. */
    lastTalk: Triple<String, Boolean, String?>,
    voiceRecording: Boolean,
    voiceUploading: Boolean,
    onVoiceStart: () -> Unit,
    onVoiceSave: () -> Unit,
    onVoiceDiscard: () -> Unit,
) {
    val ring = tempRing(contact.temperature)
    Column(Modifier.fillMaxWidth().padding(horizontal = Space.l)) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(prettyName(contact.name) ?: prettyNum(contact.phone), style = AppType.title,
                        color = Ink, maxLines = 2, modifier = Modifier.weight(1f, fill = false))
                    Spacer(Modifier.width(8.dp))
                    Box(
                        Modifier.size(30.dp).clip(CircleShape).border(1.dp, Hair, CircleShape).clickable { onEdit() },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Default.Edit, "Edit name", tint = SubInk, modifier = Modifier.size(15.dp)) }
                }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(prettyNum(contact.phone), style = AppType.body, color = SubInk)
                    Spacer(Modifier.width(8.dp))
                    Icon(Icons.Default.ContentCopy, "Copy", tint = Color(0xFF9AA0A8),
                        modifier = Modifier.size(16.dp).clip(CircleShape).clickable { onCopy() })
                }
                contact.altPhone?.takeIf { it.isNotBlank() }?.let { alt ->
                    Spacer(Modifier.height(5.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(prettyNum(alt), style = MaterialTheme.typography.bodyMedium, color = SubInk)
                        Spacer(Modifier.width(8.dp))
                        Box(Modifier.size(28.dp).clip(CircleShape).background(JadeL).clickable { onCallAlt() },
                            contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Call, "Call second number", tint = Color.White, modifier = Modifier.size(14.dp))
                        }
                    }
                }
                if (contact.altPhone.isNullOrBlank()) {
                    Spacer(Modifier.height(12.dp))
                    Row(
                        Modifier.clip(RoundedCornerShape(8.dp)).clickable { onEdit() }.padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.Add, null, tint = JadeL, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add another number", color = JadeL, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            // THE EMPTY QUARTER OF THIS SCREEN NOW DOES SOMETHING.
            //
            // A name is one line and the space to its right was blank on every
            // lead, while "Record voice note" — the thing a rep reaches for
            // straight after hanging up — sat in the fourth section down,
            // past the funnel. The page is eleven sections deep; that is a
            // long way to scroll for the one action that has a time limit on
            // it, because what the customer said is forgotten in a minute.
            if (!voiceRecording && !voiceUploading) {
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(IndigoL.copy(alpha = 0.12f))
                        .clickable { onVoiceStart() },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Default.Mic, "Record voice note", tint = IndigoL, modifier = Modifier.size(20.dp)) }
            }
        }
        // Recording runs as a full-width bar under the name rather than inside
        // the 44dp circle. The three-second save lock is kept exactly as the
        // card below has it: reps were losing takes because the second tap —
        // the natural "did that register?" tap — landed on Save.
        if (voiceRecording || voiceUploading) {
            Spacer(Modifier.height(10.dp))
            var seconds by remember { mutableStateOf(0) }
            LaunchedEffect(voiceRecording) { seconds = 0; while (voiceRecording) { kotlinx.coroutines.delay(1000); seconds++ } }
            if (voiceUploading) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("Saving voice note…", style = MaterialTheme.typography.bodyMedium, color = Ink)
                }
            } else {
                val canSave = seconds >= 3
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(RedL))
                    Spacer(Modifier.width(10.dp))
                    Text("Recording…  %d:%02d".format(seconds / 60, seconds % 60),
                        style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = RedL)
                    Spacer(Modifier.weight(1f))
                    Text("Discard", color = SubInk, style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { onVoiceDiscard() }
                            .padding(horizontal = 10.dp, vertical = 6.dp))
                    Spacer(Modifier.width(6.dp))
                    Box(
                        Modifier.clip(RoundedCornerShape(10.dp))
                            .background(if (canSave) GreenL else GreenL.copy(alpha = 0.25f))
                            .clickable(enabled = canSave) { onVoiceSave() }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text(if (canSave) "✓ Save" else "Save in ${3 - seconds}s",
                            color = Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        // The two facts a rep reads before dialling, side by side and big:
        // what they can spend, and when someone last actually spoke to them.
        // Budget used to be one chip among eight; a missing one now says so.
        Spacer(Modifier.height(14.dp))
        // One white group with a hairline between the two, the way Health
        // shows a pair of numbers. Two separate cards read as two buttons.
        Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Min).clip(Radii.card).background(CardBg),
        ) {
            val budget = budgetLabel(contact.budget)
            HeroFact(
                label = "BUDGET",
                value = budget?.let { "₹ $it" } ?: "Not known yet",
                valueColor = if (budget != null) Ink else SubInk,
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
            Box(Modifier.padding(vertical = 12.dp).width(0.5.dp).fillMaxHeight().background(AppColors.BorderStrong))
            HeroFact(
                label = lastTalk.third?.let { "LAST TALK · $it" } ?: "LAST TALK",
                value = lastTalk.first,
                valueColor = if (lastTalk.second) AmberL else Ink,
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        }
        Spacer(Modifier.height(12.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LeadChip(stageLabel(stages, contact.stage), tempRing(null))
            contact.temperature?.takeIf { it.isNotBlank() }?.let { t ->
                val (label, col) = when (t) { "hot" -> "Hot" to RedL; "warm" -> "Warm" to AmberL; else -> "Cold" to ColdL }
                LeadChip(label, col)
            }
            // EVERY OTHER ANSWER THEY GAVE THE FORM — not the first three.
            //
            // The list card has room for a few; this is the screen a rep opens
            // when they are about to talk to the person, so it shows the lot.
            // Purpose, whether they want a site visit, city, anything a future
            // form adds — read straight out of extra.raw_fields, so a new
            // question appears here the day the ads team adds it.
            leadAnswers(contact).forEach { (label, value) ->
                LeadChip(if (label == null) value else "$label · $value", SubInk)
            }
            contact.territory?.takeIf { it.isNotBlank() }?.let { LeadChip(it, SubInk) }
            isoMs(contact.createdAt)?.let { LeadChip("Added ${fmtWhen(it)}", SubInk) }
        }
        contact.aiNextAction?.takeIf { it.isNotBlank() }?.let { tip ->
            Spacer(Modifier.height(14.dp))
            Row(
                Modifier.fillMaxWidth().clip(Radii.card).background(CardBg)
                    .clickable { onNextTap() }.padding(start = 14.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(tip, style = MaterialTheme.typography.bodyMedium, color = Ink, modifier = Modifier.weight(1f))
                Icon(Icons.Default.KeyboardArrowRight, null, tint = IosColors.Gray2, modifier = Modifier.size(18.dp))
            }
        }
    }
}

/** One labelled fact in the hero ("BUDGET", "LAST TALK"). Wraps at spaces, never mid-word. */
@Composable
private fun HeroFact(label: String, value: String, valueColor: Color, modifier: Modifier = Modifier) {
    Column(
        modifier.padding(horizontal = Space.l, vertical = Space.m),
    ) {
        Text(label.lowercase().replaceFirstChar { it.uppercase() }, style = AppType.footnote, color = AppColors.TextSecondary, maxLines = 1)
        Spacer(Modifier.height(Space.xs))
        Text(value, style = AppType.rowTitle, color = valueColor, maxLines = 2,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
}

/**
 * A tag in the identity block. Tinted fill, no outline: stage and temperature
 * carry their colour, everything else is a quiet grey capsule — one chip
 * style instead of the outlined pills that sat next to filled ones elsewhere.
 */
@Composable
private fun LeadChip(label: String, color: Color) {
    // Every tag is the same quiet white tag; a temperature adds its colour as
    // a dot, not as red text on pink.
    val neutral = color == SubInk || color == tempRing(null)
    IosTag(
        label,
        fg = if (neutral) AppColors.TextSecondary else AppColors.TextPrimary,
        bg = AppColors.Surface,
        dot = if (neutral) null else color,
    )
}

/** Edit the lead's name and optional second number. */
@Composable
private fun EditIdentityDialog(contact: Contact, onDismiss: () -> Unit, onSave: (String?, String?) -> Unit) {
    var name by remember { mutableStateOf(contact.name ?: "") }
    var alt by remember { mutableStateOf(contact.altPhone ?: "") }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit lead") },
        text = {
            Column {
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    alt, { v -> alt = v.filter { it.isDigit() || it == '+' } },
                    label = { Text("Second number (optional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = { androidx.compose.material3.TextButton(onClick = { onSave(name, alt) }) { Text("Save") } },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun NextStepBanner(color: Color, title: String, detail: String, cta: String, onCta: () -> Unit, onDelete: (() -> Unit)?) {
    // The bell went. This banner is the lead's NEXT STEP — a callback, a booked
    // site visit, or nothing planned — and a notification glyph in front of all
    // three said only "alert", which is the one thing they have in common and
    // the least useful thing about any of them. The title already says which it
    // is, and dropping the icon gives the detail line back the width it needed
    // for a date, a time and a project name without truncating.
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Space.l).clip(Radii.card)
            .background(CardBg).padding(Space.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // A coloured dot keeps the state readable at a glance (amber = nothing
        // planned, red = due now) on a white card, the iOS way.
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(Space.m))
        Column(Modifier.weight(1f)) {
            Text(title, style = AppType.rowTitle, color = color)
            detail.takeIf { it.isNotBlank() }?.let {
                Text(it, style = AppType.meta, color = SubInk, maxLines = 2)
            }
        }
        Spacer(Modifier.width(Space.m))
        // The state's colour stays on the dot and the title. The button is the
        // app's one action blue: a peach "Set Reminder" read as cartoonish.
        Box(Modifier.clip(Radii.tag).background(AppColors.IndigoSoft).iosPress { onCta() }.padding(horizontal = Space.l, vertical = Space.s + Space.xxs)) {
            Text(cta, color = AppColors.Indigo, style = AppType.label)
        }
        onDelete?.let {
            Spacer(Modifier.width(Space.s))
            Box(Modifier.size(30.dp).clip(CircleShape).background(AppColors.SurfaceMuted).clickable { it() }, contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Close, contentDescription = "Remove next step", tint = AppColors.TextSecondary, modifier = Modifier.size(15.dp))
            }
        }
    }
}

/**
 * ONE AI on the lead — "AI Coach", a single card that covers the whole call so
 * the rep never wonders which AI to tap (RAG v12):
 *   🎯 Pitch     — the "before you call" brief from company knowledge (RAG v4)
 *   🛡️ Objection — customer said no; speak/type it, get the exact counter (RAG v9)
 *   💬 Message    — a ready-to-send WhatsApp follow-up, drafted from the playbook (RAG v12)
 * A segmented control chooses the move; one section is open at a time. The
 * chrome is clean English; the AI's spoken/written output stays natural Hinglish
 * (aap-form) because that's what the rep actually says to the customer.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AiCoachCard(
    stored: StoredCoach = StoredCoach(null, null, null, null, null),
    brief: String?,
    briefLoading: Boolean,
    onGenerate: () -> Unit,
    answer: String?,
    rebuttalLoading: Boolean,
    onAsk: (String) -> Unit,
    onClear: () -> Unit,
    draft: String?,
    draftReason: String?,
    draftVerdict: String?,
    draftSentCount: Int,
    draftLoading: Boolean,
    onDraft: () -> Unit,
    onSend: (String) -> Unit,
    onCallInstead: () -> Unit,
    onClearDraft: () -> Unit,
    error: String? = null,
    /** "after_call" when the end of her last call wrote the draft by itself. */
    draftSource: String? = null,
    /** Approve & send is going out right now. */
    sending: Boolean = false,
    /** Send these exact words from her own WhatsApp. */
    onApprove: (String) -> Unit = {},
) {
    val clipboard = LocalClipboardManager.current
    var text by remember { mutableStateOf("") }
    // Which section is open. The rep's tap wins; otherwise derive from live state
    // so the open section survives LazyColumn recycling.
    var chosen by remember { mutableStateOf<String?>(null) }
    val mode = chosen ?: when {
        rebuttalLoading || answer != null -> "objection"
        draftLoading || draft != null -> "message"
        briefLoading || brief != null -> "pitch"
        else -> null
    }

    // Phone's built-in speech-to-text — fills the box, hands-free.
    val voiceLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val spoken = result.data
            ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()
        if (!spoken.isNullOrBlank()) text = spoken
    }
    fun startVoice() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "What did the customer say?")
        }
        runCatching { voiceLauncher.launch(intent) }
    }
    fun ask(objection: String) {
        val q = objection.trim()
        if (q.isBlank() || rebuttalLoading) return
        text = q
        onAsk(q)
    }

    val chips = listOf(
        "Too expensive", "Location too far", "Need to discuss at home",
        "Just thinking about it", "Loan problem", "Cheaper elsewhere",
    )

    Column(Modifier.fillMaxWidth()) {
    // NOT "AI COACH". A rep wants to be told what to say, so the header names
    // the job. iOS grouped header outside the card, footnote under the title.
    Text("WHAT TO SAY", style = AppType.groupHeader, color = AppColors.TextSecondary,
        modifier = Modifier.padding(start = Space.l + Space.l, end = Space.l, bottom = 6.dp))
    Column(
        Modifier.fillMaxWidth().padding(horizontal = Space.l)
            .softCard(color = CardBg)
            .padding(Space.m),
    ) {
        Text("Opening line, a reply to their objection, or a message to send.",
            style = AppType.footnote, color = AppColors.TextSecondary)

        // Already on the server. Shown as plain iOS rows with hairlines —
        // no grey box inside the white card.
        if (!stored.isEmpty()) {
            Spacer(Modifier.height(8.dp))
            val facts = listOfNotNull(
                stored.leftAt?.let { "Left at" to it },
                stored.theyWant?.let { "They want" to it },
                stored.stoppedBy?.let { "Stopped by" to it },
                stored.stillOwe?.let { "You still owe" to it },
                stored.sayThis?.let { "Say this" to it },
            )
            facts.forEachIndexed { i, (k, v) ->
                if (i > 0) Box(Modifier.fillMaxWidth().height(0.5.dp).background(AppColors.Separator))
                Box(Modifier.padding(vertical = 8.dp)) { StoredFact(k, v) }
            }
        }

        // ---- Segmented control: Pitch · Objection · Message ----
        Spacer(Modifier.height(12.dp))
        // A real iOS segmented control (the kit's one), not three grey boxes.
        val segModes = listOf("pitch", "objection", "message")
        IosSegmented(
            options = listOf("Pitch", "Objection", "Message"),
            selectedIndex = segModes.indexOf(mode),
        ) { i ->
            val m = segModes.getOrNull(i) ?: return@IosSegmented
            chosen = m
            if (m == "pitch" && brief == null && !briefLoading) onGenerate()
        }

        // A failure shows as its own quiet line — never inside a result box,
        // so it can never be copied or sent to a customer by mistake.
        error?.let {
            Spacer(Modifier.height(10.dp))
            Text(it, style = MaterialTheme.typography.bodySmall, color = RedL)
        }

        // ---- 🎯 Pitch section ----
        if (mode == "pitch") {
            if (briefLoading) {
                Spacer(Modifier.height(12.dp))
                CoachLoadingRow("Reading this lead and your company knowledge…")
            }
            brief?.let {
                Spacer(Modifier.height(10.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(Hair))
                Spacer(Modifier.height(10.dp))
                Text(it.trim(), style = MaterialTheme.typography.bodyMedium, color = Ink, lineHeight = 20.sp)
                Spacer(Modifier.height(8.dp))
                Text("Regenerate", style = MaterialTheme.typography.labelMedium, color = JadeL,
                    fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable { onGenerate() })
            }
        }

        // ---- 🛡️ Objection section ----
        if (mode == "objection") {
            Spacer(Modifier.height(12.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                chips.forEach { c ->
                    Box(
                        Modifier.clip(RoundedCornerShape(10.dp)).background(AmberL.copy(alpha = 0.10f))
                            .border(1.dp, AmberL.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                            .clickable(enabled = !rebuttalLoading) { ask(c) }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                    ) { Text(c, style = MaterialTheme.typography.labelMedium, color = AmberL, fontWeight = FontWeight.SemiBold) }
                }
            }

            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("What did the customer say?", color = SubInk) },
                maxLines = 3,
                trailingIcon = {
                    Icon(Icons.Default.Mic, contentDescription = "Speak instead of typing",
                        tint = RedL, modifier = Modifier.clickable { startVoice() }.padding(6.dp))
                },
            )

            Spacer(Modifier.height(10.dp))
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .background(if (text.isBlank() || rebuttalLoading) SubInk.copy(alpha = 0.25f) else JadeL)
                    .clickable(enabled = text.isNotBlank() && !rebuttalLoading) { ask(text) }
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(if (rebuttalLoading) "Thinking…" else "Get reply →", color = Color.White,
                    style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            }

            if (rebuttalLoading) {
                Spacer(Modifier.height(12.dp))
                CoachLoadingRow("Reading the playbook and prices…")
            }

            answer?.let {
                Spacer(Modifier.height(12.dp))
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .background(JadeL.copy(alpha = 0.06f)).border(1.dp, JadeL.copy(alpha = 0.30f), RoundedCornerShape(12.dp))
                        .padding(14.dp),
                ) {
                    Text("Say this", style = AppType.metaStrong, color = AppColors.TextSecondary)
                    Spacer(Modifier.height(6.dp))
                    Text(it.trim(), style = MaterialTheme.typography.bodyMedium, color = Ink, lineHeight = 21.sp)
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CoachTextAction(Icons.Default.ContentCopy, "Copy") { clipboard.setText(AnnotatedString(it.trim())) }
                        Spacer(Modifier.width(18.dp))
                        Text("New question", style = MaterialTheme.typography.labelMedium, color = SubInk,
                            fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable { text = ""; onClear() })
                    }
                }
            }
        }

        // ---- 💬 Message section ----
        //
        // There used to be a chip row here: intro / details / price / site
        // visit / festive. The rep picked one and the AI wrote that kind of
        // message, having never read the recording, never read the WhatsApp
        // thread, and never once found out whether anything it wrote got a
        // reply. Choosing the angle WAS the guesswork, so the chips are gone.
        //
        // One button. The server reads what was actually said, what she still
        // owes this buyer, how she herself writes, and which angles have been
        // getting replies in this company — then writes the message and logs
        // its own choice so a buyer's reply can judge it later.
        if (mode == "message") {
            if (draftLoading) {
                Spacer(Modifier.height(12.dp))
                CoachLoadingRow("Reading the call and the chat…")
            }

            // THE BRAKE, and it is a feature. Four messages in a fortnight
            // with no reply and the app refuses to write a fifth. Every
            // messaging tool answers silence with another message; a good
            // telecaller picks up the phone, and now so does this.
            if (!draftLoading && draftVerdict == "call_instead") {
                Spacer(Modifier.height(12.dp))
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .background(RedL.copy(alpha = 0.07f))
                        .border(1.dp, RedL.copy(alpha = 0.30f), RoundedCornerShape(12.dp))
                        .padding(14.dp),
                ) {
                    Text("DON'T MESSAGE — CALL", style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold, color = RedL, letterSpacing = 0.5.sp)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "$draftSentCount messages went in two weeks and not one came back. " +
                            "Another message will go the same way.",
                        style = MaterialTheme.typography.bodyMedium, color = Ink, lineHeight = 21.sp,
                    )
                    Spacer(Modifier.height(12.dp))
                    Box(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(RedL)
                            .clickable { onCallInstead() }.padding(vertical = 11.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Call, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Call them now", color = Color.White,
                                style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            if (!draftLoading && draft == null && draftVerdict != "call_instead") {
                Spacer(Modifier.height(12.dp))
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(JadeL.copy(alpha = 0.10f))
                        .border(1.dp, JadeL.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                        .clickable { onDraft() }.padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Write the message for this lead", style = MaterialTheme.typography.labelLarge,
                        color = JadeL, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Uses the last call and this chat. If nothing new is worth saying, it will tell you to call instead.",
                    style = MaterialTheme.typography.labelMedium, color = SubInk,
                )
            }

            draft?.let { original ->
                // HER words go, not the AI's. Seeded from the draft, and only
                // re-seeded when a different draft arrives — a recomposition
                // must never throw away what she typed.
                var edited by remember(original) { mutableStateOf(original.trim()) }
                Spacer(Modifier.height(12.dp))
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .background(JadeL.copy(alpha = 0.06f)).border(1.dp, JadeL.copy(alpha = 0.30f), RoundedCornerShape(12.dp))
                        .padding(14.dp),
                ) {
                    Text(
                        if (draftSource == "after_call") "Written after your call" else "Ready to send",
                        style = AppType.metaStrong,
                        color = AppColors.TextSecondary,
                    )
                    // WHY this message. Printed above the text on purpose: a
                    // rep who can see the reasoning can overrule it, and one
                    // who cannot is being asked to trust a black box with her
                    // own customer.
                    if (!draftReason.isNullOrBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(draftReason, style = MaterialTheme.typography.labelMedium, color = SubInk)
                    }
                    Spacer(Modifier.height(8.dp))
                    // What she changes it to is the best training signal in
                    // the system — she is the one who actually knows this buyer.
                    OutlinedTextField(
                        value = edited,
                        onValueChange = { edited = it },
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = Ink, lineHeight = 21.sp),
                        minLines = 3,
                        maxLines = 10,
                        enabled = !sending,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text("Change anything you like before you send.",
                        style = MaterialTheme.typography.labelMedium, color = SubInk)
                    Spacer(Modifier.height(12.dp))
                    // APPROVE & SEND: straight from her own WhatsApp, through the
                    // session she linked. When that cannot send, WhatsApp opens
                    // with her text instead — the message never just vanishes.
                    Box(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                            .background(if (sending || edited.isBlank()) SubInk.copy(alpha = 0.25f) else WhatsGreen)
                            .clickable(enabled = !sending && edited.isNotBlank()) { onApprove(edited.trim()) }
                            .padding(vertical = 11.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Chat, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (sending) "Sending…" else "Approve & send",
                                color = Color.White,
                                style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("Goes from your own WhatsApp number.",
                        style = MaterialTheme.typography.labelMedium, color = SubInk)
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CoachTextAction(Icons.Default.Chat, "Open in WhatsApp") { onSend(edited.trim()) }
                        Spacer(Modifier.width(18.dp))
                        CoachTextAction(Icons.Default.ContentCopy, "Copy") { clipboard.setText(AnnotatedString(edited.trim())) }
                        Spacer(Modifier.width(18.dp))
                        // "Not this one" is recorded, not discarded. A draft
                        // she reads and refuses says as much about the brain
                        // as a buyer's reply does.
                        Text("Not this one", style = MaterialTheme.typography.labelMedium, color = SubInk,
                            fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable(enabled = !sending) { onClearDraft() })
                    }
                }
            }
        }
    }
}
}

@Composable
private fun StoredFact(label: String, value: String) {
    Column {
        Text(label, style = AppType.metaStrong, color = AppColors.TextSecondary)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = Ink, lineHeight = 20.sp)
    }
}

/** One segment of the AI Coach card's segmented control (Pitch · Objection · Message). */
@Composable
private fun AiModeSegment(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.clip(RoundedCornerShape(10.dp))
            .background(if (selected) AppColors.Surface else Color.Transparent)
            .clickable { onClick() }
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = AppType.metaStrong,
            maxLines = 1, color = if (selected) AppColors.TextPrimary else SubInk)
    }
}

/** A spinner + one line of "AI is working…" copy — shared by all three moves. */
@Composable
private fun CoachLoadingRow(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = JadeL)
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = SubInk)
    }
}

/** A small icon + label tap target (Copy) used inside the AI result cards. */
@Composable
private fun CoachTextAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(10.dp)).clickable { onClick() }.padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = JadeL, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = JadeL, fontWeight = FontWeight.SemiBold)
    }
}

/**
 * "Wada" — what the AI heard on the latest call. It has already applied
 * itself (follow-up scheduled, facts saved); this card is the receipt.
 * The only affordance is "hatao" for when the AI misheard.
 */
@Composable
private fun WadaCard(call: CallLog, onDismiss: () -> Unit) {
    val wada = call.aiActions ?: return
    val applied = call.wadaState == "applied"
    Column(
        Modifier.fillMaxWidth().padding(horizontal = Space.l).clip(Radii.card)
            .background(CardBg).border(1.5.dp, JadeL.copy(alpha = 0.45f), Radii.card)
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("", fontSize = 22.sp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("COMMITMENT — caught by AI on the call", style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold, color = JadeL, letterSpacing = 0.5.sp)
                Text(
                    if (applied) "Saved and set up automatically" else "Setting up…",
                    style = MaterialTheme.typography.labelSmall, color = SubInk,
                )
            }
            if (applied) {
                Box(Modifier.clip(RoundedCornerShape(10.dp)).background(JadeL.copy(alpha = 0.12f)).padding(horizontal = 10.dp, vertical = 5.dp)) {
                    Text("✓ Done", color = JadeL, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Hair))
        Spacer(Modifier.height(10.dp))

        val promiseMs = isoMs(wada.promiseAt)
        promiseMs?.let { WadaRow("Promise", fmtWhen(it) + (wada.promiseNote?.let { n -> " — $n" } ?: "")) }
        wada.budget?.let { WadaRow("Budget", it) }
        wada.preferences?.let { WadaRow("Wants", it) }
        if (wada.objections.isNotEmpty()) WadaRow("Blocker", wada.objections.joinToString(", "))
        wada.timeline?.let { WadaRow("Timeline", it) }

        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Box(
                Modifier.clip(RoundedCornerShape(10.dp)).border(1.dp, Hair, RoundedCornerShape(10.dp))
                    .clickable { onDismiss() }.padding(horizontal = 14.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("Misheard — remove", color = SubInk, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun WadaRow(label: String, value: String) {
    Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = SubInk,
            modifier = Modifier.width(76.dp), fontWeight = FontWeight.SemiBold, maxLines = 1)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = Ink,
            fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
    }
}

/** The word under a funnel circle: the admin's own short label, the same one
 *  the dashboard prints, with a fallback only for the seconds before
 *  lead_stages has loaded. */
private fun funnelShort(stages: List<LeadStage>, step: FunnelStep): String =
    stages.firstOrNull { it.code == step.key }
        ?.let { it.shortLabel.ifBlank { it.label } }
        ?: FALLBACK_SHORT[step.key] ?: step.label

/**
 * "Now: Contacted" in words a rep reads at a glance, above the circles.
 *
 * The circles say where the lead is only to someone who already knows the
 * seven steps. This line says it outright, says what comes next, and when the
 * lead is off the funnel (callback, lost, not interested) it says that too
 * instead of leaving every circle grey and letting it look like "New".
 */
@Composable
private fun FunnelNowLine(contact: Contact, stages: List<LeadStage>) {
    val idx = FUNNEL.indexOfFirst { it.key == contact.stage }
    val now = stageLabel(stages, contact.stage)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(now, style = AppType.label, color = if (idx >= 0) AppColors.Indigo else AmberL,
            maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        if (idx >= 0) Text(" · Step ${idx + 1} of ${FUNNEL.size}", style = AppType.meta, color = SubInk, maxLines = 1)
        Spacer(Modifier.weight(1f))
        if (idx >= 0 && idx < FUNNEL.lastIndex) {
            Text("Next: ${stageLabel(stages, FUNNEL[idx + 1].key)}", style = AppType.meta, color = SubInk, maxLines = 1)
        }
    }
    val sub = when {
        idx < 0 -> "Not on the funnel. Tap a step to put the lead back on it."
        idx == FUNNEL.lastIndex -> "Deal done."
        else -> "Tap a dot to move the lead."
    }
    Text(sub, style = AppType.meta, color = SubInk)
}

/**
 * Horizontal 7-step funnel with a connecting rail — the compact overview.
 *
 * WHY THE CELLS ARE NOT EQUAL. Seven equal cells on a ~400dp phone are about
 * 48dp each, and "Contacted" / "Interested" do not fit in 48dp, so they broke
 * mid-word ("Contact ed", "Interest ed") — the founder's screenshot. Each cell
 * is now as wide as its word needs (by letter count, with a floor that keeps
 * room for the circle), so every label sits on ONE line at a readable size.
 * The rail is drawn per cell, so it still joins up. [FitOneLine] is the floor
 * under a huge system font or a long admin-made label: it shrinks the word
 * a little, and only then ends it with "…" — it never splits a word.
 */
@Composable
private fun HorizontalFunnel(contact: Contact, stages: List<LeadStage>, onTap: (String) -> Unit) {
    // DOTS ONLY. Seven labels under seven steps collided ("Contacted" ran into
    // "Interested") at any width a phone has. The line above names the current
    // step and the next one in full words; each dot is still a 44dp tap target
    // with its stage as the content description, so moving the lead is unchanged.
    val idx = FUNNEL.indexOfFirst { it.key == contact.stage }
    Box(Modifier.fillMaxWidth().height(44.dp), contentAlignment = Alignment.Center) {
        // Rail: grey track, graphite fill up to the current step.
        Box(Modifier.fillMaxWidth().padding(horizontal = 22.dp).height(2.dp).background(Hair))
        if (idx > 0) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp)) {
                Box(Modifier.weight(idx.toFloat()).height(2.dp).background(Ink))
                if (FUNNEL.lastIndex - idx > 0) Spacer(Modifier.weight((FUNNEL.lastIndex - idx).toFloat()))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            FUNNEL.forEachIndexed { i, step ->
                val label = funnelShort(stages, step)
                Box(
                    Modifier.size(44.dp).clip(CircleShape).clickable { onTap(step.key) }
                        .semantics { contentDescription = "Move to $label" },
                    contentAlignment = Alignment.Center,
                ) {
                    when {
                        i == idx -> Box(Modifier.size(16.dp).clip(CircleShape).background(AppColors.Indigo.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                            Box(Modifier.size(10.dp).clip(CircleShape).background(AppColors.Indigo))
                        }
                        i < idx -> Box(Modifier.size(10.dp).clip(CircleShape).background(Ink))
                        else -> Box(Modifier.size(10.dp).clip(CircleShape).background(CardBg).border(1.5.dp, Hair, CircleShape))
                    }
                }
            }
        }
    }
}

/**
 * One line of text that never wraps and never breaks a word: it steps the
 * font down from [maxSize] to [minSize] until the word fits the width it was
 * given, and only past that floor does it end with "…".
 *
 * WHY THIS IS A PLAIN Layout AND NOT BoxWithConstraints. The first version
 * measured inside BoxWithConstraints, which is a SubcomposeLayout, and the
 * "Close this lead" row asks its children for their intrinsic height
 * (Row.height(IntrinsicSize.Min), so the three buttons are equally tall).
 * Compose throws IllegalStateException on any intrinsic query that reaches a
 * SubcomposeLayout, so the lead page crashed the moment the funnel card
 * scrolled into view. This one measures the text itself inside an ordinary
 * Layout, which answers intrinsic queries like any Text does, so it is safe
 * inside any Row or Column, however that parent measures.
 */
@Composable
private fun FitOneLine(
    text: String,
    style: androidx.compose.ui.text.TextStyle,
    color: Color,
    maxSize: androidx.compose.ui.unit.TextUnit,
    minSize: androidx.compose.ui.unit.TextUnit,
    modifier: Modifier = Modifier,
) {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    // State, so draw is invalidated whenever measure picks a new size or word.
    var drawn by remember { mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null) }
    androidx.compose.ui.layout.Layout(
        modifier = modifier.drawBehind {
            val r = drawn ?: return@drawBehind
            val x = ((size.width - r.size.width) / 2f).coerceAtLeast(0f)
            val y = ((size.height - r.size.height) / 2f).coerceAtLeast(0f)
            drawText(r, color = color, topLeft = androidx.compose.ui.geometry.Offset(x, y))
        },
    ) { _, constraints ->
        val bounded = constraints.hasBoundedWidth
        fun layoutAt(sz: Float, ellipsis: Boolean) = measurer.measure(
            androidx.compose.ui.text.AnnotatedString(text),
            style = style.copy(fontSize = sz.sp, lineHeight = (sz + 3f).sp, textAlign = TextAlign.Center),
            overflow = if (ellipsis) androidx.compose.ui.text.style.TextOverflow.Ellipsis
                else androidx.compose.ui.text.style.TextOverflow.Clip,
            softWrap = false,
            maxLines = 1,
            constraints = if (bounded) androidx.compose.ui.unit.Constraints(maxWidth = constraints.maxWidth)
                else androidx.compose.ui.unit.Constraints(),
        )
        val floor = minSize.value.coerceAtMost(maxSize.value)
        var sz = maxSize.value
        var r = layoutAt(sz, ellipsis = false)
        if (bounded) {
            while (r.didOverflowWidth && sz > floor) {
                sz = (sz - 0.5f).coerceAtLeast(floor)
                r = layoutAt(sz, ellipsis = false)
            }
            if (r.didOverflowWidth) r = layoutAt(sz, ellipsis = true)
        }
        drawn = r
        layout(constraints.constrainWidth(r.size.width), constraints.constrainHeight(r.size.height)) {}
    }
}

/**
 * The ways a lead leaves the straight path, under the funnel.
 *
 * Callback is not a loss — it is "not now, later" — so it stays blue and on
 * its own. The three that close the lead (Not interested, Lost, Do Not Call)
 * sit together under their own label, in the warning colour, one row of equal
 * cells, so a thumb aiming at the funnel never lands on one by accident and a
 * rep can see at once which taps end the deal.
 */
@Composable
private fun FunnelExits(status: String, closeRow: Boolean, onPick: (String) -> Unit) {
    if (!closeRow) {
    Box(Modifier.fillMaxWidth().height(1.dp).background(Hair))
    Spacer(Modifier.height(12.dp))
    val cbOn = status == "callback"
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(RoundedCornerShape(12.dp))
            .background(if (cbOn) IndigoL else IndigoL.copy(alpha = 0.10f))
            .clickable { onPick("callback") }.padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Default.CalendarMonth, null, tint = if (cbOn) Color.White else IndigoL, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Text(EXITS.first { it.first == "callback" }.second + " — pick a time",
            color = if (cbOn) Color.White else IndigoL, style = AppType.label, maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
    return
    }
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        EXITS.filter { it.first != "callback" }.forEach { (key, label) ->
            val on = status == key
            Box(
                Modifier.weight(1f).fillMaxHeight().heightIn(min = 44.dp).clip(RoundedCornerShape(12.dp))
                    .background(if (on) RedL else Color.Transparent)
                    .border(1.dp, RedL.copy(alpha = if (on) 1f else 0.35f), RoundedCornerShape(12.dp))
                    .clickable { onPick(key) }.padding(horizontal = 6.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                FitOneLine(
                    text = label,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (on) Color.White else RedL,
                    maxSize = 13.sp, minSize = 10.sp,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/**
 * Quick notes as a tidy two-column grid. The old free-flowing pills made a
 * ragged edge of different widths that the eye had to hunt along; equal cells
 * in two columns read like a list. Text wraps at spaces only (every word is
 * short), so nothing is cut and no word is split.
 */
@Composable
private fun QuickNoteChips(onPick: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        QUICK_NOTES.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { q ->
                    Box(
                        Modifier.weight(1f).fillMaxHeight().heightIn(min = 42.dp)
                            .clip(RoundedCornerShape(12.dp)).border(1.dp, Hair, RoundedCornerShape(12.dp))
                            .clickable { onPick(q) }.padding(horizontal = 10.dp, vertical = 8.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Text("+ $q", style = MaterialTheme.typography.labelMedium, color = Ink)
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun TempChips(selected: String, onPick: (String) -> Unit) {
    FlowRowTemps(selected, onPick)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlowRowTemps(selected: String, onPick: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        TEMPS.forEach { (key, label) ->
            val on = selected == key
            val tint = when (key) { "hot" -> RedL; "warm" -> AmberL; else -> ColdL }
            // Quiet chips: the colour is a dot, the selected one is the app's
            // blue. Red, amber and blue filled pills read as cartoonish.
            Row(
                Modifier.clip(RoundedCornerShape(10.dp))
                    .background(if (on) AppColors.IndigoSoft else AppColors.Surface)
                    .border(1.dp, if (on) AppColors.Indigo else AppColors.Border, RoundedCornerShape(10.dp))
                    .clickable { key?.let(onPick) }.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(tint))
                Spacer(Modifier.width(6.dp))
                Text(label, color = if (on) AppColors.Indigo else AppColors.TextPrimary, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** Voice-note card: idle → record; recording → live timer + Save / Discard. */
@Composable
private fun VoiceNoteCard(vm: MainViewModel, recording: Boolean, uploading: Boolean) {
    var seconds by remember { mutableStateOf(0) }
    LaunchedEffect(recording) { seconds = 0; while (recording) { kotlinx.coroutines.delay(1000); seconds++ } }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = Space.l).clip(Radii.card)
            .background(CardBg).padding(Space.m),
    ) {
        Text("VOICE NOTE", style = AppType.sectionLabel, color = AppColors.TextSecondary)
        Spacer(Modifier.height(10.dp))
        when {
            // Save stays locked until there is actually something to save. Reps
            // were losing takes after ~1.5s: the old Save button sat exactly
            // where the record button had been, so the second tap — the natural
            // "did that register?" tap — ended the note before a word was in it.
            recording -> Column {
                val canSave = seconds >= 3
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(RedL))
                    Spacer(Modifier.width(10.dp))
                    Text("Recording…  %d:%02d".format(seconds / 60, seconds % 60), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = RedL)
                    Spacer(Modifier.weight(1f))
                    Text("Discard", color = SubInk, style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { vm.cancelVoiceNote() }.padding(horizontal = 10.dp, vertical = 6.dp))
                    Spacer(Modifier.width(6.dp))
                    Box(
                        Modifier.clip(RoundedCornerShape(10.dp))
                            .background(if (canSave) GreenL else GreenL.copy(alpha = 0.25f))
                            .clickable(enabled = canSave) { vm.finishVoiceNote() }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text(
                            if (canSave) "✓ Save" else "Save in ${3 - seconds}s",
                            color = Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("Keep speaking — say what the customer told you. Save turns on after 3 seconds.",
                    style = MaterialTheme.typography.labelSmall, color = SubInk)
            }
            uploading -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text("Saving voice note…", style = MaterialTheme.typography.bodyMedium, color = Ink)
            }
            // One target, the whole row — and nothing on the right edge. The old
            // "▶" button lived there, looked like Play but started recording,
            // and was replaced by Save the instant it was tapped.
            else -> Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { vm.startVoiceNote() },
            ) {
                Box(Modifier.size(44.dp).clip(CircleShape).background(IndigoL), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Mic, "Record", tint = Color.White, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Record voice note", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = IndigoL)
                    Text("Tap and speak for a few seconds — AI writes the summary",
                        style = MaterialTheme.typography.labelSmall, color = SubInk, maxLines = 2)
                }
            }
        }
    }
}

// ---------------- Reused detail rows ----------------

/**
 * The sticky outcome bar: CALL → OUTCOME → NEXT ACTION, without scrolling.
 *
 * The lead page is eleven sections deep and the one thing a rep does after
 * every single call — record what happened — was buried in the fourth of them.
 * A rep who has just hung up should not have to go looking.
 *
 * IT IS SMALL WHEN THERE IS NOTHING TO ANSWER. Browsing a lead, this is one
 * 44dp row: Call · WhatsApp · Update, the same three buttons as the lead card
 * the rep already knows. The outcome strip appears only when a call has
 * actually ended without an outcome, and removes itself the moment one is
 * recorded. A bar that is always big is a bar that always steals a 4-inch
 * screen from the content it sits under.
 *
 * ONE TAP, OR TWO:
 *   Wrong number / No answer / Busy / Not interested → one tap, done. No answer
 *   and Busy book their own retry through the attempt ladder, so the next
 *   action needs no tap at all.
 *   Connected / Interested → the outcome SAVES on that first tap, then the
 *   strip asks for the next call. Walking away after tap one loses nothing.
 *
 * Wrong number is one tap and asks for nothing else. There is nothing for a
 * telecaller to record about a number that was never the customer's.
 *
 * NO RULES LIVE HERE. Every chip calls vm.disposeFromLead, which hands
 * straight to postCallDispose — the same code the post-call popup runs. Visit
 * and Call back open the dialogs this screen already had. Anything the strip
 * does not cover is one tap away on Update, which opens the full existing
 * sheet with its temperature, note and voice-note capture untouched.
 */
@Composable
private fun LeadActionBar(
    contact: Contact,
    /** Non-null when a call ended and no outcome was recorded for it. */
    pending: PendingUpdate?,
    /** "Talked 3m 20s · Today, 6:06 PM" — this lead's last call, if it was today. */
    callLine: String?,
    /** Missing file, failed harvest, or a speaker/mic fallback. Not an outcome chip. */
    recordingWarning: String?,
    onCall: () -> Unit,
    onWhatsApp: () -> Unit,
    onOpenUpdate: () -> Unit,
    onOutcome: (String) -> Unit,
    onBookCallback: () -> Unit,
    onBookVisit: () -> Unit,
    /** A visit day, already chosen. Writes site_visit and leaves this lead. */
    onBookVisitAt: (Long) -> Unit = {},
    onQuickCallback: (Long) -> Unit,
    /** "No next step" — she is done with this lead. */
    onDoneWithLead: () -> Unit = {},
    /** Why this lead is due, already computed. Null when there is nothing to say. */
    whyDue: String? = null,
    /** She promised a visit on a recorded call and there is still no day. */
    visitPromise: Boolean = false,
) {
    // Which half of the strip is showing. Keyed to the lead so opening another
    // one never inherits the last lead's half-finished answer.
    var askNext by remember(contact.id) { mutableStateOf(false) }
    var visitFirst by remember(contact.id) { mutableStateOf(false) }
    var callInstead by remember(contact.id) { mutableStateOf(false) }
    // The strip closes itself when the outcome lands: `pending` goes null the
    // moment postCallDispose clears it, and asking for a next step after the
    // rep has already booked one would be nagging.
    //
    // Keyed on the call's timestamp as well as the lead, so a SECOND call to
    // the same person re-opens it. Keyed on the lead alone, a rep who dismissed
    // the strip, rang again from the button right below it and hung up would
    // get no prompt at all — the one case where the page is guaranteed to be
    // the thing they are looking at.
    var dismissed by remember(contact.id, pending?.at) { mutableStateOf(false) }
    val stripOpen = !dismissed && (pending != null || askNext)

    Column(Modifier.fillMaxWidth()) {
        // AN OPAQUE TOOLBAR, NOT A FADE. The 20dp transparent-to-grey band
        // that used to sit here let the card underneath show through it, so
        // the "why due" line looked printed on top of "What to say" (the
        // founder's screenshot). iOS draws a solid bar with one hairline on
        // top; content scrolls under the hairline and never shows through.
        // The list's bottom padding is measured from this whole stack, so the
        // last card still ends above it.
        Box(Modifier.fillMaxWidth().height(1.dp).background(Hair))
        Column(
            Modifier.fillMaxWidth().background(ScreenBg)
                .padding(horizontal = Space.m).padding(top = Space.s, bottom = Space.s),
        ) {
            if (stripOpen) {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .background(AppColors.Surface)
                        .border(1.dp, AppColors.Border, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                ) {
                    Text(
                        when {
                            askNext && visitFirst && !callInstead -> "When is the site visit?"
                            askNext -> "Saved. When is the next call?"
                            pending?.connected == false -> "Nobody picked up — what now?"
                            else -> "What happened on the call?"
                        },
                        style = AppType.metaStrong, color = Ink, maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                    // The call itself, so the rep is not answering from memory.
                    callLine?.let {
                        Text(it, style = AppType.tag, color = SubInk, maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    }
                    recordingWarning?.let {
                        Spacer(Modifier.height(4.dp))
                        Text(it, style = AppType.tag, color = AmberL, maxLines = 3)
                    }
                    Spacer(Modifier.height(7.dp))
                    // Two across, same as the Update sheet. Five chips in one
                    // scrolling row hid the last ones past the edge of the
                    // phone. Every answer is on screen, and each tap target is
                    // half the row — a thumb can hit it without scrolling.
                    val chips: List<Triple<String, Color, () -> Unit>> = when {
                        askNext && visitFirst && !callInstead -> listOf(
                            Triple("Tomorrow 4 PM", PurpleL, {
                                dismissed = true; askNext = false
                                onBookVisitAt(visitTomorrow4pm())
                            }),
                            Triple("Sunday 11 AM", PurpleL, {
                                dismissed = true; askNext = false
                                onBookVisitAt(visitSunday11am())
                            }),
                            Triple("Other day", PurpleL, { dismissed = true; askNext = false; onBookVisit() }),
                            Triple("Call again instead", IndigoL, { callInstead = true }),
                        )
                        askNext -> listOf(
                            Triple("Book a visit", PurpleL, { dismissed = true; askNext = false; onBookVisit() }),
                            Triple("Tomorrow 11 AM", IndigoL, {
                                dismissed = true; askNext = false
                                onQuickCallback(
                                    java.time.ZonedDateTime.now().plusDays(1)
                                        .withHour(11).withMinute(0).withSecond(0)
                                        .toInstant().toEpochMilli(),
                                )
                            }),
                            Triple("Pick a time", IndigoL, { dismissed = true; askNext = false; onBookCallback() }),
                            Triple("No next step", SubInk, { dismissed = true; askNext = false; onDoneWithLead() }),
                        )
                        pending?.connected == false -> listOf(
                            // A call that never connected has no funnel stage to
                            // pick, so it is not offered one — the same rule the
                            // post-call sheet follows. These two book their own
                            // retry, which is why neither leads to the next step.
                            Triple("No answer", RedL, { onOutcome("no_answer") }),
                            Triple("Busy", AmberL, { onOutcome("busy") }),
                            Triple("Wrong number", RedL, { onOutcome("invalid") }),
                            Triple("Call back", IndigoL, { dismissed = true; onBookCallback() }),
                        )
                        else -> listOf(
                            Triple("Connected", GreenL, {
                                onOutcome("called"); askNext = true
                                visitFirst = visitPromise; callInstead = false
                            }),
                            Triple("Interested", GreenL, {
                                onOutcome("interested"); askNext = true
                                visitFirst = true; callInstead = false
                            }),
                            Triple("Site visit", PurpleL, { dismissed = true; onBookVisit() }),
                            Triple("Not interested", SubInk, { onOutcome("not_interested") }),
                            Triple("Wrong number", RedL, { onOutcome("invalid") }),
                        )
                    }
                    chips.chunked(2).forEach { pair ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            pair.forEach { (label, tint, onTap) ->
                                BarChip(label, tint, Modifier.weight(1f), onTap)
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            // Why she is on this lead, above the buttons. After an outcome the
            // next due lead opens here, and this line is how she knows why
            // without scrolling the page.
            if (!whyDue.isNullOrBlank()) {
                Text(
                    whyDue,
                    style = AppType.meta,
                    color = SubInk,
                    maxLines = 2,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
            }
            if (!stripOpen && !recordingWarning.isNullOrBlank()) {
                // The outcome strip closes once they answer. The missing file
                // does not. One line above Call, not a new sheet.
                Text(recordingWarning, style = AppType.tag, color = AmberL, maxLines = 3,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp))
                Spacer(Modifier.height(6.dp))
            }
            // Call and WhatsApp stay the primary actions, in reach at the bottom of
            // a long page instead of only at the top of it.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.weight(1.45f).height(44.dp).clip(RoundedCornerShape(10.dp))
                        .background(IndigoL).clickable { onCall() },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(Icons.Default.Call, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Call", color = Color.White, style = AppType.label, maxLines = 1)
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier.size(48.dp).clip(RoundedCornerShape(12.dp))
                        .background(AppColors.Surface)
                        .border(1.dp, AppColors.Border, RoundedCornerShape(12.dp))
                        .clickable { onWhatsApp() },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Default.Chat, contentDescription = "WhatsApp", tint = WhatsGreen, modifier = Modifier.size(18.dp)) }
                Spacer(Modifier.width(8.dp))
                // Everything the strip does not cover — temperature, a typed note, a
                // voice note — is behind this, in the sheet that already does it.
                val tint = if (pending != null && !stripOpen) AmberL else AppColors.TextPrimary
                Row(
                    Modifier.nudgeShake(pending != null && !stripOpen)
                        .weight(1f).height(48.dp).clip(RoundedCornerShape(12.dp))
                        .background(if (pending != null && !stripOpen) AmberL.copy(alpha = 0.14f) else AppColors.Surface)
                        .border(1.dp, if (pending != null && !stripOpen) AmberL else AppColors.Border, RoundedCornerShape(12.dp))
                        .clickable { onOpenUpdate() },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Text("Update", color = tint, style = AppType.label, maxLines = 1)
                }
            }
        }
    }
}

/** One answer in the outcome strip. Two share a row, so the whole set is on
 *  screen. The cell is the tap target — half the width, tall enough for a thumb. */
@Composable
private fun BarChip(label: String, tint: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .heightIn(min = 44.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(tint.copy(alpha = 0.12f))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = AppType.metaStrong,
            color = tint,
            maxLines = 2,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

/** Vertical detailed funnel (shown when "View All" is expanded): every stage on
 *  its own line, tap a done step to walk back, edit/cancel the site visit. */
@Composable
private fun FunnelStepper(contact: Contact, stages: List<LeadStage>, onSet: (String) -> Unit, onMoveBack: (String) -> Unit, onEditVisit: () -> Unit, onClearVisit: () -> Unit) {
    val idx = FUNNEL.indexOfFirst { it.key == contact.stage }
    Column(Modifier.fillMaxWidth()) {
        FUNNEL.forEachIndexed { i, step ->
            val done = idx > i
            val current = idx == i
            val stepColor = when { done -> GreenL; current -> PurpleL; else -> Hair }
            Row(
                Modifier.fillMaxWidth().then(
                    when {
                        step.settable && !current && !done -> Modifier.clip(RoundedCornerShape(10.dp)).clickable { onSet(step.key) }
                        done -> Modifier.clip(RoundedCornerShape(10.dp)).clickable { onMoveBack(step.key) }
                        else -> Modifier
                    },
                ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(26.dp).clip(CircleShape).background(if (done || current) stepColor else Hair), contentAlignment = Alignment.Center) {
                        Text(if (done) "✓" else "${i + 1}", color = if (done || current) Color.White else SubInk, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    }
                    if (i < FUNNEL.lastIndex) Box(Modifier.width(2.dp).height(14.dp).background(if (done) GreenL else Hair))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f).padding(bottom = if (i < FUNNEL.lastIndex) 12.dp else 0.dp)) {
                    Text(stageLabel(stages, step.key), style = if (current) AppType.rowTitle else AppType.bodyStrong,
                        color = when { current -> PurpleL; done -> Ink; else -> SubInk })
                    val sub = when (step.key) {
                        "site_visit" -> isoMs(contact.siteVisitAt)?.let { ms -> listOfNotNull(fmtWhen(ms), contact.siteVisitProject?.takeIf { it.isNotBlank() }).joinToString(" · ") }
                        "token_paid" -> contact.tokenAmount?.takeIf { it > 0 }?.let { "₹${if (it % 1.0 == 0.0) it.toLong() else it}" }
                        else -> null
                    }
                    sub?.let { Text(it, style = AppType.meta, color = SubInk) }
                }
                val hasVisit = step.key == "site_visit" && !contact.siteVisitAt.isNullOrBlank()
                when {
                    hasVisit -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.clip(Radii.tag).background(AppColors.IndigoSoft).clickable { onEditVisit() }.padding(horizontal = Space.m, vertical = Space.xs)) {
                            Text("Edit", color = PurpleL, style = AppType.tag)
                        }
                        Box(Modifier.size(24.dp).clip(CircleShape).background(RedL.copy(alpha = 0.12f)).clickable { onClearVisit() }, contentAlignment = Alignment.Center) {
                            Text("✕", color = RedL, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    current -> StatusTag("NOW", StatusTone(PurpleL, AppColors.IndigoSoft))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PickWhenDialog(title: String, visitMode: Boolean = false, onDismiss: () -> Unit, onPick: (Long) -> Unit) {
    val now = java.time.ZonedDateTime.now()
    fun at(days: Long, hour: Int) = now.plusDays(days).withHour(hour).withMinute(0).withSecond(0).toInstant().toEpochMilli()
    val options = if (visitMode) buildList {
        if (now.hour < 11) add("Today 11 AM" to at(0, 11))
        if (now.hour < 16) add("Today 4 PM" to at(0, 16))
        add("Tomorrow 11 AM" to at(1, 11))
        add("Tomorrow 4 PM" to at(1, 16))
        val toSunday = ((7 - now.dayOfWeek.value) % 7).let { if (it == 0) 7 else it }
        add("Sunday 11 AM" to at(toSunday.toLong(), 11))
    } else listOf(
        "In 1 hour" to now.plusHours(1).toInstant().toEpochMilli(),
        "In 3 hours" to now.plusHours(3).toInstant().toEpochMilli(),
        "Tomorrow 10 AM" to at(1, 10),
        "Tomorrow 4 PM" to at(1, 16),
        "In 2 days, 11 AM" to at(2, 11),
    )
    var showDate by remember { mutableStateOf(false) }
    var showTime by remember { mutableStateOf(false) }
    var pickedDate by remember { mutableStateOf<Long?>(null) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss, title = { Text(title) },
        text = {
            Column {
                options.forEach { (label, millis) ->
                    androidx.compose.material3.OutlinedButton(onClick = { onPick(millis) }, modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) { Text(label) }
                }
                androidx.compose.material3.Button(onClick = { showDate = true }, modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                    Icon(Icons.Default.CalendarMonth, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Pick a date & time")
                }
            }
        },
        confirmButton = {}, dismissButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
    if (showDate) {
        val dps = androidx.compose.material3.rememberDatePickerState(initialSelectedDateMillis = now.toInstant().toEpochMilli())
        androidx.compose.material3.DatePickerDialog(
            onDismissRequest = { showDate = false },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { pickedDate = dps.selectedDateMillis; showDate = false; showTime = true }) { Text("Next") } },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { showDate = false }) { Text("Cancel") } },
        ) { androidx.compose.material3.DatePicker(state = dps) }
    }
    if (showTime) {
        val tps = androidx.compose.material3.rememberTimePickerState(initialHour = 11, initialMinute = 0, is24Hour = false)
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showTime = false }, title = { Text("Pick a time") },
            text = { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { androidx.compose.material3.TimePicker(state = tps) } },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    val base = pickedDate ?: now.toInstant().toEpochMilli()
                    val day = java.time.Instant.ofEpochMilli(base).atZone(java.time.ZoneId.of("UTC")).toLocalDate()
                    val millis = day.atTime(tps.hour, tps.minute).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
                    showTime = false; onPick(millis)
                }) { Text("Set") }
            },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { showTime = false }) { Text("Back") } },
        )
    }
}

@Composable
private fun LeadCallRow(call: CallLog, playing: Boolean, onPlay: () -> Unit, onStop: () -> Unit) {
    // A ring-out with nothing to play (0s, or under 30s with no recording) is
    // still a row — the attempt happened and the count must stay true — but
    // it is drawn small and grey, so the calls where someone actually spoke
    // are the ones the eye lands on. Its warning, if any, is never dropped.
    val compact = call.durationSeconds == 0 ||
        (call.durationSeconds < 30 && call.recordingStatus != "ready")
    // Local time, not the first 16 characters of the server's UTC string —
    // that printed 08:02 for a call made at 1:32 PM.
    val whenText = isoMs(call.startedAt)?.let { fmtWhen(it) } ?: call.startedAt?.take(16)?.replace('T', ' ')
    val dir = if (call.direction == "incoming") "Incoming" else "Outgoing"
    val len = call.durationSeconds.let { if (it >= 60) "${it / 60}m ${it % 60}s" else "${it}s" }
    Column(Modifier.fillMaxWidth().padding(vertical = if (compact) 3.dp else 6.dp)) {
        if (compact) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(Hair))
                Spacer(Modifier.width(8.dp))
                Text("$dir · $len · no talk", style = AppType.tag, color = SubInk, maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                whenText?.let { Text(it, style = AppType.tag, color = SubInk, maxLines = 1) }
            }
        } else Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (call.direction == "incoming") "$dir" else "$dir", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = Ink)
            Spacer(Modifier.width(8.dp))
            Text(len, style = MaterialTheme.typography.labelSmall, color = SubInk)
            Spacer(Modifier.weight(1f))
            whenText?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = SubInk) }
        }
        val recordingNote = com.salesautocall.app.dialer.RecordingTruth.warningFor(call)
        if (recordingNote != null) {
            Spacer(Modifier.height(if (compact) 2.dp else 4.dp))
            Text(recordingNote, style = if (compact) AppType.tag else MaterialTheme.typography.labelMedium, color = AmberL,
                modifier = if (compact) Modifier.padding(start = 14.dp) else Modifier)
        }
        // A file the server already marked unfinished cannot play. Offering
        // Play on it is how a broken recording looked like a normal one.
        if (call.recordingStatus == "ready" && call.id != null && call.audioComplete != false) {
            // NOT MY CALL, NOT MY RECORDING — and say so instead of offering a
            // Play button that will only refuse. AudioPlayer enforces the same
            // rules again; this is here so the rep is never invited to tap it.
            //
            // off_crm is checked even on a lead's own page. "This list is this
            // lead's calls, so nothing off-CRM reaches it" was the reasoning for
            // dropping it, and the database disagrees: calls carrying off_crm
            // true whose number matches a lead exist, 39 of them with audio.
            // The flag is on the row; there is no reason to reason about it.
            val mineToHear = !call.offCrm && Repository.currentUserId()
                ?.takeIf { it.isNotBlank() } == call.salespersonId
            when {
                call.offCrm -> {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "This number is not a lead — its recording does not open in the app",
                        style = MaterialTheme.typography.labelMedium, color = SubInk,
                    )
                }
                !mineToHear -> {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Recording opens only for the telecaller who made this call",
                        style = MaterialTheme.typography.labelMedium, color = SubInk,
                    )
                }
                playing -> AudioPlayer(
                    callLogId = call.id,
                    callOwnerId = call.salespersonId,
                    offCrm = call.offCrm,
                    modifier = Modifier.fillMaxWidth(),
                )
                else -> {
                    Spacer(Modifier.height(6.dp))
                    Box(Modifier.clip(RoundedCornerShape(10.dp)).background(IndigoL.copy(alpha = 0.12f)).clickable { onPlay() }.padding(horizontal = 12.dp, vertical = 6.dp)) {
                        Text("▶ Play recording", style = MaterialTheme.typography.labelMedium, color = IndigoL)
                    }
                }
            }
        }
        if (!call.summary.isNullOrBlank()) {
            Spacer(Modifier.height(if (compact) 2.dp else 6.dp))
            Text(call.summary!!, style = if (compact) AppType.tag else MaterialTheme.typography.bodySmall, color = SubInk,
                modifier = if (compact) Modifier.padding(start = 14.dp) else Modifier)
        }
        Spacer(Modifier.height(if (compact) 3.dp else 4.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Hair.copy(alpha = if (compact) 0.5f else 1f)))
    }
}

@Composable
private fun JourneyRow(atIso: String?, type: String, text: String, last: Boolean) {
    val tint = when (type) {
        "created" -> GreenL
        "status" -> IndigoL
        "temperature" -> AmberL
        "note" -> SubInk
        "budget" -> GreenL
        "site_visit" -> PurpleL
        "follow_up" -> JadeL
        "call" -> GreenL
        // Observed from the rep's own WhatsApp — migration 0168. Without this
        // it fell through to the generic note colour, which reads as "someone
        // edited something" for the one activity a buyer actually received.
        "whatsapp" -> GreenL
        else -> SubInk
    }
    Row(Modifier.fillMaxWidth()) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(tint))
            }
            if (!last) Box(Modifier.width(2.dp).height(24.dp).background(Hair))
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.padding(bottom = 8.dp)) {
            Text(text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = Ink)
            isoMs(atIso)?.let { Text(fmtWhen(it), style = MaterialTheme.typography.labelSmall, color = SubInk) }
        }
    }
}

@Composable
private fun VoiceNoteRow(
    n: com.salesautocall.app.data.LeadVoiceNote, playing: Boolean, onPlay: () -> Unit, onStop: () -> Unit,
    onRefreshAi: () -> Unit, onApplyDisposition: (String) -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(Radii.card)
            .background(CardBg).padding(Space.m),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(38.dp).clip(CircleShape).background(if (playing) RedL else IndigoL).clickable { if (playing) onStop() else onPlay() }, contentAlignment = Alignment.Center) {
                Text(if (playing) "⏸" else "▶", color = Color.White, fontSize = 15.sp)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("${n.durationSeconds}s voice note", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = Ink)
                val meta = buildString {
                    n.actorName?.takeIf { it.isNotBlank() }?.let { append(it) }
                    isoMs(n.createdAt)?.let { if (isNotEmpty()) append(" · "); append(fmtWhen(it)) }
                }
                if (meta.isNotBlank()) Text(meta, style = MaterialTheme.typography.labelSmall, color = SubInk)
            }
        }
        when (n.aiStatus) {
            "ready" -> {
                if (!n.summary.isNullOrBlank()) { Spacer(Modifier.height(8.dp)); Text(n.summary!!, style = MaterialTheme.typography.bodySmall, color = Ink) }
                n.suggestedDisposition?.takeIf { it.isNotBlank() }?.let { d ->
                    val label = SETTABLE.firstOrNull { it.first == d }?.second ?: d
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("AI suggests:", style = MaterialTheme.typography.labelSmall, color = SubInk)
                        Spacer(Modifier.width(6.dp))
                        Box(Modifier.clip(RoundedCornerShape(10.dp)).background(IndigoL.copy(alpha = 0.14f)).clickable { onApplyDisposition(d) }.padding(horizontal = 10.dp, vertical = 4.dp)) {
                            Text("$label — Apply", style = MaterialTheme.typography.labelMedium, color = IndigoL, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
            "failed" -> { Spacer(Modifier.height(6.dp)); Text("AI summary failed — audio saved, admin can still listen.", style = MaterialTheme.typography.labelSmall, color = SubInk) }
            else -> {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { onRefreshAi() }) {
                    CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 2.dp, color = IndigoL)
                    Spacer(Modifier.width(6.dp))
                    Text("Writing the summary… tap to refresh", style = MaterialTheme.typography.labelSmall, color = SubInk)
                }
            }
        }
    }
}

private fun openWhatsAppLocal(context: android.content.Context, phone: String, message: String? = null) {
    com.salesautocall.app.data.WhatsAppLauncher.open(context, phone, message)
}

/** Simple Indian English opener — same text as the one in TelecallerScreens.
 *  [speaksAs] stays on the signature so the call site is unchanged; English
 *  does not inflect the first person, so the gendered Hindi conjugation this
 *  used to need is gone. */
private fun waTemplateLocal(name: String?, project: String?, agent: String?, company: String?, speaksAs: String? = null): String {
    val hi = name?.trim()?.takeIf { it.isNotBlank() }?.let { "Namaste $it ji," } ?: "Namaste,"
    val who = agent?.trim()?.ifBlank { null } ?: "your property advisor"
    val co = company?.trim()?.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
    val ref = project?.trim()?.takeIf { it.isNotBlank() }?.let { " You had enquired about $it." }
        ?: " This is regarding your property enquiry."
    return "$hi I am $who$co.$ref " +
        "I would like to share the details and our best offer — can we talk now?"
}

/** A clean, professional site-visit confirmation for the buyer's WhatsApp. */
private fun visitConfirmationMessage(contact: Contact, whenLabel: String, agent: String?, company: String?): String {
    val hi = contact.name?.trim()?.takeIf { it.isNotBlank() }?.let { "Namaste $it ji 🙏" } ?: "Namaste 🙏"
    val project = contact.siteVisitProject?.trim()?.takeIf { it.isNotBlank() }
    val sign = listOfNotNull(agent?.trim()?.takeIf { it.isNotBlank() }, company?.trim()?.takeIf { it.isNotBlank() })
        .joinToString(" · ").ifBlank { "Your property advisor" }
    return buildString {
        append("$hi\n\n")
        append("Aapki *site visit confirm* ho gayi hai:\n")
        project?.let { append("🏠 $it\n") }
        append("📅 $whenLabel\n\n")
        append("Hum aapka wahan intezaar karenge. Koi badlav ho to please bata dijiyega.\n\n")
        append("— $sign")
    }
}


// ---------------- Lead detail D: the combined activity timeline ----------------

private enum class TlKind { CALL, WHATSAPP, NOTE, VISIT, OTHER }

private data class TlItem(val atMs: Long?, val kind: TlKind, val title: String, val detail: String?, val call: CallLog? = null)

/** Builds the timeline from data the page already loads — nothing new is fetched. */
private fun buildTimeline(contact: Contact, calls: List<CallLog>, activities: List<com.salesautocall.app.data.LeadActivity>): List<TlItem> {
    val out = ArrayList<TlItem>()
    calls.forEach { c -> out += TlItem(isoMs(c.startedAt), TlKind.CALL, "", null, call = c) }
    activities.forEach { a ->
        val kind = when (a.type) {
            "whatsapp" -> TlKind.WHATSAPP
            "note" -> TlKind.NOTE
            "site_visit" -> TlKind.VISIT
            // A "call" activity is the same call the call log already shows.
            "call" -> return@forEach
            else -> TlKind.OTHER
        }
        val who = a.actorName?.takeIf { it.isNotBlank() }
        out += TlItem(isoMs(a.createdAt), kind, a.detail, who)
    }
    contact.siteVisitArrivedAt?.let { out += TlItem(isoMs(it), TlKind.VISIT, "Arrived on site", contact.siteVisitProject) }
    contact.siteVisitAt?.let { iso ->
        val ms = isoMs(iso)
        if (ms != null && ms > System.currentTimeMillis()) out += TlItem(ms, TlKind.VISIT, "Site visit booked", contact.siteVisitProject)
    }
    contact.createdAt?.let { out += TlItem(isoMs(it), TlKind.OTHER, "Lead added", null) }
    out.sortByDescending { it.atMs ?: Long.MIN_VALUE }
    // Saved notes carry no time of their own; they sit at the end, as written.
    contact.notes?.lines()?.map { it.trim() }?.filter { it.isNotEmpty() }?.forEach {
        out += TlItem(null, TlKind.NOTE, "Note", it)
    }
    return out
}

@Composable
private fun LeadTimeline(
    contact: Contact,
    calls: List<CallLog>,
    activities: List<com.salesautocall.app.data.LeadActivity>,
    loading: Boolean,
    callsFailed: Boolean,
    playingCallId: String?,
    onPlay: (String) -> Unit,
    onStop: () -> Unit,
    onAddNote: () -> Unit,
) {
    var filter by rememberSaveable { mutableStateOf("All") }
    val all = remember(contact, calls, activities) { buildTimeline(contact, calls, activities) }
    val shown = when (filter) {
        "Calls" -> all.filter { it.kind == TlKind.CALL }
        "WhatsApp" -> all.filter { it.kind == TlKind.WHATSAPP }
        "Notes" -> all.filter { it.kind == TlKind.NOTE }
        "Visits" -> all.filter { it.kind == TlKind.VISIT }
        else -> all
    }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = Space.l), verticalAlignment = Alignment.CenterVertically) {
            Text("ACTIVITY", style = AppType.sectionLabel, color = SubInk, modifier = Modifier.weight(1f))
            Text("Add note", style = AppType.label, color = AppColors.Indigo,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onAddNote() }.padding(horizontal = 4.dp, vertical = 4.dp))
        }
        Spacer(Modifier.height(Space.s))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Space.l),
            horizontalArrangement = Arrangement.spacedBy(Space.s),
        ) {
            listOf("All", "Calls", "WhatsApp", "Notes", "Visits").forEach { f ->
                val on = f == filter
                Box(
                    Modifier.heightIn(min = 32.dp).clip(Radii.chip)
                        .background(if (on) Ink else CardBg)
                        .clickable { filter = f }.padding(horizontal = 12.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(f, style = AppType.metaStrong, color = if (on) Color.White else Ink) }
            }
        }
        Spacer(Modifier.height(Space.s))
        Column(
            Modifier.fillMaxWidth().padding(horizontal = Space.l).clip(Radii.card).background(CardBg)
                .padding(horizontal = Space.l, vertical = Space.s),
        ) {
            if ((filter == "All" || filter == "Calls") && loading && calls.isEmpty()) {
                Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
            if ((filter == "All" || filter == "Calls") && callsFailed) {
                Text("Could not load this lead's calls. Pull down to try again.", style = AppType.meta, color = AmberL,
                    modifier = Modifier.padding(vertical = Space.s))
            }
            if (shown.isEmpty()) {
                Text(
                    when (filter) {
                        "Calls" -> if (callsFailed) "" else "No calls logged for this lead yet."
                        "WhatsApp" -> "No WhatsApp messages logged yet."
                        "Notes" -> "No notes yet. Tap Add note to record one."
                        "Visits" -> "No site visit yet."
                        else -> "Updates you make will show here with date & time."
                    },
                    style = AppType.meta, color = SubInk, modifier = Modifier.padding(vertical = Space.m),
                )
            }
            shown.forEachIndexed { i, it ->
                if (i > 0) Box(Modifier.fillMaxWidth().padding(start = 28.dp).height(0.5.dp).background(AppColors.Separator))
                val c = it.call
                if (c != null) {
                    LeadCallRow(c, playing = c.id != null && c.id == playingCallId,
                        onPlay = { c.id?.let(onPlay) }, onStop = onStop)
                } else {
                    Row(Modifier.fillMaxWidth().padding(vertical = Space.m), verticalAlignment = Alignment.Top) {
                        Icon(
                            when (it.kind) {
                                TlKind.WHATSAPP -> Icons.Default.Chat
                                TlKind.NOTE -> Icons.Default.Edit
                                TlKind.VISIT -> Icons.Default.LocationOn
                                else -> Icons.Default.Info
                            },
                            contentDescription = null, tint = com.salesautocall.app.ui.design.Brand.Ink,
                            modifier = Modifier.padding(top = 2.dp).size(16.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Row {
                                Text(it.title, style = AppType.label, color = Ink, maxLines = 2, modifier = Modifier.weight(1f))
                                it.atMs?.let { ms -> Text(fmtWhen(ms), style = AppType.meta, color = SubInk, maxLines = 1) }
                            }
                            it.detail?.takeIf { d -> d.isNotBlank() }?.let { d -> Text(d, style = AppType.meta, color = SubInk) }
                        }
                    }
                }
            }
        }
    }
}
