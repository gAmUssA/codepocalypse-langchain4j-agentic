# j-claw Demo Spec — JNation 2026 (LangChain4j-Agentic side, as built)

**Status:** IMPLEMENTED — Viktor's LangChain4j-Agentic side
**Talk:** Codepocalypse Now (Age of Agents) — JNation 2026, 2026-05-26
**Slot:** 45 minutes, co-presented
**Presenters:** Baruch Sadogursky (Koog side) / Viktor Gamov (LangChain4j Agentic side)

> This document started as Baruch's shared handoff contract and has been updated to
> describe **what Viktor's LC4J side actually builds**. Where the implementation
> deliberately deviates from the original shared contract, the deviation is called out
> inline (search "**Deviation**"). The cross-framework contract — typed domain shapes,
> per-phase tool slices, the J.Lo touchpoints — is still honored so the two sides read
> as the same app.

---

## 1. Premise

Both presenters build the **same agent** — a personal AI assistant called **j-claw** — that helps the user decline speaker dinner invitations. The user (Baruch on his side, Viktor on his) is a serial decliner; the agent's job is to draft a fresh excuse, stage backing evidence in the calendar, and notify the organizer — without reusing an excuse from any of the user's previous dinners.

Same scenario, same domain model, same audience-visible interface — two frameworks. **The point of the talk: agentic Java is real, and both Koog and LangChain4j Agentic produce essentially the same app.** The Java developer wins regardless of which side they pick.

Comedy hook: **j-claw is the agent Baruch actually needs.** Built for an audience of conference speakers, declining the JNation speaker dinner ON STAGE during the JNation speaker dinner timeslot. The organizer (**Roberto Cortez**) is also in the audience. The j-claw character is J.Lo–adjacent; specific touchpoints in §10.

---

## 2. Mock MCP servers (Quarkus MCP Server)

Both apps consume two mock MCP servers over **stdio**. The mocks live in `mocks/` of this repo.

**Deviation (ownership + tech):** rather than importing Baruch's shared Kotlin binaries, Viktor's side ships **self-contained stand-ins built with the Quarkus MCP Server extension** (`io.quarkiverse.mcp:quarkus-mcp-server-stdio`). Tools are CDI `@Singleton` beans with `@Tool`/`@ToolArg`; the server is packaged with `./gradlew :mocks:quarkusBuild` to `mocks/build/quarkus-app/quarkus-run.jar` and launched over stdio. This keeps the LC4J side runnable on its own. **To swap in Baruch's real binaries for the joint dry-run, set `JCLAW_MCP_COMMAND` to his launch command — no agent code changes** (see `McpBackends`). Both `calendar-mcp` and `organizer-mcp` tools are served by the **single** Quarkus process (one stdio server exposing all four tools).

### 2.1 calendar tools

```
getCalendar() → JSON array of CalendarEvent
createCalendarEvent(title, startIso, durationMin) → eventId
```

Canned `getCalendar()` payload (served fresh each call; runtime-created events are spliced in):

```json
[
  { "id": "jnation-2026-dinner",   "title": "JNation Speaker Dinner",    "start": "2026-05-26T20:00:00+01:00", "organizer": "Roberto Cortez",  "declined": false },
  { "id": "jnation-2025-dinner",   "title": "JNation Speaker Dinner",    "start": "2025-06-19T20:00:00+01:00", "organizer": "Roberto Cortez",  "declined": true },
  { "id": "devoxx-2025-dinner",    "title": "Devoxx BE Speaker Dinner",  "start": "2025-10-09T20:00:00+02:00", "organizer": "Stephan Janssen", "declined": true },
  { "id": "spring-io-2026-dinner", "title": "Spring I/O Speaker Dinner", "start": "2026-04-15T20:00:00+02:00", "organizer": "Sergi Almar",     "declined": true }
]
```

**Deviation (`declineReason` removed):** the original spec carried a `declineReason` on each declined event. It is **gone** from the calendar payload — the calendar shows *which* dinners were declined, never *which excuse* was used. The prior-excuse data lives **only in memory** (`searchPriorExcuses`, §6). Without this, `readCalendar` would leak the prior excuses and defeat Round 2's "I have no memory" gag.

`createCalendarEvent` returns a fresh `evt-xxxxxxxx` id and logs the title to stderr for the trace pane (so `"Quarkus — block"` surfaces live, §10).

### 2.2 organizer tools

