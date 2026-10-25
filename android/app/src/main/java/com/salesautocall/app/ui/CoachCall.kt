package com.salesautocall.app.ui

import android.media.RingtoneManager
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.salesautocall.app.ui.design.AppColors
import com.salesautocall.app.ui.design.AppType
import com.salesautocall.app.ui.design.CoachCharacter
import com.salesautocall.app.ui.design.CoachMood
import com.salesautocall.app.ui.design.Radii
import com.salesautocall.app.ui.design.Space
import kotlinx.coroutines.delay

// ════════════════════════════════════════════════════════════
//  THE COACH CALLS TWICE A DAY
// ════════════════════════════════════════════════════════════
//
// The founder: the coach should work on every telecaller's app "as a project
// manager" — a call first thing in the morning, the way big companies start
// the day, and one at about 4:30 to keep her on track.
//
// Both calls are prompts of the ONE assistant engine (tickAssistant), so they
// keep its rules: one prompt on screen, working hours, never over a call, the
// dialler or a sheet, once a day each. They ring; nothing is said until she
// answers. Every line is built here from her own plan (rep_plan(), the lists
// Home and her WhatsApp show), her own numbers, and what the coach remembers
// about her (rep-coach: her focus for the week, and one lesson a day from her
// team's calls). Nothing is invented, and no model writes the script.
//
//   Morning (9 AM to noon): how last week's focus went (on the day a new one
//     starts), today's visits, buyers waiting for her reply, what she promised,
//     messages already written, Call now and her target, her focus for the
//     week, one lesson from the team's calls. Then "start" opens her first
//     lead, or she asks anything.
//   4:30 check-in (until the day review): calls so far against the target,
//     promises still open, tomorrow's visits, buyers still waiting, her focus.
//     Then the visits waiting on an outcome, asked one by one, by voice.
//
// It looks like a call because it is one: the phone's own dark call surface
// (AppColors.Call), the dialler's green to answer and red to decline, and the
// agenda on screen before she picks up, so she knows what the minute is for.

/** What a coach call can say. All of it comes from data the phone already has. */
internal data class CallFacts(
    val firstName: String?,
    /** Visits still to come today, in order: who, and when ("11 AM"). */
    val visitsToday: List<Pair<String, String>>,
    val visitsTomorrow: Int,
    /** Buyers who wrote on WhatsApp and are waiting for her reply. */
    val waiting: List<String>,
    /** People she promised something to, with the first thing promised. */
    val promises: List<Pair<String, String?>>,
    val promisePeople: Int,
    val drafts: Int,
    val callNow: Int,
    val callsToday: Int,
    val connectedToday: Int,
    val goal: Int,
    /** Visits whose day passed with no outcome. The check-in walks through them. */
    val pendingVisits: Int,
    val tip: String?,
    /** Her one habit for the week, and the words to say (rep-persona, from her calls). */
    val focus: String? = null,
    val focusSay: String? = null,
    /** True on the day a new focus starts. */
    val focusNew: Boolean = false,
    /** Last week's habit, and what her calls showed: "better", "same" or "not_seen". */
    val lastFocus: Pair<String, String>? = null,
    /** One lesson from the team's own calls: what buyers say, and what moved them forward. */
    val learned: Pair<String, String>? = null,
)

/** What one line of a call is about. Each is drawn with its own icon. */
enum class CallTopic { Hello, LastFocus, Visits, Waiting, Promises, Drafts, CallNow, Progress, Tomorrow, Pending, Focus, Learned, Tip, Ask }

/** One line of a coach call: said out loud, and shown on screen. */
data class CallLine(val topic: CallTopic, val text: String)

private fun count(n: Int, one: String, many: String) = if (n == 1) "1 $one" else "$n $many"

/** A sentence that ends once: "Fix the day" → "Fix the day.", "Which day?" stays. */
private fun end(s: String): String = s.trim().let { if (it.isEmpty() || it.last() in ".!?") it else "$it." }

/** The closing line of the morning call, and the line she is answering. */
internal const val MORNING_ASK = "Say start, and I will open your first lead. Or ask me anything."
internal const val EVENING_ASK = "Say start to open your next lead, or ask me anything."

