# Cursor — handoff #2 from Claude Code (25 Oct 2026). Paste this as your prompt.

This continues `docs/CURSOR_HANDOFF.md` (handoff #1, written 24 Oct at 4 PM IST). Handoff #1 still
holds for the product, the rules, how work ships and the old traps. **Read #1 first, then this.**
This file covers only what changed after #1: PRs **#565 to #569**, all merged to `main` between
24 Oct evening and 25 Oct 12:30 PM IST. If anything here disagrees with the code or the database,
trust the code and the database, and say so in your reply.

---

## 0. Corrections to handoff #1
1. **The next migration number is `0239`**, not 0236.
   - 0236 and 0237 are applied.
   - **0238 is written and merged but NOT applied** (see section 2).
2. **PR #565 is merged.** Besides the 45s AI deadline and OpenRouter, it also carried "One Today's
   Plan" (section 1A), which was added to that PR after #1 was written.
3. **The AI chain changed** (section 1B): Groq now moves to its next model on any 429.
4. **Read the top 6 entries of `docs/AGENT_SYNC.md`.** They are the long form of this file.

---

## 1. What was built since handoff #1

### A. One Today's Plan for three windows (PR #565, migration 0236, applied)
- **Founder's ask:** the telecaller's day should look the same everywhere.
- **`rep_plan()`** (SQL, migration `0236_one_plan_for_the_day_in_the_app_the_web_and_her_whatsapp.sql`)
  is the ONE source for:
  - the Android Home,
  - the web app at `/app`,
  - the telecaller's own Daily Pulse WhatsApp (`supabase/functions/_shared/repplan.ts`).
- **Sections, with the same names and counts in all three:**
  - Call now. Its order is `v_lead_workstate.call_tier`, the Android 5-tier rule.
  - "You said you would": promises taken from recorded calls.
  - "Waiting for your reply": buyers who wrote on WhatsApp.
  - Visits.
  - Drafts: after-call WhatsApps ready to approve.
- **Files:**
  - Web app: `admin/app/app/TeleApp.tsx`, `admin/lib/tele/{data,types,work,demo}.ts`.
  - Android: `data/Models.kt` (`DayPlan`, `PlanVisit`, `PlanCall`…), `data/Repository.kt`,
    `ui/MainViewModel.kt` (`loadDayPlan`), `ui/TelecallerScreens.kt`.
  - WhatsApp: `pulse-broadcast/index.ts`, `_shared/pulse.ts`.
- **Rules (in CLAUDE.md):**
  - Never build a list for one window only.
  - Never print "+N more" without showing where the N are.
  - A telecaller gets HER plan, not the founder's report about her (`repText` is the founder's).

### B. "Talk to the coach": the site-visit question out loud (PR #566, no migration)
- **Founder's ask:** a talking coach that asks whether the site visit happened and updates the CRM.
- **Edge function `coach-voice`:**
  - Request: POST `{contact_id, said, previous?, asked?, name?}`.
  - It reads what she SAID (Hindi in Devanagari, Hinglish or English) into the visit card's own
    outcome codes.
  - The pure half is `supabase/functions/_shared/coachvoice.ts`: `SYSTEM`, `normalize`,
    `parseNextAt`, `sayBack`, `whenText`.
  - **The line read back to her is built by code (`sayBack`), never by the model.**
  - It uses `chatJson` with `prefer: groq first` and `timeoutMs: 12_000`, because someone is
    holding a phone.
  - A service-key call with `{test:true, …}` skips the lead read, for dry runs.
  - Guard test: `supabase/tests/coachvoice.test.mts`. It runs in `supabase-deploy.yml` with Node
    type stripping.
- **Android, `ui/VoiceCoach.kt`:**
  - `CoachSpeaker` is the phone's own text-to-speech: en-IN, switching to hi-IN when a line
    contains Devanagari.
  - `CoachListener` is `SpeechRecognizer`, hi-IN first, then en-IN.
  - Yes / no / skip / stop are read on the phone from word lists.
    - The lists are NFC-normalised, and words are split on non-letters while keeping `\p{M}`, so
      "नहीं" stays whole.
  - The sheet is `VoiceCoachSheet`.