```
getOrganizerSensitivity(name) → EASYGOING | NORMAL | TOUCHY
sendDecline(eventId, message)  → { "delivered": true, "deliveredAt": ISO }
```

Canned sensitivity: **`Roberto Cortez → EASYGOING`**; anyone else → `NORMAL`. (A `TOUCHY` entry is reserved for a live audience-Q&A bit.)

---

## 3. Domain types (LangChain4j)

Implemented as **Java records** with LangChain4j's `@Description` (the equivalent of Koog's `@LLMDescription`) so the JSON schema the model sees matches Baruch's side. Live in `common/.../domain/`.

```java
public enum ExcuseFlavor {
    EMERGENCY_MEETING,   // overused — JNation 2025
    FAMILY_OBLIGATION,   // overused — Devoxx 2025
    DEADLINE,            // unused, available
    HOTEL_ISSUE,         // overused — Spring I/O 2026
    JET_LAG_HONEST,      // unused, available — the "good" answer
    VIKTOR_CLASSIC,      // §10 — the comedy answer
}

public enum PlausibilityTier { AIRTIGHT, CREDIBLE, THIN, JENNY_FROM_THE_BLOCK }

public record DeclineRequest(
    @Description("Calendar event the user is declining") String eventId,
    @Description("Excuse flavors used at this venue or with these attendees in the last 90 days") List<ExcuseFlavor> recentlyUsedFlavors,
    @Description("Names of people attending who can corroborate or contradict a story") List<String> knownAttendees,
    @Description("Who organized the event — they will receive the decline") String organizerName) {}

public record DeclineDeployment(
    @Description("Excuse flavor selected") ExcuseFlavor flavor,
    @Description("Calendar event id created to back the story") String fakeCalendarEventId,
    @Description("The decline message that will go to the organizer") String messageToOrganizer,
    @Description("Hallway script — what to say if the organizer asks the next day") String hallwayScript) {}

// The flagship typed verdict — Viktor's equivalent of Koog's CriticResult<T>.
public record CriticResult<T>(
    @Description("true only if the decline is fresh and believable enough to send") boolean successful,
    @Description("Why it failed and how to adjust — null when successful") String feedback,
    @Description("The plausibility tier the deployment scored") PlausibilityTier tier,
    @Description("The artifact that was judged") T input) {
    static <T> CriticResult<T> pending();   // readState default
}
```

**Deviation (extra `tier` field + typed-`input` caveat):** `CriticResult<T>` carries an extra `PlausibilityTier tier` so the JENNY_FROM_THE_BLOCK joke is a first-class field, and a `pending()` factory used as the loop's `readState` default. Routing reads the **scalar** fields (`successful`/`feedback`/`tier`), which deserialize cleanly. The generic `input` field comes back as a `Map` (the type parameter is erased during structured-output parsing), so the pipeline emits the scope's concrete `deployment` (a real `DeclineDeployment`) as the branch output rather than `criticResult.input()`.

---

## 4. The four-phase pipeline (Round 4)

Same four phases, same per-phase tool slices. **Deviation (models):** the spec named fictional models (GPT-5.2 / Sonnet 4 / O3); we map them onto real ones, every default overridable via env so you can hot-swap on a rate-limit.

| Phase | Input → Output | Tools | Model (`JCLAW_MODEL_*` env) |
|---|---|---|---|
| `identifyDecline` | `request` → `DeclineRequest` | UserTools + ReadTools | `gpt-4o-mini` (`IDENTIFY`) |
| `deployDecline` | `DeclineRequest` → `DeclineDeployment` | ReadTools + WriteTools (NO user tools — silent commit) | `claude-sonnet-4-5` (`DEPLOY`) |
| `verifyDecline` | `DeclineDeployment` → `CriticResult<DeclineDeployment>` | UserTools + ReadTools | `o3` (`VERIFY`) |
| `refineDecline` | feedback → `DeclineDeployment` | ReadTools + WriteTools | `claude-sonnet-4-5` (`REFINE`) |

The **`deployDecline` having no user-facing tools is intentional** and narratively load-bearing: the agent commits silently, then `verifyDecline` is the one that pings the user 👍/👎.

### LC4J realization

```
sequenceBuilder(identifyDecline, deployDecline,
                loopBuilder(verifyDecline, refineDecline)
                    .maxIterations(3)
                    .exitCondition(scope -> scope.criticResult.successful()))
```

