package com.salesautocall.app.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.salesautocall.app.data.VoiceUnderstood
import com.salesautocall.app.dialer.SimCallMonitor
import com.salesautocall.app.ui.design.AppColors
import com.salesautocall.app.ui.design.AppType
import com.salesautocall.app.ui.design.CoachCharacter
import com.salesautocall.app.ui.design.CoachMood
import com.salesautocall.app.ui.design.CoachOrb
import com.salesautocall.app.ui.design.IosColors
import com.salesautocall.app.ui.design.Radii
import com.salesautocall.app.ui.design.Space
import com.salesautocall.app.ui.design.iosPress
import java.text.Normalizer
import java.time.Instant
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

// ════════════════════════════════════════════════════════════
//  TALK TO THE COACH
// ════════════════════════════════════════════════════════════
//
// The founder asked for a coach that talks: asks whether the site visit
// happened, listens, and updates the CRM. This is the visit card's question,
// out loud. The coach asks, she answers in Hindi, Hinglish or English, and the
// coach says back what it understood ("Amit came and is still thinking. I will
// book the next call tomorrow at 11 AM. Shall I save it?").
//
// NOTHING IS SAVED UNTIL SHE SAYS YES (or taps Save), and then it is saved by
// MainViewModel.saveVisitOutcome — the lines the card's buttons use — so a
// spoken answer and a tapped one can never mean two different things.
//
// The phone does the talking and the listening, with its own free speech
// engines. coach-voice does the one thing the phone cannot: it reads what she
// meant. The line read back is built from what it understood, never written
// by a model, because she is listening, not reading.
//
// It never opens by itself — only from the visit card ("Answer by voice") or
// from Home's "Waiting on an outcome". It is not a second prompt engine, and
// tickAssistant stays quiet while it runs.

/** Where the voice coach is in one turn. */
enum class VoiceStep { Speaking, Listening, Thinking, Waiting, Done }

/** What happens once the coach has finished saying its line. */
enum class VoiceAfter { Listen, Wait, Done }

/**
 * Brief: one of the coach's calls (CoachCall.kt) — the plan has been read and
 * she can say start, ask anything, or end. Visits: the visit question, one
 * visit at a time.
 */
enum class VoicePhase { Brief, Visits }

/** One visit the voice coach asks about. */
data class VoiceLead(
    /** The visit card's own question. Saving and the prompt log go through it. */
    val ask: AssistantAsk,
    /** The assistant put this question on screen itself; leaving it is logged like "Not now". */
    val fromPrompt: Boolean,
    /** "on Saturday" — the visit day the way she would say it. */
    val visitWords: String?,
    /** She tapped Arrived on site, so the question is how it went. */
    val arrived: Boolean,
)

/** One voice session: the visits to ask about, and where the talk is. */
data class VoiceSession(
    val leads: List<VoiceLead>,
    val index: Int = 0,
    val step: VoiceStep = VoiceStep.Speaking,
    /** Bumps with every new line and every new listen, so the screen acts even when the words repeat. */
    val turn: Int = 0,
    /** What the coach is saying, or last said. */
    val line: String = "",
    val after: VoiceAfter = VoiceAfter.Listen,
    /** The line her next words answer: the question, a follow-up, or a read-back. */
    val asked: String = "",
    /** Her last words, as the phone heard them. */
    val heard: String? = null,
    /** What the coach has understood so far about this visit. */
    val understood: VoiceUnderstood? = null,
    /** The line was a read-back ending "Shall I save it?". */
    val confirming: Boolean = false,
    /** Turns in a row with nothing usable. Two, and the coach stops and waits for a tap. */
    val misses: Int = 0,
    /** One sentence for the screen while the coach waits for a tap. */
    val notice: String? = null,
    /** Voice could not finish this visit; the card's buttons are the way on. */
    val offerButtons: Boolean = false,
    val saved: Int = 0,
    val skipped: Int = 0,
    /** "morning_call" or "evening_call" when this is one of the coach's calls; null for the visit question alone. */
    val call: String? = null,
    val phase: VoicePhase = VoicePhase.Visits,
    /** What "start" opens: the first lead of her plan. */
    val firstLeadId: String? = null,
    /** Questions answered on this call. Three, and it is time to work. */
    val questions: Int = 0,
    /** On a call: its rows, on screen while the coach says them. */
    val agenda: List<CallLine> = emptyList(),
)