- **Where it opens:** the visit card's "Answer by voice", or Home's "Waiting on an outcome".
- **Saving:** NOTHING saves until she says yes or taps Save. It then saves only through
  `MainViewModel.saveVisitOutcome`, the same lines the card buttons use. **Never give voice a save
  path of its own.**
- **Manifest:** `<queries>` for `RecognitionService` and `TTS_SERVICE`.
- **`_shared/chat.ts`:**
  - Groq moves to its next model on 404, ANY 429, "decommissioned", or 400 `json_validate_failed`.
  - `chatJson` takes a per-call `prefer` and `timeoutMs`.

### C. Each telecaller's own daily plan: one switch per person (PR #567)
- **Founder's ask:** any telecaller can get her own plan on WhatsApp, and the admin decides who.
- **Admin, Daily Pulse → each company's "Send this to WhatsApp automatically" card:** a
  "Telecallers' own daily plan" list (`admin/app/dashboard/pulse/AutoSend.tsx`, `RepPlans`). Each
  row has:
  - an On/Off switch,
  - the number, prefilled from her profile or her linked WhatsApp and labelled with which,
  - the send hour,
  - Preview and Send now.
  - Rows for people who are no longer telecallers can be switched off.
- **Preview** is `pulse-broadcast` with `{rep_plan:true, salesperson_id, company_id}`.
- **Rules:**
  - Never auto-enrol a rep, and never switch one on from code.
  - New telecallers start off.
- **Also in this PR:** `android/gradle.properties` gives Gradle and the Kotlin daemon 4 GB each.
  At 2 GB, CI failed with "Not enough memory to run compilation". Keep it at 4 GB.

### D. The coach calls every telecaller twice a day (PR #568, migration 0237, applied)
- **Founder's ask:** the coach should be a "project manager" on every telecaller's app. A morning
  call like big companies do, and a check-in at 4–5 PM.
- **They are two new kinds in the ONE assistant engine (`MainViewModel.tickAssistant` →
  `coachCallAsk`). There is no second scheduler.**
  - `morning_call`: 9 AM to 12 noon.
  - `evening_call`: 4:30 PM until the day-review hour, and only on a day she has made at least
    one call.
  - Once a day each, and outside the 5-question daily cap.
  - They ring only after `rep_plan()` has loaded. Ringing refreshes the plan and the pending
    visits.
- **`ui/CoachCall.kt`:**
  - The script is built in code from her plan and numbers by `morningLines`, `eveningLines`
    and `callAgenda`. **No model writes the script, and a line is said only when its list has
    someone in it.**
- **The call itself** (`MainViewModel`: `coachCallAnswer`, `voiceCallHeard`, `voiceCallStart`,
  `voiceCallVisits`, `voiceCallQuestion`):
  - Answer opens the voice sheet in `VoicePhase.Brief`.
  - She can say "start", which opens her first lead (`callFirstLead`).
  - She can ask anything. That goes to rep-coach `ask`, with at most 3 questions per call, cut
    for speech by `forSpeech`.
  - "bas" / "kuch nahi" ends the call.
  - In the evening, "yes" walks her visits waiting on an outcome, one by one, through the voice
    flow from B.
- **Settings → AI → "Coach calls"** (`AppPrefs.coach_calls`, default on).
- **Logging:** every call is logged in `rep_prompts` (`answered` / `read` / dismissed), so
  `v_rep_discipline` shows whether she picks up. Migration 0237 widened `rep_prompts_kind_check`.
- **First real use:** Nidhi answered her morning call on 25 Oct.

### E. The coach learns from the team's calls, and its call looks like a call (PR #569, migration 0238, NOT applied)
- **Founder's ask:** the coach's brain and persona should keep getting stronger on their own from
  the telecallers' conversations. And the "coach is calling" screen should look better.