internal fun eveningVisitsAsk(n: Int) =
    "${count(n, "visit is", "visits are")} waiting for an outcome. Shall we do ${if (n == 1) "it" else "them"} now? Say yes, or say no."

internal fun morningLines(f: CallFacts): List<CallLine> = buildList {
    add(CallLine(CallTopic.Hello, if (f.firstName != null) "Good morning, ${f.firstName}. Here is your plan for today." else "Good morning. Here is your plan for today."))
    // Only on the morning a new focus starts, and only when her calls could tell.
    if (f.focusNew) f.lastFocus?.let { (habit, result) ->
        when (result) {
            "better" -> add(CallLine(CallTopic.LastFocus, "Last week you worked on this: ${end(habit)} Your calls show you got better at it. Well done."))
            "same" -> add(CallLine(CallTopic.LastFocus, "Last week you worked on this: ${end(habit)} Your calls show it still needs work, so keep at it."))
            // "not_seen": her calls could not tell, so the coach does not pretend to know.
            else -> Unit
        }
    }
    f.visitsToday.firstOrNull()?.let { (who, at) ->
        add(CallLine(CallTopic.Visits, "You have ${count(f.visitsToday.size, "site visit", "site visits")} today. The first is $who at $at. Call to confirm it."))
    }
    f.waiting.firstOrNull()?.let { who ->
        add(
            CallLine(
                CallTopic.Waiting,
                if (f.waiting.size == 1) "$who wrote to you on WhatsApp and is waiting. Reply first."
                else "${f.waiting.size} buyers wrote to you on WhatsApp and are waiting. Reply to $who first.",
            ),
        )
    }
    f.promises.firstOrNull()?.let { (who, what) ->
        add(CallLine(CallTopic.Promises, "You promised something to ${count(f.promisePeople, "person", "people")}. Start with $who${what?.let { ": $it" } ?: ""}."))
    }
    if (f.drafts > 0) {
        add(
            CallLine(
                CallTopic.Drafts,
                if (f.drafts == 1) "1 WhatsApp is already written for you. Check it and send it."
                else "${f.drafts} WhatsApps are already written for you. Check them and send them.",
            ),
        )
    }
    add(
        CallLine(
            CallTopic.CallNow,
            if (f.callNow > 0) "${count(f.callNow, "person is", "people are")} in Call now. Your target today is ${f.goal} calls."
            else "Your target today is ${f.goal} calls.",
        ),
    )
    // Her focus is the tip aimed at her. With one, the general tip would only repeat it.
    val focus = f.focus?.trim()?.takeIf { it.isNotEmpty() }
    if (focus != null) {
        val say = f.focusSay?.trim()?.takeIf { it.isNotEmpty() }?.let { " Try saying: ${end(it)}" } ?: ""
        add(CallLine(CallTopic.Focus, "${if (f.focusNew) "Your new focus this week" else "Your focus this week"}: ${end(focus)}$say"))
    } else {
        f.tip?.trim()?.takeIf { it.isNotEmpty() }?.let { add(CallLine(CallTopic.Tip, "One tip: ${it.trimEnd('.')}.")) }
    }
    f.learned?.let { (buyer, reply) ->
        add(CallLine(CallTopic.Learned, "When a buyer says \"${buyer.trim().trimEnd('.')}\", here is what worked on your team's calls. ${end(reply)}"))
    }
    add(CallLine(CallTopic.Ask, MORNING_ASK))
}