/** A longer list is a list to work through on screen, not out loud. */
internal const val VOICE_MAX_LEADS = 15

// ---------- reading short answers on the phone ----------
//
// "Yes", "skip" and "stop" are read here, with no server and no wait. Anything
// longer goes to coach-voice. A word list errs one way only: "yes" must be
// all she said, and any "no" in it wins.

/** Her reply to "Shall I save it?". */
enum class VoiceYesNo { Yes, No, Other }

/** A command that works at any point in the talk. */
enum class VoiceCommand { Skip, Stop }

private fun nfc(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFC)

private fun words(vararg w: String): Set<String> = w.map { nfc(it) }.toSet()

private val YES_WORDS = words(
    "yes", "yeah", "yep", "yup", "haan", "han", "haa", "ha", "haanji", "hanji", "ji", "jee",
    "sahi", "correct", "right", "ok", "okay", "okey", "theek", "thik", "save", "kar", "karo",
    "kardo", "do", "done", "bilkul", "perfect", "sure",
    "हाँ", "हां", "हा", "जी", "हांजी", "हाँजी", "सही", "ठीक", "ओके", "यस", "सेव", "करो", "कर",
    "दो", "कीजिए", "बिल्कुल", "राइट", "करेक्ट",
)
private val NO_WORDS = words(
    "no", "nope", "nahi", "nahin", "nai", "na", "mat", "galat", "wrong", "cancel",
    "नहीं", "नही", "ना", "न", "मत", "गलत", "ग़लत", "नो", "रॉन्ग",
)
private val SKIP_WORDS = words("skip", "next", "agla", "agle", "स्किप", "अगला", "अगले", "नेक्स्ट")
private val STOP_WORDS = words("stop", "band", "bas", "exit", "close", "स्टॉप", "बंद", "बस", "रुको")
/** Words that carry nothing on their own: "haan ji, save kar do please". */
private val FILLER = words(
    "hai", "hain", "it", "is", "that", "please", "plz", "bhai", "sir", "madam", "to", "toh", "the",
    "a", "now", "abhi", "है", "हैं", "प्लीज़", "प्लीज", "भाई", "तो", "अभी", "इसे", "इसको",
)
/** "Skip kar do", "band karo": a command with its verb. */
private val COMMAND_FILLER = FILLER + words("kar", "karo", "kardo", "do", "करो", "कर", "दो")

/**
 * Her words, lowercased, Devanagari kept whole. The vowel signs are marks
 * (\p{M}), and a split on anything that is not a letter would cut "नहीं" into
 * pieces no list can match.
 */
internal fun voiceWords(text: String): List<String> =
    nfc(text).lowercase(Locale.ROOT).split(Regex("[^\\p{L}\\p{M}\\p{N}]+")).filter { it.isNotBlank() }

/** "Skip" or "stop" said on its own. "Next week aayenge" is an answer, not a command. */
internal fun voiceCommand(text: String): VoiceCommand? {
    val w = voiceWords(text).filterNot { it in COMMAND_FILLER }
    return when {
        w.isEmpty() -> null
        w.all { it in SKIP_WORDS } -> VoiceCommand.Skip
        w.all { it in STOP_WORDS } -> VoiceCommand.Stop
        else -> null
    }
}

/**
 * Yes or No only when that is all she said. "Nahi, Tuesday ko" is a
 * correction, and goes back to be read against the line she heard. A "no"
 * anywhere wins: "mat karo" is two words, and one of them is a yes-word.
 */
internal fun voiceYesNo(text: String): VoiceYesNo {
    val w = voiceWords(text).filterNot { it in FILLER }
    if (w.isEmpty() || !w.all { it in YES_WORDS || it in NO_WORDS }) return VoiceYesNo.Other
    return if (w.any { it in NO_WORDS }) VoiceYesNo.No else VoiceYesNo.Yes
}

