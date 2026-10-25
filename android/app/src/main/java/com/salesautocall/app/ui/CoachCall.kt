package com.salesautocall.app.ui

import android.media.RingtoneManager
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.salesautocall.app.ui.design.AppColors
import com.salesautocall.app.ui.design.AppType
import com.salesautocall.app.ui.design.CoachCharacter
import com.salesautocall.app.ui.design.CoachMood
import com.salesautocall.app.ui.design.Space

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
// Home and her WhatsApp show) and her own numbers. Nothing is invented, and
// no model writes the script.
//
//   Morning (9 AM to noon): today's visits, buyers waiting for her reply,
//     what she promised, messages already written, Call now and her target,
//     one tip. Then "start" opens her first lead, or she asks anything.
//   4:30 check-in (until the day review): calls so far against the target,
//     promises still open, tomorrow's visits, buyers still waiting. Then the
//     visits waiting on an outcome, asked one by one, by voice.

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
)

private fun count(n: Int, one: String, many: String) = if (n == 1) "1 $one" else "$n $many"

/** The closing line of the morning call, and the line she is answering. */
internal const val MORNING_ASK = "Say start, and I will open your first lead. Or ask me anything."
internal const val EVENING_ASK = "Say start to open your next lead, or ask me anything."

internal fun eveningVisitsAsk(n: Int) =
    "${count(n, "visit is", "visits are")} waiting for an outcome. Shall we do ${if (n == 1) "it" else "them"} now? Say yes, or say no."

internal fun morningScript(f: CallFacts): String = buildList {
    add(if (f.firstName != null) "Good morning, ${f.firstName}. Here is your plan for today." else "Good morning. Here is your plan for today.")
    f.visitsToday.firstOrNull()?.let { (who, at) ->
        add("You have ${count(f.visitsToday.size, "site visit", "site visits")} today. The first is $who at $at. Call to confirm it.")
    }
    f.waiting.firstOrNull()?.let { who ->
        add(
            if (f.waiting.size == 1) "$who wrote to you on WhatsApp and is waiting. Reply first."
            else "${f.waiting.size} buyers wrote to you on WhatsApp and are waiting. Reply to $who first.",
        )
    }
    f.promises.firstOrNull()?.let { (who, what) ->
        add("You promised something to ${count(f.promisePeople, "person", "people")}. Start with $who${what?.let { ": $it" } ?: ""}.")
    }
    if (f.drafts > 0) {
        add(
            if (f.drafts == 1) "1 WhatsApp is already written for you. Check it and send it."
            else "${f.drafts} WhatsApps are already written for you. Check them and send them.",
        )
    }
    add(
        if (f.callNow > 0) "${count(f.callNow, "person is", "people are")} in Call now. Your target today is ${f.goal} calls."
        else "Your target today is ${f.goal} calls.",
    )
    f.tip?.trim()?.takeIf { it.isNotEmpty() }?.let { add("One tip: ${it.trimEnd('.')}.") }
    add(MORNING_ASK)
}.joinToString("\n")

internal fun eveningScript(f: CallFacts): String = buildList {
    add(if (f.firstName != null) "Hi ${f.firstName}, quick check-in." else "Hi, quick check-in.")
    add("So far today: ${count(f.callsToday, "call", "calls")}, ${f.connectedToday} talked.")
    val left = f.goal - f.callsToday
    add(if (left > 0) "$left more to reach your target of ${f.goal} calls. You still have time." else "You crossed your target of ${f.goal} calls. Well done.")
    f.promises.firstOrNull()?.let { (who, what) ->
        add("${count(f.promisePeople, "person is", "people are")} still waiting for what you promised. First: $who${what?.let { ", $it" } ?: ""}.")
    }
    f.visitsToday.firstOrNull()?.let { (who, at) -> add("$who is coming for a site visit at $at. Call to confirm.") }
    if (f.visitsTomorrow > 0) add("${count(f.visitsTomorrow, "site visit", "site visits")} tomorrow. Call them this evening to confirm.")
    f.waiting.firstOrNull()?.let { who ->
        add(
            if (f.waiting.size == 1) "$who is still waiting for your reply on WhatsApp."
            else "${f.waiting.size} buyers are still waiting for your reply on WhatsApp.",
        )
    }
    add(if (f.pendingVisits > 0) eveningVisitsAsk(f.pendingVisits) else EVENING_ASK)
}.joinToString("\n")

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
    val morning = ask.kind == "morning_call"
    var reading by remember { mutableStateOf<String?>(null) }

    // One ring, on the notification sound, so it is heard like a call. A
    // phone on silent stays silent.
    LaunchedEffect(ask.key) {
        runCatching {
            RingtoneManager.getRingtone(context, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))?.play()
        }
    }

    AlertDialog(
        onDismissRequest = { vm.assistantDismiss() },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CoachCharacter(size = 44.dp, mood = CoachMood.Wave)
                Spacer(Modifier.width(Space.m))
                Column {
                    Text("Your coach is calling", style = AppType.headline, color = AppColors.TextPrimary)
                    Text(
                        if (morning) "Morning plan · about 1 minute" else "4:30 check-in · about 1 minute",
                        style = AppType.footnote, color = AppColors.TextSecondary,
                    )
                }
            }
        },
        text = {
            val words = reading
            if (words == null) {
                Text(
                    if (morning) "The coach reads your plan for today out loud. Then say start, or ask anything."
                    else "Where you stand today, what is still open, and the visits waiting for an outcome.",
                    style = AppType.subhead, color = AppColors.TextSecondary,
                )
            } else {
                Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                    Text(words, style = AppType.body, color = AppColors.TextPrimary)
                }
            }
        },
        confirmButton = {
            if (reading == null) {
                Button(
                    onClick = { vm.coachCallAnswer() },
                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.CallAccept, contentColor = AppColors.OnIndigo),
                ) { Text("Answer") }
            } else {
                TextButton(onClick = { vm.coachCallReadDone(openFirst = true) }) { Text("Open my first lead") }
            }
        },
        dismissButton = {
            if (reading == null) {
                Row {
                    TextButton(onClick = { reading = vm.coachCallScript() }) { Text("Read instead") }
                    TextButton(onClick = { vm.assistantDismiss() }) { Text("Not now") }
                }
            } else {
                TextButton(onClick = { vm.coachCallReadDone(openFirst = false) }) { Text("Done") }
            }
        },
    )
}