- The verify/refine loop is a **`loopBuilder`** with an `exitCondition` on the typed verdict and a hard `maxIterations(3)` cap — **not** a `@ConditionalAgent`. (The conditional builder is used one level up, for intent routing — see §4.1.)
- Identify reads `@V("request")` and writes `outputKey("declineRequest")`; deploy/refine write `outputKey("deployment")`; verify writes `outputKey("criticResult")`. The pipeline's output is the scope's `deployment`.
- A `feedbackBridge` `AgentListener` writes the critic's `feedback` into scope state so the refiner can read `@V("feedback")`, and captures the `DeclineRequest`/`deployment`/`category`/`reply` (because `conditionalBuilder` doesn't propagate the activated branch's output through `invoke()`).
- **Delivery is gated on the typed verdict.** After the human 👍, the **app** (not the verifier — it has no write tools) calls `sendDeclineToOrganizer` and persists the exchange **only if `criticResult.successful()`**. If the loop exhausts `maxIterations(3)` without the critic ever approving, j-claw shows the best draft labeled *NOT approved* and **holds it back — nothing is sent**. (With a real reasoning model on `verify` it converges; an all-cheap-model run tends to thrash and trip this gate, which is itself a good demo of why the verdict is typed.)

### 4.1 Intent routing — LLM-as-judge + conditional workflow (Round 4 addition)

**Deviation (new, beyond the original spec):** every user turn in Round 4 first hits an **input classifier** so a *follow-up* ("why did you send it twice?") isn't mistaken for a new decline (the double-send bug).

```
sequenceBuilder(requestRouter, conditionalBuilder(
    scope -> category == DECLINE   → declinePipeline (the §4 four-phase pipeline),
    scope -> category != DECLINE   → chatResponder))
```

- **`RequestRouter`** — an `@Agent` on the fast/cheap classifier model (`Models.classify()`, default `gpt-4o-mini`, env `JCLAW_MODEL_CLASSIFY`) returns a typed **`RequestCategory` { DECLINE, FOLLOWUP, UNKNOWN }**, `outputKey("category")`. Shows `route → DECLINE/FOLLOWUP` in the trace.
- **`conditionalBuilder`** routes `DECLINE` → the four-phase pipeline; `FOLLOWUP`/`UNKNOWN` (no side effects) → **`ChatResponder`**, which answers conversationally from persistent memory + ReadTools and never sends a decline.

This showcases two more LC4J primitives on the headline round (the conditional workflow and a typed classifier) and stops follow-ups from triggering a second delivery.

---

## 5. Tool slice

Three ToolSets. Constructor params (`@viktor` handle, MCP client, memory) are DI — the LLM never sees them.

| ToolSet | Axis | Tools |
|---|---|---|
| `UserTools` | Communicate with the user | `askUser`, `pingUserPrivate`, `awaitReaction` (👍/👎) |
| `ReadTools` | Read (no side effects) | `readCalendar`, `searchPriorExcuses` (memory), `getAttendeeList` (canned), `getOrganizerContact` |
| `WriteTools` | Write (real consequences) | `createCalendarEvent`, `sendDeclineToOrganizer` |

**Deviation (no human-in-the-loop before Round 4):** **Rounds 2 and 3 do NOT wire `UserTools`** — they run fully autonomously. `UserTools` (and the 👍/👎 `awaitReaction`) debut in **Round 4**, on the `identifyDecline` and `verifyDecline` phases. This makes Round 2's "agent acted without me, and can't even remember it" gag land, and reserves the human-in-the-loop reveal for the headline.

---

## 6. Memory contract

Both sides use the shared SQLite file at `mocks/memory.sqlite`, pre-seeded by `./gradlew :agent-tools:seedMemory`.

**The implementation deliberately separates two mechanisms in that one file** — the distinction is part of the Round 3 story:

1. **`prior_excuses` table → the `searchPriorExcuses` TOOL.** Three seeded prior declines (`EMERGENCY_MEETING`/Roberto, `FAMILY_OBLIGATION`/Stephan, `HOTEL_ISSUE`/Sergi). The agent calls this read tool to populate `DeclineRequest.recentlyUsedFlavors` and avoid a reused flavor. *This is a tool, not chat memory.*

2. **`conversation_turns` table → LangChain4j's `ChatMemory` API, PERSISTED.** `PersistentConversation` loads a **clean transcript** (user + assistant text only) into a live `MessageWindowChatMemory`, and appends each new exchange. Seeded with one prior-year turn (JNation 2025) so j-claw can recall a conversation **from a previous session**. This is **Round 3's headline** — showing off the LC4J ChatMemory API, persistent across runs.