/** Her answer once a coach call has read the plan. */
enum class CallReply { Start, Yes, End, Question }

private val START_WORDS = words(
    "start", "shuru", "chalo", "chaliye", "ready", "begin", "go", "let", "lets", "s", "karte", "karein", "kijiye",
    "शुरू", "चलो", "चलिए", "स्टार्ट", "रेडी", "करते", "करें",
)
private val END_WORDS = words(
    "bye", "thanks", "thank", "you", "nothing", "kuch", "done", "end",
    "धन्यवाद", "शुक्रिया", "कुछ", "बाय", "थैंक", "यू",
)
private val CALL_FILLER = COMMAND_FILLER + words("coach", "कोच")

/**
 * "Shuru karo" starts, "kuch nahi, thank you" ends, a plain yes is a yes, and
 * anything else is a question for the coach. Only words that carry nothing
 * else count: "start karna hai par pehle batao…" is a question.
 */
internal fun voiceCallReply(text: String): CallReply {
    val w = voiceWords(text).filterNot { it in CALL_FILLER }
    if (w.isEmpty()) return CallReply.Question
    if (w.all { it in START_WORDS || it in SKIP_WORDS }) return CallReply.Start
    if (w.all { it in END_WORDS || it in NO_WORDS || it in STOP_WORDS }) return CallReply.End
    return when (voiceYesNo(text)) {
        VoiceYesNo.Yes -> CallReply.Yes
        VoiceYesNo.No -> CallReply.End
        VoiceYesNo.Other -> CallReply.Question
    }
}

/**
 * A coach answer cut to what can be said in one breath: whole sentences up to
 * [max] characters, markdown gone. She is listening, so a page of text read
 * aloud is a page nobody hears the end of.
 */
internal fun forSpeech(text: String, max: Int = 280): String {
    val clean = text.replace(Regex("[*#_`>]+"), "").replace(Regex("\\s+"), " ").trim()
    if (clean.length <= max) return clean
    val out = StringBuilder()
    for (s in Regex("(?<=[.!?।])\\s+").split(clean)) {
        if (out.length + s.length + 1 > max) break
        if (out.isNotEmpty()) out.append(' ')
        out.append(s)
    }
    return out.toString().ifEmpty { clean.take(max).substringBeforeLast(' ') + "…" }
}

/** "11 AM", "4:30 PM". */
internal fun spokenTime(ms: Long, zone: ZoneId = ZoneId.systemDefault()): String {
    val t = Instant.ofEpochMilli(ms).atZone(zone).toLocalTime()
    val h = if (t.hour % 12 == 0) 12 else t.hour % 12
    val half = if (t.hour < 12) "AM" else "PM"
    return if (t.minute == 0) "$h $half" else "$h:${t.minute.toString().padStart(2, '0')} $half"
}

/** "yesterday", "on Saturday", "on 12 October" — the visit day the way she would say it. */
internal fun visitDayWords(ms: Long, now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): String {
    val day = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
    val days = ChronoUnit.DAYS.between(day, Instant.ofEpochMilli(now).atZone(zone).toLocalDate())
    return when {
        days == 0L -> "today"
        days == 1L -> "yesterday"
        days in 2L..6L -> "on " + day.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
        else -> "on ${day.dayOfMonth} " + day.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
    }
}

/** The name the coach says: a real name, or "this customer" — never a phone number read out digit by digit. */
internal fun spokenName(name: String?): String =
    prettyName(name)?.takeIf { n -> n.count { it.isLetter() } >= 2 } ?: "this customer"

/** The coach's last line, after the last visit. */
internal fun voiceSummary(v: VoiceSession): String = when {
    v.leads.size == 1 -> "That's all. Thank you."
    v.skipped == 0 -> "That was the last one. All ${v.saved} visits are updated."
    else -> "That was the last one. ${v.saved} saved, ${v.skipped} skipped."
} + if (v.call == "evening_call") " Finish strong today." else ""

