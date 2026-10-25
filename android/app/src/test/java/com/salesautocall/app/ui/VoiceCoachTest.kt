package com.salesautocall.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * The words the phone reads itself, with no server: yes, no, skip, stop.
 *
 * "Yes" saves. So a yes must be all she said, a "no" anywhere wins, and a
 * longer answer is a correction that goes back to be read again — never a
 * yes because it happened to contain one.
 */
class VoiceCoachTest {

    @Test fun plainYesInEveryWaySheSaysIt() {
        for (s in listOf("haan", "Haan ji", "yes", "ok", "theek hai", "save kar do", "हाँ", "हां जी", "सही है", "ठीक है"))
            assertEquals(s, VoiceYesNo.Yes, voiceYesNo(s))
    }

    @Test fun plainNoAndAnyNoWins() {
        for (s in listOf("nahi", "no", "galat", "नहीं", "गलत", "mat karo", "nahi nahi", "haan nahi"))
            assertEquals(s, VoiceYesNo.No, voiceYesNo(s))
    }

    @Test fun anythingLongerIsACorrectionNotAYes() {
        for (s in listOf("nahi, Tuesday ko call karna", "haan but call on Monday", "नहीं नहीं, बुकिंग नहीं हुई", "kal subah", ""))
            assertEquals(s, VoiceYesNo.Other, voiceYesNo(s))
    }

    @Test fun devanagariStaysWholeWords() {
        // A split on "not a letter" cuts the vowel signs off and "नहीं" becomes pieces.
        assertEquals(listOf("नहीं", "आए"), voiceWords("नहीं, आए!"))
        // The nukta written precomposed or combined is the same word.
        assertEquals(VoiceYesNo.No, voiceYesNo("ग़लत"))
        assertEquals(VoiceYesNo.No, voiceYesNo("ग़लत"))
    }

    @Test fun commandsOnlyWhenSaidOnTheirOwn() {
        assertEquals(VoiceCommand.Skip, voiceCommand("skip"))
        assertEquals(VoiceCommand.Skip, voiceCommand("skip kar do"))
        assertEquals(VoiceCommand.Skip, voiceCommand("अगला"))
        assertEquals(VoiceCommand.Stop, voiceCommand("stop"))
        assertEquals(VoiceCommand.Stop, voiceCommand("band karo"))
        assertEquals(VoiceCommand.Stop, voiceCommand("बस"))
        // An answer that happens to contain the word.
        assertNull(voiceCommand("next week aayenge"))
        assertNull(voiceCommand("agle Monday aayenge"))
        assertNull(voiceCommand("haan"))
        assertNull(voiceCommand(""))
    }

    @Test fun theVisitDayTheWaySheWouldSayIt() {
        val zone = ZoneId.of("Asia/Kolkata")
        val now = ZonedDateTime.of(2026, 10, 25, 10, 0, 0, 0, zone) // Sunday
        fun daysAgo(d: Long) = now.minusDays(d).withHour(11).toInstant().toEpochMilli()
        val nowMs = now.toInstant().toEpochMilli()
        assertEquals("today", visitDayWords(now.withHour(9).toInstant().toEpochMilli(), nowMs, zone))
        assertEquals("yesterday", visitDayWords(daysAgo(1), nowMs, zone))
        assertEquals("on Thursday", visitDayWords(daysAgo(3), nowMs, zone))
        assertEquals("on 12 October", visitDayWords(daysAgo(13), nowMs, zone))
    }

    @Test fun neverReadsANumberOutAsAName() {
        assertEquals("this customer", spokenName("9829041237"))
        assertEquals("this customer", spokenName(null))
        assertEquals("this customer", spokenName("  "))
        assertEquals("Ganesh Chauhan", spokenName("GaneshChauhan"))
        assertEquals("Amit", spokenName("Amit"))
    }

    @Test fun theLastLineCountsWhatWasDone() {
        val one = VoiceSession(leads = listOf(lead()))
        val three = VoiceSession(leads = listOf(lead(), lead(), lead()))
        assertEquals("That's all. Thank you.", voiceSummary(one.copy(saved = 1)))
        assertEquals("That was the last one. All 3 visits are updated.", voiceSummary(three.copy(saved = 3)))
        assertEquals("That was the last one. 2 saved, 1 skipped.", voiceSummary(three.copy(saved = 2, skipped = 1)))
    }

    private fun lead() = VoiceLead(
        ask = AssistantAsk(kind = "visit_check", key = "visit_check:x", contactId = "x"),
        fromPrompt = false, visitWords = null, arrived = false,
    )
}