- **Brain: the buyer book** (`win-harvest` mode `book`; pure half in `_shared/buyerbook.ts`).
  - **Input:** each company's last 30 days of calls, using the summary and `suggested_disposition`
    of calls of 45s or more.
  - **Output:** what buyers keep saying that holds a sale back, and what the rep said on the calls
    where the buyer still MOVED FORWARD. Moved forward means a site visit, real interest, or a
    next call agreed (`ai_actions.promise_at`).
  - **Trust rules:**
    - The model cites numbered notes, and code counts the citations. A worry needs 3 or more.
    - A reply is kept only if it comes from a moved-forward call that raised that same worry.
      Otherwise the book says "no call has moved past this yet".
  - **Guard test:** `supabase/tests/buyerbook.test.mts`, in the deploy workflow.
  - **Storage:**
    - `knowledge_chunks` with `source_kind='objection'`. This is the ONE brain, so
      `match_knowledge` gives it to every rep in that company.
    - `buyer_book` (table, 0238) is only the manager's copy.
    - The book is rebuilt whole each night. A failed night keeps yesterday's.
    - Cron `buyer-book-nightly` runs `*/10 15 * * *` UTC (8:30 to 9:20 PM IST), 2 companies a
      run. It needs at least 20 summarised calls.
- **Persona: her focus** (`rep-persona`, nightly at 9:30 PM IST).
  - `persona.focus = {habit, say, set_at}`: ONE habit and the exact words to say. It is kept 7
    days.
  - After that, her newest calls are checked against it (`better` / `same` / `not_seen`). The
    result goes into `persona.focus_history` (last 4), and a new focus is set.
  - The "say" line may reuse a buyer-book reply.