// ---------- the phone's own voice and ears ----------

/**
 * Text-to-speech, in Indian English. Every line carries the turn it belongs
 * to, so a line cut short by a newer one never moves the talk on. A phone
 * with no voice engine still works: the line is on screen and [onDone] fires
 * at once.
 */
private class CoachSpeaker(context: Context, private val onDone: (Int) -> Unit) {
    private val main = Handler(Looper.getMainLooper())
    private var ready = false
    private var failed = false
    private var pending: Pair<String, Int>? = null
    private val english = Locale.forLanguageTag("en-IN")
    private val hindi = Locale.forLanguageTag("hi-IN")
    private var hasHindi = false
    private val tts: TextToSpeech

    init {
        tts = TextToSpeech(context.applicationContext) { status -> main.post { onInit(status) } }
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit
            override fun onDone(utteranceId: String?) = finished(utteranceId)
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) = finished(utteranceId)
            override fun onError(utteranceId: String?, errorCode: Int) = finished(utteranceId)
        })
    }

    private fun onInit(status: Int) {
        ready = status == TextToSpeech.SUCCESS
        failed = !ready
        if (ready) {
            tts.setLanguage(if (tts.isLanguageAvailable(english) >= TextToSpeech.LANG_AVAILABLE) english else Locale.UK)
            hasHindi = tts.isLanguageAvailable(hindi) >= TextToSpeech.LANG_AVAILABLE
            tts.setSpeechRate(0.95f)
        }
        pending?.let { (text, turn) -> pending = null; speak(text, turn) }
    }

    private fun finished(utteranceId: String?) {
        val turn = utteranceId?.toIntOrNull() ?: return
        main.post { onDone(turn) }
    }

    fun speak(text: String, turn: Int) {
        if (failed) {
            main.post { onDone(turn) }
            return
        }
        if (!ready) {
            pending = text to turn
            return
        }
        // A coach answer can come back in Devanagari, which the English voice
        // cannot read. Every line the app writes itself is English.
        val devanagari = text.any { it in 'ऀ'..'ॿ' }
        tts.setLanguage(
            when {
                devanagari && hasHindi -> hindi
                tts.isLanguageAvailable(english) >= TextToSpeech.LANG_AVAILABLE -> english
                else -> Locale.UK
            },
        )
        if (tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, turn.toString()) == TextToSpeech.ERROR) {
            main.post { onDone(turn) }
        }
    }

    fun stop() {
        pending = null
        if (ready) tts.stop()
    }

    fun shutdown() {
        pending = null
        runCatching { tts.stop(); tts.shutdown() }
    }
}

/**
 * Speech recognition, Hindi first: reps answer in Hindi and Hinglish, and the
 * Hindi model writes down the English words it hears as well. A phone whose
 * recogniser has no Hindi falls back to Indian English, once. Callbacks come
 * on the main thread.
 */