internal fun eveningLines(f: CallFacts): List<CallLine> = buildList {
    add(CallLine(CallTopic.Hello, if (f.firstName != null) "Hi ${f.firstName}, quick check-in." else "Hi, quick check-in."))
    add(CallLine(CallTopic.Progress, "So far today: ${count(f.callsToday, "call", "calls")}, ${f.connectedToday} talked."))
    val left = f.goal - f.callsToday
    add(CallLine(CallTopic.Progress, if (left > 0) "$left more to reach your target of ${f.goal} calls. You still have time." else "You crossed your target of ${f.goal} calls. Well done."))
    f.promises.firstOrNull()?.let { (who, what) ->
        add(CallLine(CallTopic.Promises, "${count(f.promisePeople, "person is", "people are")} still waiting for what you promised. First: $who${what?.let { ", $it" } ?: ""}."))
    }
    f.visitsToday.firstOrNull()?.let { (who, at) -> add(CallLine(CallTopic.Visits, "$who is coming for a site visit at $at. Call to confirm.")) }
    if (f.visitsTomorrow > 0) add(CallLine(CallTopic.Tomorrow, "${count(f.visitsTomorrow, "site visit", "site visits")} tomorrow. Call them this evening to confirm."))
    f.waiting.firstOrNull()?.let { who ->
        add(
            CallLine(
                CallTopic.Waiting,
                if (f.waiting.size == 1) "$who is still waiting for your reply on WhatsApp."
                else "${f.waiting.size} buyers are still waiting for your reply on WhatsApp.",
            ),
        )
    }
    f.focus?.trim()?.takeIf { it.isNotEmpty() }?.let { add(CallLine(CallTopic.Focus, "Remember your focus: ${end(it)}")) }
    add(if (f.pendingVisits > 0) CallLine(CallTopic.Pending, eveningVisitsAsk(f.pendingVisits)) else CallLine(CallTopic.Ask, EVENING_ASK))
}

internal fun morningScript(f: CallFacts): String = morningLines(f).joinToString("\n") { it.text }
internal fun eveningScript(f: CallFacts): String = eveningLines(f).joinToString("\n") { it.text }

/**
 * What the call is about, before she answers: a few short rows, the most
 * useful first. Not the call itself; a reason to pick it up.
 */
internal fun callAgenda(f: CallFacts, morning: Boolean): List<CallLine> = buildList {
    val focus = f.focus?.trim()?.trimEnd('.')?.takeIf { it.isNotEmpty() }
    val promised = f.promisePeople > 0 && f.promises.isNotEmpty()
    if (morning) {
        f.visitsToday.firstOrNull()?.let { (_, at) -> add(CallLine(CallTopic.Visits, "${count(f.visitsToday.size, "site visit", "site visits")} today, first at $at")) }
        if (f.waiting.isNotEmpty()) add(CallLine(CallTopic.Waiting, "${count(f.waiting.size, "buyer", "buyers")} waiting for your reply"))
        if (promised) add(CallLine(CallTopic.Promises, "Promised to ${count(f.promisePeople, "person", "people")}"))
        focus?.let { add(CallLine(CallTopic.Focus, "Your focus: $it")) }
        add(CallLine(CallTopic.CallNow, if (f.callNow > 0) "${f.callNow} in Call now, target ${f.goal} calls" else "Target today: ${f.goal} calls"))
        if (f.drafts > 0) add(CallLine(CallTopic.Drafts, "${count(f.drafts, "WhatsApp", "WhatsApps")} ready to send"))
        f.learned?.let { (buyer, _) -> add(CallLine(CallTopic.Learned, "What works when buyers say \"${buyer.trim().trimEnd('.')}\"")) }
    } else {
        add(CallLine(CallTopic.Progress, "${f.callsToday} of ${f.goal} calls, ${f.connectedToday} talked"))
        if (f.pendingVisits > 0) add(CallLine(CallTopic.Pending, "${count(f.pendingVisits, "visit needs", "visits need")} an outcome"))
        if (promised) add(CallLine(CallTopic.Promises, "Promised to ${count(f.promisePeople, "person", "people")}"))
        if (f.visitsTomorrow > 0) add(CallLine(CallTopic.Tomorrow, "${count(f.visitsTomorrow, "site visit", "site visits")} tomorrow"))
        if (f.waiting.isNotEmpty()) add(CallLine(CallTopic.Waiting, "${count(f.waiting.size, "buyer", "buyers")} waiting for your reply"))
        focus?.let { add(CallLine(CallTopic.Focus, "Your focus: $it")) }
    }
}.take(5)

private fun topicIcon(t: CallTopic): ImageVector = when (t) {
    CallTopic.Hello, CallTopic.Ask -> Icons.Outlined.Schedule
    CallTopic.LastFocus -> Icons.Outlined.Star
    CallTopic.Visits -> Icons.Outlined.LocationOn
    CallTopic.Waiting -> Icons.Outlined.ChatBubbleOutline
    CallTopic.Promises -> Icons.Outlined.CheckCircle
    CallTopic.Drafts -> Icons.AutoMirrored.Filled.Send
    CallTopic.CallNow -> Icons.Filled.Call
    CallTopic.Progress -> Icons.Outlined.BarChart
    CallTopic.Tomorrow -> Icons.Outlined.CalendarMonth
    CallTopic.Pending -> Icons.AutoMirrored.Outlined.HelpOutline
    CallTopic.Focus -> Icons.Outlined.Flag
    CallTopic.Learned -> Icons.Outlined.Lightbulb
    CallTopic.Tip -> Icons.Outlined.AutoAwesome
}