- **`rep-coach`:**
  - `coachMemory()` reads her persona and the company book.
  - The panel adds `focus {habit, say, isNew}`, `lastFocus {habit, result}` (only on a new
    focus's first day) and `learned {buyer, reply, calls}` (one book line a day, in turn).
  - The daily tip and the `ask` answers are aimed at her `watch_out` and focus (`aboutHer()`).
- **Android:**
  - **The morning call says:**
    - how last week's focus went, only if the result was `better` or `same`;
    - her focus with the words to say, which replaces the general tip;
    - one team lesson.
  - **The 4:30 check-in** reminds her of her focus.
  - **The ringing screen:**
    - It is a full-screen `Dialog` on the phone's own dark call surface (`AppColors.Call`).
    - The coach sits in pulsing rings, with "On this call" agenda rows (`callAgenda`, at most 5).
    - Read instead uses `CallToggle`. Not now (red) and Answer (green, breathing) use
      `RoundCallButton`. Both are reused from `SoftphoneScreen.kt`.
  - **Read instead** shows the lines as icon rows. While the plan is spoken, the talk sheet shows
    the agenda rows.
- **Admin, AI Coach page:**
  - `coach/BuyerBook.tsx`, "What the coach learned from your calls". The super admin sees all
    companies with a picker, and RLS keeps a company admin inside their own company.
  - `RepPersona.tsx` shows the focus and earlier focuses with their results.
  - `KnowledgeBase.tsx` has the anchor `#knowledge-base`.

---

## 2. Live state, checked 25 Oct about 12:40 PM IST
- **Migrations:**
  - 0236 is applied (`rep_plan()` exists).
  - 0237 is applied (the kind check includes `morning_call` and `evening_call`).
  - **0238 is NOT applied.** The MCP `apply_migration` timed out twice waiting for the founder's
    approval tap.
  - So `buyer_book` does not exist and the `buyer-book-nightly` cron is missing.
  - The functions are already deployed. They treat the missing table as "nothing learned yet", so
    nothing is broken, it is only dormant.
- **Personas:** 6, and none has a `focus` yet.
  - Tonight's `rep-persona-nightly` run sets the first focuses. It does NOT need 0238.
  - It only rebuilds reps with new recorded calls since their last build, and needs 5 or more
    calls in 21 days.
- **Own daily plan on WhatsApp:** Nidhi is ON (7 PM). Ankita and Shweta are OFF.
- **Founder switches:** `platform_automation.rep_weekly_on = false` (Monday report card) and
  `rep_review_on = false`.
- **Deploys from main `5b840dc`:**
  - "Deploy Supabase functions" is green, so all functions are live.
  - "Admin typecheck" is green.
  - The Android build was still running when this was written. **Check run `40171232766`.**
- **AI providers on 25 Oct:**
  - Groq works and walks its models.
  - Mistral answers 429.
  - Cerebras answers 402.
  - OpenRouter has no key.
  - Gemini answers 503.
  - Groq is effectively the only working provider. Handoff #1 section 6 still applies.

---

## 3. What is next (in this order)
1. **Apply 0238.**
   - Either the founder approves the MCP prompt, or they run
     `supabase/migrations/0238_the_coach_learns_from_the_teams_calls.sql` in the SQL editor.
   - Then check that the objects exist: `to_regclass('public.buyer_book')`, and
     `cron.job where jobname='buyer-book-nightly'`.
   - Build the first book now instead of waiting for 8:30 PM. POST to `win-harvest` with the
     service key and `{"mode":"book","company_id":"<id>"}`.
     - Look up Fanbe's id in `companies`. Fanbe has about 1,000 summarised calls a month, and
       the other companies are far below.
     - Read the result. Then look at `buyer_book` for sense: real buyer words, and replies that
       quote real offers.
2. **Check the APK.** Make sure main's Android build is green and the release
   `android-latest` has a new `app-debug.apk`. If it is red, fix it first; nothing else matters
   until it is green.
3. **The coach only rings while the app is open.**
   - It is an in-app prompt of the assistant engine. A rep who opens the app at 1 PM misses the
     morning call.
   - Next step: a 9 AM / 4:30 PM notification, "Your coach is calling", that only OPENS the app.
     `tickAssistant` must still decide; do not build a second scheduler.
4. **CI does not run unit tests.** `VoiceCoachTest` and `CoachCallTest` exist but CI never runs
   them. Add `./gradlew testDebugUnitTest` to `android.yml`, or run it where an SDK exists.
5. **The shared AI chain migration** (handoff #1 section 6) is still the big one.
   - Already moved: `coach-voice` (`chatJson` + `prefer`), `rep-persona` and the buyer book
     (`askJson`).
   - Still on their own `groqJson`: `rep-coach` and `win-harvest`'s per-lead harvest.
6. **Learn from questions.** Questions the coach answered badly (`coach_qa`, `knowledge_gaps`) are
   not yet fed back into the book. Promote only answers a manager confirmed. Never auto-promote.
7. **Founder decisions, not code:**
   - the Monday report card switch;
   - who else gets their own daily plan;
   - a new Gemini or Cerebras key.

---

## 4. New traps (learned since handoff #1)
- **MCP `apply_migration`** pops an approval on the founder's phone and times out after 60s if
  nobody taps.
  - Do not retry it in the same turn. Tell the founder, and wait for them to reply.
  - The SQL file in `supabase/migrations/` must be exactly what is applied.
- **Your sandbox may be blocked from Google Maven (`dl.google.com`).** Then there is no local
  Android SDK and no way to look inside the Compose icon jar.
  - Use only Material icons the app already uses (grep `Icons\.`), or let CI tell you.
  - `Icons.AutoMirrored.Outlined.List` sits fine next to Kotlin's `List<…>` type. `AppRoot.kt`
    does both.
- **A Kotlin `when` on a String with no `else`, as the last expression of a lambda,** can be read
  as an exhaustive expression and fail to compile. Add `else -> Unit`.
- **Public vs internal in Kotlin.** A public data class, like `VoiceSession` in `AppState`, cannot
  hold an `internal` type. `CallLine` and `CallTopic` are public for that reason.
- **The coach never says what the data does not show.**
  - No "0 buyers are waiting".
  - "You got better" only when the result is `better`.
  - Her focus replaces the general tip; never both.
  - Keep that rule when you add lines.
- **Groq JSON mode sometimes returns 400 `json_validate_failed`.** The chain already moves on;
  do not add your own retry loop on top.
- **GitHub job logs:** `gh api` cannot follow the job-log redirect. Use the GitHub MCP
  `get_job_logs` tool (`failed_only`).
- **pg_net responses** (`net._http_response`) expire after a few hours. Read the result soon after
  a test call.
- **Voice input:**
  - `SpeechRecognizer` returns Hindi in Devanagari.
  - Any word list for her speech needs both the Roman and the Devanagari form, NFC-normalised.
- **The founder may merge a PR before its Android CI finishes.** After every merge, watch the main
  build and the release.

---

## 5. Done means
Same as handoff #1 section 8, with one change: **the next migration is `0239`.**
- Code is type-checked: `cd admin && npx tsc --noEmit`, a syntax check of the edge function, and
  CI's APK green.
- Pushed to your own branch, with a PR open to `main`.
- A new entry at the top of `docs/AGENT_SYNC.md`.
- Your reply says plainly what is live, what waits on a merge, and what waits on the founder.