private class CoachListener(
    private val context: Context,
    private val onHeard: (String) -> Unit,
    private val onPartial: (String) -> Unit,
    private val onFailed: (String) -> Unit,
    private val onLevel: (Float) -> Unit,
) {
    private val main = Handler(Looper.getMainLooper())
    private val recognizer: SpeechRecognizer? =
        if (SpeechRecognizer.isRecognitionAvailable(context)) SpeechRecognizer.createSpeechRecognizer(context) else null
    val available: Boolean get() = recognizer != null
    private var language = "hi-IN"
    /** Only the latest listen may report. A cancelled one can still send an error. */
    private var live = false
    private var retriedBusy = false

    init {
        recognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) { if (live) onLevel(rmsdB) }
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
            override fun onPartialResults(partialResults: Bundle?) {
                if (!live) return
                partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    ?.takeIf { it.isNotBlank() }?.let(onPartial)
            }
            override fun onResults(results: Bundle?) {
                if (!live) return
                live = false
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim()
                if (text.isNullOrEmpty()) onFailed("silence") else onHeard(text)
            }
            override fun onError(error: Int) {
                if (!live) return
                // 12, 13: no Hindi on this recogniser (API 31+ codes).
                if ((error == 12 || error == 13) && language != "en-IN") {
                    language = "en-IN"
                    start()
                    return
                }
                // Busy right after the last listen was cancelled: one more go.
                if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY && !retriedBusy) {
                    retriedBusy = true
                    live = false
                    main.postDelayed({ start() }, 400)
                    return
                }
                live = false
                onFailed(
                    when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "silence"
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
                        SpeechRecognizer.ERROR_SERVER, 11 -> "network"
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "permission"
                        SpeechRecognizer.ERROR_AUDIO, SpeechRecognizer.ERROR_RECOGNIZER_BUSY, 10 -> "busy"
                        else -> "other"
                    },
                )
            }
        })
    }

    fun listen() {
        retriedBusy = false
        start()
    }

    private fun start() {
        val r = recognizer ?: return onFailed("unavailable")
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, language)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        }
        live = false
        r.cancel()
        live = true
        r.startListening(intent)
    }

    fun cancel() {
        live = false
        main.removeCallbacksAndMessages(null)
        recognizer?.cancel()
    }

    fun destroy() {
        cancel()
        recognizer?.destroy()
    }
}

