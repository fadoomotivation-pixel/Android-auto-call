package com.salesautocall.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * What the coach says on its two calls, and how it reads her answer.
 *
 * Every line is built from her plan. A line about something that is not there
 * ("0 buyers are waiting") is noise she learns to talk over, so each one must
 * appear only when its list has someone in it.
 */
class CoachCallTest {

    private val full = CallFacts(
        firstName = "Nidhi",
        visitsToday = listOf("Karuti" to "11 AM", "Anu" to "4 PM"),
        visitsTomorrow = 3,
        waiting = listOf("Amit", "Priya"),
        promises = listOf("Laxman" to "Fix Sunday office visit", "Jaswal" to null),
        promisePeople = 21,
        drafts = 1,
        callNow = 173,
        callsToday = 68,
        connectedToday = 25,
        goal = 100,
        pendingVisits = 2,
        tip = "When a buyer says Sunday, fix the time before you hang up.",
    )

    private val empty = full.copy(
        firstName = null, visitsToday = emptyList(), visitsTomorrow = 0, waiting = emptyList(),
        promises = emptyList(), promisePeople = 0, drafts = 0, callNow = 0, callsToday = 0,
        connectedToday = 0, pendingVisits = 0, tip = null,
    )

    @Test fun morningReadsTheWholePlan() {
        assertEquals(
            listOf(
                "Good morning, Nidhi. Here is your plan for today.",
                "You have 2 site visits today. The first is Karuti at 11 AM. Call to confirm it.",
                "2 buyers wrote to you on WhatsApp and are waiting. Reply to Amit first.",
                "You promised something to 21 people. Start with Laxman: Fix Sunday office visit.",
                "1 WhatsApp is already written for you. Check it and send it.",
                "173 people are in Call now. Your target today is 100 calls.",
                "One tip: When a buyer says Sunday, fix the time before you hang up.",
                MORNING_ASK,
            ),
            morningScript(full).lines(),
        )
    }

    @Test fun morningSaysNothingAboutWhatIsNotThere() {
        assertEquals(
            listOf("Good morning. Here is your plan for today.", "Your target today is 100 calls.", MORNING_ASK),
            morningScript(empty).lines(),
        )
    }

    @Test fun eveningChecksTheDayAndLeadsIntoTheVisits() {
        val lines = eveningScript(full).lines()
        assertEquals("Hi Nidhi, quick check-in.", lines[0])
        assertEquals("So far today: 68 calls, 25 talked.", lines[1])
        assertEquals("32 more to reach your target of 100 calls. You still have time.", lines[2])
        assertEquals("21 people are still waiting for what you promised. First: Laxman, Fix Sunday office visit.", lines[3])
        assertTrue(lines.contains("3 site visits tomorrow. Call them this evening to confirm."))
        assertEquals("2 visits are waiting for an outcome. Shall we do them now? Say yes, or say no.", lines.last())
    }

    @Test fun eveningPraisesATargetCrossed() {
        val lines = eveningScript(empty.copy(callsToday = 120, connectedToday = 40, firstName = "Ankita")).lines()
        assertEquals("You crossed your target of 100 calls. Well done.", lines[2])
        assertEquals(EVENING_ASK, lines.last())
        assertFalse(lines.any { it.contains("waiting") })
    }

    @Test fun oneOfSomethingIsSaidAsOne() {
        val one = full.copy(visitsToday = listOf("Karuti" to "11 AM"), waiting = listOf("Amit"), promisePeople = 1, callNow = 1, pendingVisits = 1)
        val morning = morningScript(one)
        assertTrue(morning.contains("You have 1 site visit today."))
        assertTrue(morning.contains("Amit wrote to you on WhatsApp and is waiting. Reply first."))
        assertTrue(morning.contains("You promised something to 1 person."))
        assertTrue(morning.contains("1 person is in Call now."))
        assertTrue(eveningScript(one).endsWith("1 visit is waiting for an outcome. Shall we do it now? Say yes, or say no."))
    }