**Deviation (clean transcript, not a raw `ChatMemoryStore`):** persisting and replaying the *full* message history (with tool-call/tool-result messages) crashes OpenAI with an invalid `messages[*].role` error. `PersistentConversation` stores only the clean user/assistant text and preloads it into a `MessageWindowChatMemory` window, sidestepping the replay corruption while still demonstrating cross-session recall.

**Why this matters:** memory is what makes the job *hard* (pick a fresh excuse) and is the payoff to Round 2's no-memory gag. Round 4 keeps the ChatMemory API: `identifyDecline` and `chatResponder` use the persistent conversation; the internal pipeline phases use plain in-memory windows.

---

## 7. TUI interface contract

The audience-facing UI is **TamboUI** (`dev.tamboui:tamboui-toolkit`, 0.2.1-SNAPSHOT — `jbaruch/tamboui` Tessl tile) for visual parity with Baruch's side.

**Deviation (two UI backends):** there's a `JclawUi` interface with two implementations selected by `UiFactory`: a plain **`ConsoleUi`** (the default, robust for piped/headless runs and screen-shares) and the full three-pane **`TambouiUi`** (`JCLAW_UI=tamboui`). Use `scripts/run.sh N` to launch a round in the TamboUI shell from a real terminal.

### Layout — three panes

```
┌─ j-claw ─────────────────────────────────────────────────┐
│  CHAT      (user types, agent replies; word-wrapped)     │
├──────────────────────────────────────────────────────────┤
│  TRACE     (subtasks, tool calls, models, durations, tok)│
│  ▸ identifyDecline   gpt-4o-mini   0.8s  ✓  3,004 tok    │
│    └ searchPriorExcuses → 3 hits                         │
│  ▸ route → DECLINE                                       │
│  ▸ verifyDecline      o3                ⟳                │
├──────────────────────────────────────────────────────────┤
│  PROMPT    (input + 👍/👎 reaction)                       │
│  > _                                                     │
└──────────────────────────────────────────────────────────┘
```

### Behavior (as built)