// ---------- the sheet ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceCoachSheet(vm: MainViewModel) {
    val app by vm.state.collectAsState()
    val v = app.voice ?: return
    val context = LocalContext.current
    val sim by SimCallMonitor.state.collectAsState()
    var partial by remember { mutableStateOf<String?>(null) }
    var level by remember { mutableFloatStateOf(0f) }

    val speaker = remember { CoachSpeaker(context) { turn -> vm.voiceSpoken(turn) } }
    val listener = remember {
        CoachListener(
            context,
            onHeard = { partial = null; vm.voiceHeard(it) },
            onPartial = { partial = it },
            onFailed = { partial = null; vm.voiceNotHeard(it) },
            onLevel = { level = it },
        )
    }
    DisposableEffect(Unit) {
        onDispose {
            speaker.shutdown()
            listener.destroy()
        }
    }

    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) vm.voiceListenAgain() else vm.voiceNotHeard("permission")
    }
    fun micAllowed() =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    // A call needs the microphone and the speaker. The coach steps aside.
    LaunchedEffect(sim) { if (sim != null) vm.stopVoiceCoach() }

    LaunchedEffect(v.turn, v.step) {
        when (v.step) {
            VoiceStep.Speaking -> {
                listener.cancel()
                speaker.speak(v.line, v.turn)
            }
            VoiceStep.Listening -> {
                speaker.stop()
                partial = null
                when {
                    !listener.available -> vm.voiceNotHeard("unavailable")
                    !micAllowed() -> askMic.launch(Manifest.permission.RECORD_AUDIO)
                    else -> listener.listen()
                }
            }
            else -> listener.cancel()
        }
    }

    val lead = v.leads.getOrNull(v.index)
    val listening = v.step == VoiceStep.Listening
    val brief = v.phase == VoicePhase.Brief
    ModalBottomSheet(
        onDismissRequest = { vm.stopVoiceCoach() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = AppColors.Canvas,
        scrimColor = IosColors.Scrim,
    ) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding()
                .heightIn(max = 640.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Space.l).padding(bottom = 20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CoachCharacter(size = 44.dp, mood = if (v.step == VoiceStep.Speaking) CoachMood.Nod else CoachMood.Idle)
                Spacer(Modifier.width(Space.m))
                Column(Modifier.weight(1f)) {
                    Text(
                        when (v.call) {
                            "morning_call" -> "Morning call"
                            "evening_call" -> "4:30 check-in"
                            else -> "Talk to the coach"
                        },
                        style = AppType.title, color = AppColors.TextPrimary,
                    )
                    Text(
                        when {
                            brief -> "Your coach · today's plan"
                            v.step == VoiceStep.Done || lead == null -> "All done"
                            v.leads.size > 1 -> "Visit ${v.index + 1} of ${v.leads.size} · ${voiceWho(lead)}"
                            else -> voiceWho(lead)
                        },
                        style = AppType.footnote, color = AppColors.TextSecondary, maxLines = 1,
                    )
                }
                Text(
                    "Done", style = AppType.headline, color = IosColors.Blue,
                    modifier = Modifier.clip(Radii.chip).iosPress { vm.stopVoiceCoach() }.padding(8.dp),
                )
            }
            Spacer(Modifier.height(Space.s))
            Text(
                if (brief) "Say \"start\" to open your first lead, or ask anything in Hindi or English. Say \"bas\" to end."
                else "Answer out loud in Hindi or English. Nothing is saved until you say yes.",
                style = AppType.footnote, color = AppColors.TextSecondary,
            )
            Spacer(Modifier.height(Space.l))

            // What the coach said. On a call, the plan it is reading is shown as
            // its rows, not as one long paragraph; after her first question,
            // the answer.
            Box(Modifier.fillMaxWidth().clip(Radii.card).background(AppColors.Surface).padding(Space.m)) {
                if (brief && v.agenda.isNotEmpty() && v.questions == 0) {
                    CallAgendaRows(v.agenda, text = AppColors.TextPrimary, icon = AppColors.TextSecondary)
                } else {
                    Text(v.line, style = AppType.body, color = AppColors.TextPrimary)
                }
            }
            // What she said, as the phone heard it — so a wrong hearing is seen, not saved.
            val hers = (if (listening) partial else null) ?: v.heard
            if (!hers.isNullOrBlank() && v.step != VoiceStep.Done) {
                Spacer(Modifier.height(Space.s))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Box(Modifier.clip(Radii.card).background(AppColors.IndigoSoft).padding(Space.m)) {
                        Text("“$hers”", style = AppType.body, color = AppColors.TextPrimary)
                    }
                }
            }

            Spacer(Modifier.height(Space.m))
            Row(verticalAlignment = Alignment.CenterVertically) {
                CoachOrb(size = 20.dp, active = listening || v.step == VoiceStep.Speaking)
                Spacer(Modifier.width(Space.s))
                Text(
                    when (v.step) {
                        VoiceStep.Speaking -> "The coach is speaking…"
                        VoiceStep.Listening -> "Listening. Speak now."
                        VoiceStep.Thinking -> "Reading what you said…"
                        VoiceStep.Waiting -> v.notice ?: "Tap the mic to answer."
                        VoiceStep.Done -> when {
                            v.call != null && v.saved == 0 -> "Call ended."
                            v.saved == 0 -> "Nothing was saved."
                            v.saved == 1 -> "1 visit saved."
                            else -> "${v.saved} visits saved."
                        }
                    },
                    style = AppType.subhead, color = AppColors.TextSecondary,
                )
            }

            // Past the last visit (the goodbye may still be playing): only Close.
            if (v.step == VoiceStep.Done || (!brief && lead == null)) {
                Spacer(Modifier.height(Space.l))
                VoiceButton("Close", IosColors.Blue, AppColors.OnIndigo, Modifier.fillMaxWidth()) { vm.stopVoiceCoach() }
                return@Column
            }

            // The read-back, answered with a tap as well as a word.
            if (v.confirming && v.understood != null && v.step != VoiceStep.Thinking) {
                Spacer(Modifier.height(Space.l))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                    VoiceButton("Yes, save", IosColors.Blue, AppColors.OnIndigo, Modifier.weight(1f)) { vm.voiceConfirm(true) }
                    VoiceButton("No, change", IosColors.Fill, AppColors.TextPrimary, Modifier.weight(1f)) { vm.voiceConfirm(false) }
                }
            }

            Spacer(Modifier.height(Space.xl))
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                val canTap = v.step != VoiceStep.Thinking
                // Swells with her voice, so she can see the phone hears her.
                val swell = if (listening) ((level + 2f) / 12f).coerceIn(0f, 1f) * 0.12f else 0f
                Box(
                    Modifier.size(64.dp)
                        .graphicsLayer { scaleX = 1f + swell; scaleY = 1f + swell }
                        .clip(CircleShape)
                        .background(if (listening) IosColors.Blue else IosColors.Fill)
                        .iosPress(enabled = canTap) { vm.voiceListenAgain() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Default.Mic, contentDescription = "Speak",
                        tint = if (listening) AppColors.OnIndigo else IosColors.Blue, modifier = Modifier.size(28.dp),
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    if (listening) "Listening" else "Tap to speak",
                    style = AppType.footnote, color = AppColors.TextSecondary, textAlign = TextAlign.Center,
                )
            }

            // On a call: the same three answers as words, as taps.
            if (brief) {
                Spacer(Modifier.height(Space.l))
                if (v.call == "evening_call" && v.leads.isNotEmpty()) {
                    VoiceButton(
                        if (v.leads.size == 1) "Do the visit now" else "Do the ${v.leads.size} visits now",
                        IosColors.Blue, AppColors.OnIndigo, Modifier.fillMaxWidth(),
                    ) { vm.voiceCallVisits() }
                    Spacer(Modifier.height(Space.s))
                }
                if (v.firstLeadId != null) {
                    VoiceButton("Open my first lead", IosColors.Fill, IosColors.Blue, Modifier.fillMaxWidth()) { vm.voiceCallStart() }
                    Spacer(Modifier.height(Space.s))
                }
                Text(
                    "End call", style = AppType.headline, color = IosColors.Red,
                    modifier = Modifier.clip(Radii.chip).iosPress { vm.stopVoiceCoach() }.padding(8.dp),
                )
                return@Column
            }

            if (v.offerButtons) {
                Spacer(Modifier.height(Space.l))
                VoiceButton("Answer with buttons", IosColors.Fill, IosColors.Blue, Modifier.fillMaxWidth()) { vm.voiceUseButtons() }
            }

            Spacer(Modifier.height(Space.m))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    if (v.leads.size > 1) "Skip this visit" else "Skip", style = AppType.headline, color = IosColors.Blue,
                    modifier = Modifier.clip(Radii.chip).iosPress(enabled = v.step != VoiceStep.Thinking) { vm.voiceSkip() }
                        .padding(8.dp),
                )
                Text(
                    "Stop", style = AppType.headline, color = IosColors.Red,
                    modifier = Modifier.clip(Radii.chip).iosPress { vm.stopVoiceCoach() }.padding(8.dp),
                )
            }
            Text(
                "You can also say \"skip\" or \"stop\".",
                style = AppType.footnote, color = AppColors.TextSecondary,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
}

