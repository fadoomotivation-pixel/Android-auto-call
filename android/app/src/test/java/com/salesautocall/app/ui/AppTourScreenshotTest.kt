package com.salesautocall.app.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.salesautocall.app.data.AppPrefs
import com.salesautocall.app.data.Attendance
import com.salesautocall.app.data.CallLog
import com.salesautocall.app.data.Company
import com.salesautocall.app.data.Contact
import com.salesautocall.app.data.DayPlan
import com.salesautocall.app.data.DayPlanCounts
import com.salesautocall.app.data.FollowUp
import com.salesautocall.app.data.LeadActivity
import com.salesautocall.app.data.LeadStage
import com.salesautocall.app.data.LeadWork
import com.salesautocall.app.data.LeaderboardRow
import com.salesautocall.app.data.PlanCall
import com.salesautocall.app.data.PlanVisit
import com.salesautocall.app.data.PlanWaiting
import com.salesautocall.app.data.Profile
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.temporal.ChronoUnit

/**
 * A tour of the app's real screens, filled with made-up example data, for a
 * design review. Nothing here talks to the server: the network is pointed at a
 * dead port before the view model starts, and the state is set directly.
 *
 * Runs only when recording:
 *   gradle :app:testStandardDebugUnitTest --tests '*AppTourScreenshotTest*' -Proborazzi.record=true
 * PNGs land in app/build/outputs/tour/. Gradle reports most of them as failed
 * (UncaughtExceptionsBeforeTest: the sign-in client errors in the background
 * with no network); the images are still written. In a normal test run every
 * test here is skipped.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi")
@OptIn(ExperimentalRoborazziApi::class)
class AppTourScreenshotTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val out = "build/outputs/tour"
    private val now: Instant = Instant.now()
    private fun ago(min: Long) = now.minus(min, ChronoUnit.MINUTES).toString()
    private fun ahead(min: Long) = now.plus(min, ChronoUnit.MINUTES).toString()

    private val co = "co-demo"
    private val me = "rep-demo"

    @Before fun onlyWhenRecording() {
        assumeTrue(System.getProperty("roborazzi.test.record") == "true")
        // Every request fails at once: no real data in, nothing out.
        System.setProperty("https.proxyHost", "127.0.0.1"); System.setProperty("https.proxyPort", "9")
        System.setProperty("http.proxyHost", "127.0.0.1"); System.setProperty("http.proxyPort", "9")
    }

    // ── example data ──────────────────────────────────────────────────────────
    private val names = listOf(
        "Rohit Malhotra" to "Green Valley Phase 2", "Sneha Kapoor" to "Lake View Towers",
        "Arjun Mehta" to "Green Valley Phase 2", "Pooja Iyer" to "Sunrise Plots",
        "Vikram Singh" to "Lake View Towers", "Anjali Verma" to "Green Valley Phase 2",
        "Karan Joshi" to "Sunrise Plots", "Meera Nair" to "Lake View Towers",
        "Rahul Gupta" to "Green Valley Phase 2", "Divya Rao" to "Sunrise Plots",
        "Sameer Khan" to "Lake View Towers", "Kavya Reddy" to "Green Valley Phase 2",
        "Nikhil Bansal" to "Sunrise Plots", "Ritu Saxena" to "Lake View Towers",
    )
    private val states = listOf(
        "call_now", "call_now", "call_now", "overdue", "call_now", "due_today", "overdue",
        "scheduled", "awaiting_visit", "call_now", "new", "scheduled", "overdue", "due_today",
    )
    private val stagesOf = listOf(
        "interested", "new", "contacted", "interested", "new", "site_visit", "contacted",
        "interested", "site_visit", "new", "new", "contacted", "interested", "contacted",
    )
    private val temps = listOf("hot", "warm", null, "hot", null, "warm", "cold", "warm", "hot", null, null, "warm", "hot", null)

    private val leads = names.mapIndexed { i, (n, p) ->
        Contact(
            id = "lead-$i", companyId = co, salespersonId = me, name = n,
            phone = "+9198${(10000000 + i * 734521) % 100000000}".take(13),
            leadSource = if (i % 3 == 0) "facebook" else "website", stage = stagesOf[i], status = stagesOf[i],
            temperature = temps[i], budget = listOf("45-60 L", "80 L - 1 Cr", "30-40 L")[i % 3],
            attempts = i % 4, notes = if (i % 2 == 0) "Wants a 3 BHK, east facing. Asked about the loan." else null,
            siteVisitProject = p, siteVisitAt = if (states[i] == "awaiting_visit") ago(60 * 26) else null,
            createdAt = ago(60L * 24 * (i + 1)), assignedAt = ago(60L * 24 * (i + 1)),
            lastContactedAt = if (i % 3 == 1) null else ago(60L * (i + 2)),
        )
    }
    private val work = leads.mapIndexed { i, c ->
        c.id!! to LeadWork(
            contactId = c.id!!, actionState = states[i],
            dueAt = when (states[i]) {
                "overdue" -> ago(60L * 24 * (i % 5 + 1)); "due_today" -> ahead(90L + i * 10)
                "scheduled" -> ahead(60L * 24 * 2); else -> null
            },
            lastCallAt = c.lastContactedAt, lastCallSeconds = if (i % 3 == 1) 0 else 40 + i * 23,
            callsTotal = i % 4, promiseText = if (i == 3) "Send the price list on WhatsApp" else null,
            promiseDueSince = if (i == 3) ago(60 * 20) else null,
        )
    }.toMap()
    private val stageList = listOf(
        LeadStage("new", "New", color = "#8E8E93", sortOrder = 1),
        LeadStage("contacted", "Contacted", color = "#007AFF", sortOrder = 2),
        LeadStage("interested", "Interested", color = "#FF9500", sortOrder = 3, isPipeline = true),
        LeadStage("site_visit", "Site visit", color = "#AF52DE", sortOrder = 4, isPipeline = true, isAdvanced = true),
        LeadStage("booked", "Booked", color = "#34C759", sortOrder = 5, isTerminal = true, outcome = "won", countsAsSale = true),
        LeadStage("lost", "Not interested", color = "#FF3B30", sortOrder = 6, isTerminal = true, outcome = "lost"),
    )
    private val followUps = leads.filterIndexed { i, _ -> states[i] in setOf("overdue", "due_today", "scheduled") }
        .mapIndexed { j, c ->
            FollowUp(
                id = "fu-$j", companyId = co, salespersonId = me, contactId = c.id, phone = c.phone, name = c.name,
                dueAt = work[c.id]!!.dueAt ?: ahead(120),
                note = listOf("Call after 6 PM, wife will be home", "Confirm Sunday site visit", "Share loan details",
                    "Send the brochure again")[j % 4],
            )
        }
    private val calls = leads.take(9).mapIndexed { i, c ->
        CallLog(
            id = "call-$i", companyId = co, salespersonId = me, contactId = c.id, phone = c.phone,
            direction = if (i == 4) "incoming" else "outgoing",
            outcome = listOf("interested", "no_answer", "callback", "interested", "busy", "site_visit", "no_answer", "callback", "interested")[i],
            startedAt = ago(25L * (i + 1)), durationSeconds = if (i % 3 == 1) 0 else 60 + i * 37,
            recordingStatus = if (i % 3 == 1) "none" else "uploaded", recordingSeconds = if (i % 3 == 1) null else 60 + i * 37,
            summary = if (i % 3 == 1) null else "Interested in a 3 BHK at ${names[i].second}. Wants to visit on Sunday with family. Budget around 70 L.",
        )
    }
    private val plan = DayPlan(
        counts = DayPlanCounts(callNow = 5, promisePeople = 1, waiting = 2, visits = 1, visitsPending = 1, drafts = 2),
        waiting = listOf(
            PlanWaiting("lead-1", "Sneha Kapoor", leads[1].phone, minutes = 35, text = "Is the 2 BHK still available?"),
            PlanWaiting("lead-6", "Karan Joshi", leads[6].phone, minutes = 140, text = "Please send the location"),
        ),
        visits = listOf(PlanVisit("lead-5", "Anjali Verma", leads[5].phone, at = ahead(60 * 5), project = "Green Valley Phase 2")),
        callNow = leads.filterIndexed { i, _ -> states[i] == "call_now" }.map { PlanCall(it.id!!, it.name, it.phone) },
    )

    private val base = AppState(
        authResolved = true, signedIn = true,
        profile = Profile(id = me, companyId = co, fullName = "Neha Sharma", phone = "+919800000000"),
        company = Company(id = co, name = "Shree Homes", joinCode = "SHREE1"),
        leads = leads, leadStages = stageList, workByLead = work, leadsFetched = true,
        followUpList = followUps, calendar = followUps, callList = calls,
        callSummary = CallSummary(total = 18, connected = 9, noAnswer = 7, failed = 2, talkSeconds = 2460),
        todayCalls = 18, todayConnected = 9, todayTalk = 2460, callingScore = 7.4, callingScoreCount = 6,
        dayPlan = plan,
        attendance = Attendance(companyId = co, salespersonId = me, punchInAt = ago(150), locationLabel = "Office, Sector 62"),
        leaderboard = listOf(
            LeaderboardRow("rep-a", "Aman Tiwari", calls = 24, connected = 13, talkSeconds = 3300, leads = 40),
            LeaderboardRow(me, "Neha Sharma", calls = 18, connected = 9, talkSeconds = 2460, leads = 36),
            LeaderboardRow("rep-b", "Priya Das", calls = 15, connected = 6, talkSeconds = 1500, leads = 31),
        ),
        assistantOn = false, reviewAfterCall = true,
    )

    // ── plumbing ──────────────────────────────────────────────────────────────
    private lateinit var vm: MainViewModel

    private fun MainViewModel.seed(s: AppState) {
        val f = MainViewModel::class.java.getDeclaredField("_state").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST") (f.get(this) as MutableStateFlow<AppState>).value = s
    }

    private fun settle(ms: Long = 1200) {
        repeat((ms / 100).toInt()) {
            rule.mainClock.advanceTimeBy(100)
            shadowOf(android.os.Looper.getMainLooper()).idle()
        }
    }

    private fun start(s: AppState = base) {
        val app = ApplicationProvider.getApplicationContext<Application>()
        // A rep who finished setup: every permission the app asks for is granted.
        shadowOf(app).grantPermissions(
            "android.permission.READ_CALL_LOG", "android.permission.READ_PHONE_STATE", "android.permission.CALL_PHONE",
            "android.permission.RECORD_AUDIO", "android.permission.CAMERA", "android.permission.POST_NOTIFICATIONS",
            "android.permission.ACCESS_FINE_LOCATION", "android.permission.ACCESS_COARSE_LOCATION",
            "android.permission.READ_PHONE_NUMBERS", "android.permission.ANSWER_PHONE_CALLS",
        )
        vm = MainViewModel(app)
        // Let the saved-session check finish (it finds none) before taking over.
        repeat(30) { if (!vm.state.value.authResolved) { shadowOf(android.os.Looper.getMainLooper()).idle(); Thread.sleep(100) } }
        vm.seed(s)
        // The offline server client throws in the background; the app's crash
        // handler saves that and would open "Something went wrong" on top.
        AppPrefs.clearLastCrash(app)
        rule.mainClock.autoAdvance = false
        rule.setContent { AppTheme { Surface { AppRoot(vm) } } }
        settle()
    }

    private fun go(route: String) {
        vm.seed(vm.state.value.copy(pendingTab = route)); settle(1500)
    }

    private fun shot(name: String, s: AppState? = null) {
        if (s != null) { vm.seed(s); settle() }
        // Offline calls fail with an error banner; the tour shows a normal day.
        vm.seed(vm.state.value.copy(error = null, message = null, coachError = null, workStatesError = null)); settle(400)
        captureScreenRoboImage("$out/$name.png")
    }

    // ── the tour ──────────────────────────────────────────────────────────────
    @Test fun t01_home() { start(); shot("01_home") }
    @Test fun t02_leads() { start(); go("leads"); shot("02_leads") }
    @Test fun t03_followups() { start(); go("followups"); shot("03_followups") }
    @Test fun t04_menu() { start(); vm.seed(base.copy(pendingDrawer = true)); settle(1500); shot("04_menu") }
    @Test fun t05_lead_detail() {
        start()
        shot("05_lead", base.copy(
            leadDetailId = "lead-0", leadDetailCalls = calls.filter { it.contactId == "lead-0" } + calls.take(2),
            leadDetailActivities = listOf(
                LeadActivity(companyId = co, contactId = "lead-0", actorName = "Neha Sharma", type = "call", detail = "Called · 2m 14s · Interested", createdAt = ago(40)),
                LeadActivity(companyId = co, contactId = "lead-0", actorName = "Neha Sharma", type = "note", detail = "Wants a 3 BHK, east facing", createdAt = ago(60 * 26)),
            ),
            leadBrief = "Rohit wants a 3 BHK in Green Valley around 70 L. He asked about the home loan last time. Open with the Sunday visit.",
            messageDraft = "Hi Rohit, as promised, here are the Green Valley Phase 2 floor plans. Shall I book your site visit for Sunday 11 AM?",
            messageDraftId = "draft-1",
        ))
    }
    @Test fun t06_after_call() {
        start()
        shot("06_after_call", base.copy(postCallContactId = "lead-2", postCallPhone = leads[2].phone, postCallName = leads[2].name, postCallConnected = true))
    }
    @Test fun t07_scan() { start(); shot("07_scan", base.copy(showScanList = true)) }
    @Test fun t08_add_lead() { start(); shot("08_add_lead", base.copy(showAddLead = true)) }
    @Test fun t10_calls() { start(); go("calls"); shot("10_calls") }
    @Test fun t11_attendance() { start(); go("attendance"); shot("11_attendance") }
    @Test fun t12_ai_coach() { start(); go("ai"); shot("12_ai_coach") }
    @Test fun t13_team() { start(); go("team"); shot("13_team") }
    @Test fun t14_calendar() { start(); go("calendar"); shot("14_calendar") }
    @Test fun t15_settings() { start(); shot("15_settings", base.copy(showSettings = true)) }
    @Test fun t16_visit_question() {
        start()
        shot("16_visit_question", base.copy(assistantAsk = AssistantAsk(
            kind = "visit_check", key = "visit:lead-8", contactId = "lead-8", phone = leads[8].phone,
            name = leads[8].name, project = "Green Valley Phase 2", whenLabel = "yesterday",
        )))
    }
    @Test fun t17_callback_question() {
        start()
        shot("17_callback_question", base.copy(assistantAsk = AssistantAsk(
            kind = "callback_check", key = "cb:lead-3", contactId = "lead-3", phone = leads[3].phone,
            name = leads[3].name, whenLabel = "2 hours ago", followUpId = "fu-0",
        )))
    }
    @Test fun t18_coach_call() {
        start()
        shot("18_coach_call", base.copy(assistantAsk = AssistantAsk(
            kind = "morning_call", key = "morning_call:today", calls = 18, connected = 9, interested = 3, visitsBooked = 1,
        )))
    }
    @Test fun t19_day_review() {
        start()
        shot("19_day_review", base.copy(assistantAsk = AssistantAsk(
            kind = "day_review", key = "day_review:today", calls = 18, connected = 9, interested = 3, visitsBooked = 1, notUpdated = 2,
        )))
    }
    @Test fun t20_login() { start(base.copy(signedIn = false, profile = null, company = null)); shot("20_login") }
}