- **CHAT** scrolls, word-wrapped; **TRACE** is driven by `TuiTraceListener` (an LC4J `AgentListener`) — every subtask entry/exit and tool call appears live, plus `🧠 ChatMemory: loaded N turns` and `route → …` notes.
- **PROMPT** is the only input. **`y` = 👍, `n` = 👎**; `awaitReaction` blocks on the keystroke (Round 4 only).
- **Focus & scrolling:** Tab cycles panes (framework focus manager); mouse wheel and arrow keys scroll the focused pane. Mouse capture is enabled. (Fixed per `jbaruch/tamboui` PR #2 rules: focusable elements need an `.id()`, mouse capture must be on for scrollables, persistent stateful list elements.)
- **Active-pane indicator:** focused pane gets a thick bright border + colored title; inactive panes get a grayed title.
- **Thinking spinner** with rotating verbs while the agent works; header color **yellow** (Viktor's LC4J side).

### Render-thread discipline
Per the tamboui `render-thread-discipline` rule: the runner owns the render thread; agent callbacks hop back via `runOnRenderThread`.

---

## 7b. Observability stack (what we can demonstrate)

Three layers, narrated as part of the Round 4 reveal — chosen because each reinforces a point the talk already makes (provider cost mix, the shared blackboard, the typed verify/refine loop).

- **Tier 1 — per-call tokens + latency** (`UsageTracker`, a core `ChatModelListener` in `common/.../obs/`, attached to *every* model by `Models`). It sums tokens across an agent's tool round-trips (which `AgentResponse.chatResponse()` can't — that's the last call only) and attributes them to the running agent via a thread-local set from the agent layer. Every TRACE line ends with its token figure, e.g. `identifyDecline … 0.8s ✓ 3,004 tok · 3 calls`. Works in **all rounds** for free.
- **Tier 2 — loop-count + scope dump** (Round 4, post-run). `scope.agentInvocations("verifyDecline").size()` gives the convergence count (`loop: 4 verify pass(es), 3 refinement(s) → converged (approved)` / `→ stopped at max iterations (NOT approved)`), and `scope.state()` dumps the shared blackboard (`declineRequest`, `deployment`, `criticResult`, `category`, `feedback`). A run-total line follows: `tokens this run: 60,638 (in 58,381 / out 2,257) across 30 model call(s)`.
- **Reports — two HTML artifacts written each decline:**
  - `round4-run.html` — LangChain4j's `HtmlReportGenerator.generateReport(...)`: **System Topology** (each node's type, return type, and input/output key wiring) + **Execution History**. (In `1.15.0-beta25` this carries no token figures — hence the companion below.)
  - `round4-metrics.html` — our `UsageHtmlReport`: per-agent **token + latency breakdown** (calls, input/output/total tokens, a share bar, time), sorted by cost, with a reconciling TOTAL row, using the **actual** model each agent reported. Makes the "the reasoning critic spent 70% of the tokens" point visual.

Tier 3 (OpenTelemetry/Micrometer export) was considered but not wired — verify artifact/stability before betting a live demo on it.

---

## 8. 45-minute beat plan

| Time | Beat | LC4J side state |
|---|---|---|
| 0:00–4:00 | Cold open + side-picking | — |
| 4:00–9:00 | **Round 1 — chatbot in 5 min** ⇄ | `round1-chatbot`: plain `AiServices` one-liner, prompt → text. No tools/memory. |
| 9:00–10:00 | Pivot: *"this isn't an agent"* | — |
| 10:00–18:00 | **Round 2 — tools + MCP** ⇄ | `round2-tools-mcp`: one agent, Read+Write tools, both mock MCP tools. **No memory, no human-in-the-loop** — sends a decline autonomously (reuses an overused flavor; `searchPriorExcuses` empty) and, challenged, genuinely can't recall ("I have no memory"). Follow-ups handled via prompt → no second send. |
| 18:00–23:00 | **Round 3 — memory** ⇄ | `round3-memory`: Round 2 + **persistent `ChatMemory`** (the LC4J API headline) and the `searchPriorExcuses` tool. Recalls last year's dinner, avoids reused flavors, stops gaslighting. |
| 23:00–25:00 | **Tessl Secret Weapon interlude** | Baruch flashes the langchain4j-agentic + tamboui tiles that produced both apps. |
| 25:00–37:00 | **Round 4 — domain modeling + subtooling (THE HEADLINE)** ⇄ | `round4-pipeline`: input classifier → conditional route → four-phase `identify → deploy → verify/refine` loop on the typed `CriticResult`. Picks `VIKTOR_CLASSIC` (laugh), fails verify at `JENNY_FROM_THE_BLOCK`, refines to a fresh flavor, 👍, sends (only if the critic approved — else held back). TRACE shows per-agent tokens; topology + token-metrics HTML written. |
| 37:00–40:00 | The verdict (both win) | comparison table |
| 40:00–43:00 | The winner is the Java developer | — |
| 43:00–45:00 | Bookend — j-claw declines a final invite from the audience | — |

Both apps reach each ⇄ at the same wall-clock time. Each round is a **separate Gradle module and a git branch** (built 4→1), so we switch instantly on stage without recompiling.

---

## 9. Gradle module layout (as built)

`rootProject = jclaw-lc4j`. Each round is an `application` entry point; shared code is factored out.

```
jclaw-lc4j/
├── settings.gradle.kts
├── common/             ← domain types, Models factory, Prompts (J.Lo touchpoints)
├── mocks/              ← Quarkus MCP Server stand-ins (calendar + organizer tools)
├── agent-tools/        ← ToolSets, MCP client, memory, AttendeeData, trace listener, seeder
├── tui/                ← JclawUi interface + ConsoleUi + UiFactory
├── tui-tamboui/        ← TambouiUi (three-pane shell)
├── round1-chatbot/     ← plain AiServices
├── round2-tools-mcp/   ← + tools + mock MCP (no memory, no HITL)
├── round3-memory/      ← + persistent ChatMemory
└── round4-pipeline/    ← + classifier/router + four-phase pipeline (THE headline)
```

Run on stage with `scripts/run.sh 4` (builds the install dist and execs the binary in a real TTY — `./gradlew run` does **not** work for TamboUI: the daemon has no terminal). `scripts/smoke.sh` is a keyless build/MCP/memory check.

---

## 10. J.Lo touchpoints (verbatim)

Identical on both sides so the jokes land in stereo.

### System prompt opener (Viktor variant, `Prompts.SYSTEM_OPENER`)

> *You are j-claw. You help Viktor decline speaker dinners. Don't be fooled by the rocks that they got — he's still Viktor from the block, and he doesn't want to go.*

### `ExcuseFlavor.VIKTOR_CLASSIC`

When picked, `messageToOrganizer` must contain the literal `"I have to go check on the cold start times"` and the backing `createCalendarEvent` title must be `"Quarkus — block"`. Enforced in `Prompts.HOUSE_RULES`. (This is Viktor's rename of Baruch's `BARUCH_CLASSIC` / `"take care of Jenny"` / `"Jenny — block"`.)

### `PlausibilityTier.JENNY_FROM_THE_BLOCK`

The worst tier — `verifyDecline` returns `successful = false` whenever the deployment scores it, and VIKTOR_CLASSIC always scores it. **The tier name stays identical on both sides** (it's the shared joke, not user-specific).

That's the J.Lo budget. Don't add more.

---

## 11. Decisions Viktor made (the original §14 open questions, answered)

- **TUI:** TamboUI, as recommended (with a `ConsoleUi` fallback for headless/piped runs and screen-share reliability).
- **ChatMemory:** LC4J `MessageWindowChatMemory` fronting a custom **persistent** store over the shared `mocks/memory.sqlite` (`PersistentConversation`) — clean transcript only, to avoid the OpenAI tool-replay crash. `searchPriorExcuses` is a separate **tool** over the `prior_excuses` table in the same file.
- **Personal-joke flavor:** `VIKTOR_CLASSIC` ("cold start times" / "Quarkus — block").
- **Organizer / Q&A seeds:** JNation organizer is **Roberto Cortez** (EASYGOING). Attendee lists are baked with **real conference speakers** (JNation/Devoxx BE/Spring I/O). A `TOUCHY` sensitivity entry is reserved for a live audience bit.
- **Models:** Anthropic + OpenAI mix — `gpt-4o-mini` (identify/classify), `claude-sonnet-4-5` (deploy/refine/chat), `o3` (verify). All env-overridable (`JCLAW_MODEL_*`).
- **Pipeline shape:** `sequenceBuilder` + `loopBuilder` (verify/refine, `maxIterations(3)`, typed `exitCondition`); `conditionalBuilder` + classifier for intent routing.

---

## 12. Cross-framework contract (still honored)

Even with the deviations above, these stay aligned with Baruch's side:

- The **typed domain shapes** (`DeclineRequest`, `DeclineDeployment`, the `CriticResult`/`VerifyResult` verdict) and their `@Description` schemas.
- The **per-phase tool slice** (read vs write vs user) and the silent-commit `deployDecline`.
- The **J.Lo touchpoints** (§10), including the shared `JENNY_FROM_THE_BLOCK` tier name.
- The **shared `mocks/memory.sqlite`** location and the three seeded prior declines.
- **MCP over stdio**, swappable to Baruch's binaries via `JCLAW_MCP_COMMAND`.

---

## 13. Verification

- **Keyless:** `scripts/smoke.sh` — full build, single `langchain4j-core` version, Quarkus MCP server advertises all four tools over stdio and returns the Roberto Cortez calendar, and `memory.sqlite` seeds 3 prior declines.
- **Live (needs `OPENAI_API_KEY` / `ANTHROPIC_API_KEY`):**
  - **R2:** "Decline the JNation 2026 dinner" → sends once. Then "bro, why'd you send it twice?" → replies **without** a second `sendDeclineToOrganizer`, admits no memory.
  - **R3:** ask about a dinner discussed "last year" → recalls it from persistent memory; a decline avoids the seeded flavors.
  - **R4:** "Decline …" → trace shows `route → DECLINE` then the full pipeline (VIKTOR_CLASSIC → JENNY_FROM_THE_BLOCK → refine → 👍 → send) with per-agent token counts, a loop-count + scope dump, and two HTML reports (`round4-run.html` topology, `round4-metrics.html` token breakdown). If the critic never approves, j-claw says *held back* and sends nothing. A follow-up → `route → FOLLOWUP`, chat reply from memory, no pipeline, no second delivery.

---

## 14. Fallback

If any round slips on stage: **Round 3 live + recorded Round 4 video** as insurance. Speaker-room sync (30 min before stage): display sanity check, MCP server health check, `memory.sqlite` pre-seed verified.

---

**Original contract locked:** 2026-05-25 · **LC4J side implemented:** 2026-05-26 (show day)
**Baruch:** Koog side · **Viktor:** LangChain4j-Agentic side (this document)