/** "Amit Kumar · visit was on Saturday". */
private fun voiceWho(lead: VoiceLead): String {
    val who = prettyName(lead.ask.name) ?: lead.ask.phone.orEmpty()
    return listOfNotNull(who, lead.visitWords?.let { "visit was $it" }).joinToString(" · ")
}

/** One of the sheet's own buttons: a 48dp control, flat, system colours. */
@Composable
private fun VoiceButton(label: String, bg: Color, fg: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.heightIn(min = 48.dp).clip(Radii.control).background(bg).iosPress { onClick() }
            .padding(horizontal = Space.m, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = AppType.label, color = fg, maxLines = 1)
    }
}

/** Home's way in: the visits waiting on an outcome, answered out loud. */
@Composable
internal fun AnswerByVoiceRow(count: Int, onClick: () -> Unit) {
    Spacer(Modifier.height(Space.s))
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(Radii.control).background(AppColors.IndigoSoft)
            .iosPress { onClick() }
            .padding(horizontal = Space.m, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Default.Mic, contentDescription = null, tint = IosColors.Blue, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(Space.s))
        Column(Modifier.weight(1f)) {
            Text(
                if (count == 1) "Answer by voice" else "Answer all $count by voice",
                style = AppType.label, color = IosColors.Blue,
            )
            Text(
                "The coach asks. You speak. It saves only when you say yes.",
                style = AppType.meta, color = AppColors.TextSecondary,
            )
        }
    }
}