/** The call's rows, an icon and a line each. Used on the call screen and in the talk sheet. */
@Composable
internal fun CallAgendaRows(rows: List<CallLine>, text: Color, icon: Color, maxLines: Int = 2) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.m)) {
        rows.forEach { r ->
            Row(verticalAlignment = Alignment.Top) {
                Icon(topicIcon(r.topic), contentDescription = null, tint = icon, modifier = Modifier.padding(top = 2.dp).size(18.dp))
                Spacer(Modifier.width(Space.m))
                Text(r.text, style = AppType.callout, color = text, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/**
 * The call ringing: Answer, Read instead, or Not now.
 *
 * Read instead is for a noisy room, or a rep who would rather read: the same
 * words, on screen. Not now is a dismissal like any other prompt's, and the
 * call does not ring again today.
 */
@Composable
internal fun CoachCallPrompt(vm: MainViewModel, ask: AssistantAsk) {
    val context = LocalContext.current
    val view = LocalView.current
    val app by vm.state.collectAsState()
    val morning = ask.kind == "morning_call"
    var reading by remember(ask.key) { mutableStateOf(false) }
    // Her plan is refreshed while it rings, so the rows follow it.
    val agenda = remember(app.dayPlan, app.coachPanel, app.pendingVisits, app.todayCalls) { vm.coachCallAgenda() }

    // One ring on the notification sound, and two buzzes, so it is felt like a
    // call. A phone on silent, or with touch feedback off, stays quiet.
    LaunchedEffect(ask.key) {
        runCatching {
            RingtoneManager.getRingtone(context, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))?.play()
        }
        repeat(2) {
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            delay(450)
        }
    }

    Dialog(
        onDismissRequest = { if (reading) vm.coachCallReadDone(openFirst = false) else vm.assistantDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(Modifier.fillMaxSize().background(AppColors.Call.Bg)) {
            if (reading) {
                CoachCallReading(
                    morning = morning,
                    lines = vm.coachCallLines(),
                    canOpenFirst = vm.coachCallHasFirstLead(),
                    onOpenFirst = { vm.coachCallReadDone(openFirst = true) },
                    onDone = { vm.coachCallReadDone(openFirst = false) },
                )
            } else {
                CoachCallRinging(
                    morning = morning,
                    agenda = agenda,
                    onAnswer = { vm.coachCallAnswer() },
                    onRead = { reading = true },
                    onDecline = { vm.assistantDismiss() },
                )
            }
        }
    }
}

@Composable
private fun CoachCallRinging(
    morning: Boolean,
    agenda: List<CallLine>,
    onAnswer: () -> Unit,
    onRead: () -> Unit,
    onDecline: () -> Unit,
) {
    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(40.dp))
        Text(if (morning) "Morning plan" else "4:30 check-in", style = AppType.subhead, color = AppColors.Call.TextSecondary)
        Spacer(Modifier.height(20.dp))
        RingingCoach()
        Spacer(Modifier.height(16.dp))
        Text("Your coach", style = AppType.title2, color = AppColors.Call.TextPrimary)
        Spacer(Modifier.height(4.dp))
        Text("Calling · about 1 minute", style = AppType.subhead, color = AppColors.Call.TextSecondary)
        Spacer(Modifier.height(24.dp))

        // The rows scroll on a small phone instead of pushing the buttons off it.
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (agenda.isNotEmpty()) {
                Column(
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                        .clip(Radii.hero).background(AppColors.Call.BgElevated)
                        .border(1.dp, AppColors.Call.Hairline, Radii.hero)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    Text("On this call", style = AppType.footnote, color = AppColors.Call.TextTertiary)
                    Spacer(Modifier.height(Space.m))
                    CallAgendaRows(agenda, text = AppColors.Call.TextPrimary, icon = AppColors.Call.TextSecondary)
                }
            }
        }

        Spacer(Modifier.height(20.dp))
        // The phone's own incoming-call layout: the small choice above, decline
        // and answer below, red on the left and green on the right.
        CallToggle("Read instead", Icons.AutoMirrored.Outlined.List, active = false, onClick = onRead)
        Spacer(Modifier.height(24.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            CallChoice("Not now", Icons.Filled.CallEnd, AppColors.Call.End, pulse = false, onClick = onDecline)
            CallChoice("Answer", Icons.Filled.Call, AppColors.Call.Accept, pulse = true, onClick = onAnswer)
        }
        Spacer(Modifier.height(40.dp))
    }
}

/** The coach in its badge, with rings going out from it while it rings. Flat strokes, no glow. */
@Composable
private fun RingingCoach() {
    val t = rememberInfiniteTransition(label = "ring")
    val p by t.animateFloat(0f, 1f, infiniteRepeatable(tween(2000, easing = LinearEasing)), label = "ring")
    val ring = AppColors.Call.TextSecondary
    Box(Modifier.size(152.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val outer = size.minDimension / 2f
            val inner = outer * 0.62f
            for (k in 0..1) {
                val q = (p + k * 0.5f) % 1f
                drawCircle(
                    color = ring.copy(alpha = 0.45f * (1f - q)),
                    radius = inner + (outer - inner) * q,
                    style = Stroke(width = 1.5.dp.toPx()),
                )
            }
        }
        CoachCharacter(size = 92.dp, mood = CoachMood.Wave)
    }
}

/** A round call button with its word under it. Answer breathes, the way a ringing phone's does. */
@Composable
private fun CallChoice(label: String, icon: ImageVector, color: Color, pulse: Boolean, onClick: () -> Unit) {
    val t = rememberInfiniteTransition(label = "answer")
    val s by t.animateFloat(1f, if (pulse) 1.07f else 1f, infiniteRepeatable(tween(850, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "answer")
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.graphicsLayer { scaleX = s; scaleY = s }) {
            RoundCallButton(icon, color, onClick = onClick)
        }
        Spacer(Modifier.height(10.dp))
        Text(label, style = AppType.subhead, color = AppColors.Call.TextPrimary)
    }
}

/** Read instead: the same words, on screen, a row each. */
@Composable
private fun CoachCallReading(
    morning: Boolean,
    lines: List<CallLine>,
    canOpenFirst: Boolean,
    onOpenFirst: () -> Unit,
    onDone: () -> Unit,
) {
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(28.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            CoachCharacter(size = 44.dp, mood = CoachMood.Idle)
            Spacer(Modifier.width(Space.m))
            Column {
                Text(if (morning) "Your plan for today" else "Your 4:30 check-in", style = AppType.title3, color = AppColors.Call.TextPrimary)
                Text("From your coach", style = AppType.footnote, color = AppColors.Call.TextSecondary)
            }
        }
        Spacer(Modifier.height(20.dp))
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                .clip(Radii.hero).background(AppColors.Call.BgElevated)
                .border(1.dp, AppColors.Call.Hairline, Radii.hero),
        ) {
            lines.forEachIndexed { i, r ->
                if (i > 0) HorizontalDivider(color = AppColors.Call.Hairline, modifier = Modifier.padding(start = 46.dp))
                Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.Top) {
                    Icon(topicIcon(r.topic), contentDescription = null, tint = AppColors.Call.TextSecondary, modifier = Modifier.padding(top = 2.dp).size(18.dp))
                    Spacer(Modifier.width(Space.m))
                    Text(r.text, style = AppType.callout, color = AppColors.Call.TextPrimary)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        if (canOpenFirst) {
            Button(
                onClick = onOpenFirst,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = Radii.control,
                colors = ButtonDefaults.buttonColors(containerColor = AppColors.Call.ControlActive, contentColor = AppColors.OnIndigo),
            ) { Text("Open my first lead", style = AppType.headline) }
        }
        TextButton(onClick = onDone, modifier = Modifier.fillMaxWidth()) {
            Text("Done", style = AppType.headline, color = AppColors.Call.TextSecondary)
        }
        Spacer(Modifier.height(20.dp))
    }
}