    @Test fun theCoachRemembersHer() {
        val f = full.copy(
            focus = "Fix the visit day before you end the call",
            focusSay = "Which day suits you, Saturday or Sunday?",
            focusNew = true,
            lastFocus = "Say the exact price early" to "better",
            learned = "loan is not approved yet" to "Tell them the 60-month plan needs no bank loan",
        )
        val lines = morningScript(f).lines()
        assertEquals("Last week you worked on this: Say the exact price early. Your calls show you got better at it. Well done.", lines[1])
        assertTrue(lines.contains("Your new focus this week: Fix the visit day before you end the call. Try saying: Which day suits you, Saturday or Sunday?"))
        assertFalse("her focus is the tip aimed at her; the general one would repeat it", lines.any { it.startsWith("One tip") })
        assertTrue(lines.contains("When a buyer says \"loan is not approved yet\", here is what worked on your team's calls. Tell them the 60-month plan needs no bank loan."))
        assertEquals(MORNING_ASK, lines.last())
    }

    @Test fun lastWeekIsSaidOnceAndOnlyWhenHerCallsCouldTell() {
        val f = full.copy(focus = "Fix the visit day", lastFocus = "Say the price" to "better")
        val inWeek = morningScript(f).lines()
        assertTrue(inWeek.contains("Your focus this week: Fix the visit day."))
        assertFalse(inWeek.any { it.startsWith("Last week") })
        assertFalse(morningScript(f.copy(focusNew = true, lastFocus = "Say the price" to "not_seen")).contains("Last week"))
        assertTrue(morningScript(f.copy(focusNew = true, lastFocus = "Say the price" to "same")).contains("still needs work"))
    }

    @Test fun theCheckInRemindsHerOfHerFocus() {
        val lines = eveningScript(full.copy(focus = "Fix the visit day")).lines()
        assertEquals("Remember your focus: Fix the visit day.", lines[lines.size - 2])
        assertFalse(eveningScript(full).contains("focus"))
    }

    @Test fun theRingingScreenSaysWhatTheCallIsAbout() {
        assertEquals(
            listOf(
                "2 site visits today, first at 11 AM",
                "2 buyers waiting for your reply",
                "Promised to 21 people",
                "173 in Call now, target 100 calls",
                "1 WhatsApp ready to send",
            ),
            callAgenda(full, morning = true).map { it.text },
        )
        assertEquals(
            listOf(
                "68 of 100 calls, 25 talked",
                "2 visits need an outcome",
                "Promised to 21 people",
                "3 site visits tomorrow",
                "2 buyers waiting for your reply",
            ),
            callAgenda(full, morning = false).map { it.text },
        )
        assertEquals(listOf("Target today: 100 calls"), callAgenda(empty, morning = true).map { it.text })
        assertTrue(callAgenda(full.copy(focus = "Fix the visit day."), morning = true).any { it.text == "Your focus: Fix the visit day" })
    }

    @Test fun herAnswerAfterThePlan() {
        for (s in listOf("start", "shuru karo", "chalo", "चलो शुरू करते हैं", "let's go", "next")) assertEquals(s, CallReply.Start, voiceCallReply(s))
        for (s in listOf("kuch nahi", "nahi, thank you", "bas", "thank you coach", "धन्यवाद", "stop")) assertEquals(s, CallReply.End, voiceCallReply(s))
        for (s in listOf("haan", "haan ji", "yes")) assertEquals(s, CallReply.Yes, voiceCallReply(s))
        for (s in listOf("price objection kaise handle karu", "Amit ko kya bolu", "start karna hai par pehle batao")) {
            assertEquals(s, CallReply.Question, voiceCallReply(s))
        }
    }

    @Test fun anAnswerIsCutToWhatCanBeSaid() {
        assertEquals("Short and fine.", forSpeech("**Short** and fine."))
        val long = "First idea is this. " + "Second idea goes on. ".repeat(30)
        val said = forSpeech(long)
        assertTrue(said.length <= 280)
        assertTrue(said.startsWith("First idea is this."))
        assertTrue(said.endsWith("."))
    }

    @Test fun timesAreSaidTheWaySheSaysThem() {
        val zone = ZoneId.of("Asia/Kolkata")
        fun at(h: Int, m: Int) = ZonedDateTime.of(2026, 10, 25, h, m, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals("11 AM", spokenTime(at(11, 0), zone))
        assertEquals("4:30 PM", spokenTime(at(16, 30), zone))
        assertEquals("12 PM", spokenTime(at(12, 0), zone))
        assertEquals("12:05 AM", spokenTime(at(0, 5), zone))
    }
}
