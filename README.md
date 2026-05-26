# j-claw — LangChain4j Agentic side (JNation 2026)

Viktor's side of the **Codepocalypse Now** co-presented demo: a personal AI assistant,
**j-claw**, that declines speaker-dinner invitations without ever reusing an old excuse.
Same scenario, same domain model, same audience-visible TUI as Baruch's Koog side —
built with [`langchain4j-agentic`](https://docs.langchain4j.dev/). See `demo-spec.md`.

> The headline is Round 4: a four-phase pipeline (**identify → deploy → verify → refine**)
> driven by a **typed `CriticResult<T>`**, with per-phase models and per-phase tool slicing,
> plus LangChain4j's observability (live trace + HTML invocation report).

## Status

`./gradlew build` is green; Round 4 has been run end-to-end (identify → deploy picks the
comedy `VIKTOR_CLASSIC` → verify fails on the `JENNY_FROM_THE_BLOCK` tier → refine →
approve 👍 → deliver → HTML report). Versions pinned per the `langchain4j-agentic` tile:
core **1.15.0**, agentic/mcp **1.15.0-beta25**.

## Prerequisites

- **JDK 21** (the build uses a Java 21 toolchain).
- API keys for the providers your chosen models touch (the pipeline mixes both by default):
  - `OPENAI_API_KEY` — `identify` (gpt-4o-mini) and `verify` (o3)
  - `ANTHROPIC_API_KEY` — `deploy` / `refine` (claude-sonnet-4-5)
  - Single-provider? Override the per-phase models (see *Models* below).

## Quick start

```bash
# 1. Build the Quarkus mock MCP server (calendar + organizer tools) — needed by rounds 2–4
./gradlew :mocks:quarkusBuild

# 2. Seed the shared memory.sqlite with the three prior declines (§6)
./gradlew :agent-tools:seedMemory

# 3a. Run the TamboUI three-pane shell — use the launcher (NOT ./gradlew run; see below)
scripts/run.sh 4                   # headline pipeline in the TUI
scripts/run.sh 1                   # bare chatbot, etc.

# 3b. Or the plain console UI via Gradle (good for piping / quick checks)
./gradlew :round4-pipeline:run
JCLAW_UI=console scripts/run.sh 4
```

> **Why `scripts/run.sh` and not `./gradlew :roundN:run` for the TUI?** TamboUI needs a real
> terminal. The Gradle daemon has no TTY, so under `./gradlew run` JLine falls back to a
> "dumb terminal" and you get a **blank screen**. `scripts/run.sh` builds the install dist and
> execs the binary directly in your terminal (a real TTY). `./gradlew run` still works fine —
> it just uses the **console UI** (the default unless `JCLAW_UI=tamboui`).

The `run` tasks execute from the repo root and forward stdin, so `mocks/memory.sqlite`
and the mock jar resolve by relative path and the keyboard `y`/`n` reactions work.

## The four rounds (demo-spec §8)

| Round | Module             | What's new                                                                                                          | Entry point                       |
|-------|--------------------|---------------------------------------------------------------------------------------------------------------------|-----------------------------------|
| 1     | `round1-chatbot`   | Plain `AiServices` one-liner. No agentic module, no tools, no memory — the "this isn't an agent" before-picture.    | `io.gamov.jclaw.round1.Round1App` |
| 2     | `round2-tools-mcp` | One agent + `UserTools`/`ReadTools`/`WriteTools` + the mock MCP servers. **No memory** → reuses an overused excuse. | `Round2App`                       |
| 3     | `round3-memory`    | Round 2 + chat memory and `searchPriorExcuses`, both backed by `mocks/memory.sqlite`. Now it avoids used flavors.   | `Round3App`                       |
| 4     | `round4-pipeline`  | **The headline.** An LLM intent router (`conditionalBuilder`) in front of a four-phase typed `CriticResult` pipeline, per-phase models + tool slicing, observability.         | `Round4App`                       |

### Shared modules

- `common` — domain types (`ExcuseFlavor`, `PlausibilityTier`, `DeclineRequest`,
  `DeclineDeployment`, `CriticResult<T>`), the J.Lo prompts (§10), and the `Models` factory.
- `agent-tools` — the three ToolSets (§5), MCP stdio wiring (`McpBackends`), the SQLite
  memory (`SqlitePriorExcuseMemory`, `SqliteChatMemoryStore`, `MemorySeeder`), and the
  `TuiTraceListener` that drives the TRACE pane.
- `tui` — the `JclawUi` interface + always-works `ConsoleUi`.
- `tui-tamboui` — the TamboUI three-pane shell (§7), loaded reflectively (see *TUI*).
- `mocks` — the Quarkus stdio **MCP server** standing in for Baruch's binaries (§2).

## The pipeline (Round 4)

Each turn first hits an **LLM intent router** (`requestRouter`, a fast/cheap classifier —
`gpt-4o-mini` by default) that tags the message `DECLINE` or `FOLLOWUP`. A
`conditionalBuilder` routes `DECLINE` into the four-phase pipeline and `FOLLOWUP` into a
`ChatResponder` that answers from the persistent memory and **never sends anything** — so a
"why did you send it twice?" follow-up no longer triggers a second decline.

```
                          ┌─ FOLLOWUP ─▶ chatResponder ─▶ reply (no send)
router (classify) ─▶ cond ┤
                          └─ DECLINE  ─▶ identify ─▶ deploy ─▶ ┌─ verify ──(approved)──▶ deliver
                                                              │     │
                                                              │  (!approved, feedback)
                                                              │     ▼
                                                              └── refine ──▶ verify ...   (loop, max 3)
```

**Delivery is gated on the typed verdict.** `sendDeclineToOrganizer` runs only when the
critic actually approved a draft (`criticResult.successful()`). If the loop hits `maxIterations`
without an approval, j-claw holds the draft back, sends nothing, and says so — it never
delivers an unapproved excuse.

- `identifyDecline` — `String → DeclineRequest`. Tools: user + read. Model: **gpt-4o-mini**.
- `deployDecline` — `DeclineRequest → DeclineDeployment`. Tools: read + write, **no user
  tools** (silent commit). Model: **claude-sonnet-4-5**.
- `verifyDecline` — `DeclineDeployment → CriticResult<DeclineDeployment>`. Tools: user +
  read (this is the phase that pings the user 👍/👎). Model: **o3**.
- `refineDecline` — `(deployment, feedback) → DeclineDeployment`. Tools: read + write.
  Model: **claude-sonnet-4-5**.

Routing reads the typed verdict's scalar fields (`successful()`, `feedback()`, `tier()`).
The system returns the concrete `DeclineDeployment` from the scope. (Note: `CriticResult`'s
generic `input` field comes back as a `Map` because the type parameter is erased during
structured-output parsing, so we emit the scope's typed `deployment` instead — see the
comment in `Round4App`.)

## Models (Anthropic + OpenAI mix)

The spec names fictional models (GPT-5.2 / Sonnet 4 / O3); `Models` maps them onto real
ones and lets you override any phase via env var — handy for hot-swapping on a rate limit,
or running single-provider:

| Phase      | Default             | Env override           |
|------------|---------------------|------------------------|
| identify   | `gpt-4o-mini`       | `JCLAW_MODEL_IDENTIFY` |
| deploy     | `claude-sonnet-4-5` | `JCLAW_MODEL_DEPLOY`   |
| verify     | `o3`                | `JCLAW_MODEL_VERIFY`   |
| refine     | `claude-sonnet-4-5` | `JCLAW_MODEL_REFINE`   |
| rounds 1–3 | `claude-sonnet-4-5` | `JCLAW_MODEL_CHAT`     |

Provider is inferred from the model-name prefix (`gpt`/`o1`/`o3`/`o4` → OpenAI, else Anthropic).
All-OpenAI smoke test, for example:

```bash
JCLAW_MODEL_DEPLOY=gpt-4o-mini JCLAW_MODEL_VERIFY=gpt-4o-mini JCLAW_MODEL_REFINE=gpt-4o-mini \
  ./gradlew :round4-pipeline:run
```

## Mock MCP server (Quarkus)

`mocks` is a **Quarkus stdio MCP-server** app: the tools are plain `@Tool`-annotated methods
(`CalendarTools`, `OrganizerTools`). `./gradlew :mocks:quarkusBuild` produces
`mocks/build/quarkus-app/quarkus-run.jar`, which the agent launches over stdio. It exposes
all four mock tools in one server; the agent's ToolSets do the read/write/user slicing.

**Swapping in Baruch's real binaries (§2.3):** set `JCLAW_MCP_COMMAND` to his launch command
— no agent code changes.

## TUI (§7)

The audience-visible interface is the `JclawUi` seam with two implementations:

- **`ConsoleUi`** — always works; used for piped/headless runs and as fallback.
- **`TambouiUi`** (in `:tui-tamboui`) — the three-pane CHAT/TRACE/PROMPT shell, yellow
  (LC4J) header, `y`=👍 / `n`=👎. Built against TamboUI `0.2.1-SNAPSHOT`.

Selection: `JCLAW_UI=console|tamboui|auto` (default `auto` → TamboUI when a real terminal is
attached and the module is on the classpath, else console). Per `demo-spec` §12 the TamboUI
shell is really Baruch's deliverable; this implementation compiles against the real API but
its interactive behavior (key capture, repaint cadence) **must be verified in a real TTY** —
it can't be exercised from a Gradle/CI task.

## Observability (LangChain4j)

Three layers, narrated as part of the Round 4 reveal (see `demo-spec.md` §7b):

- **Tier 1 — per-call tokens + latency.** `UsageTracker` (a core `ChatModelListener` in
  `common/.../obs/`) is attached to *every* model by `Models`. It sums tokens across an
  agent's tool round-trips — which `AgentResponse.chatResponse()` can't, that's the last call
  only — and attributes them to the running agent via a thread-local set from the agent layer.
  A `TuiTraceListener` (an `AgentListener`, inherited by sub-agents) turns every subtask
  entry/exit and tool call into a TRACE-pane line, each ending with its token figure, e.g.
  `identifyDecline … 0.8s ✓ 3,004 tok · 3 calls`. Works in **all rounds** for free.
- **Tier 2 — loop-count + scope dump** (Round 4, post-run). `scope.agentInvocations(...)`
  gives the verify/refine convergence count and whether it `converged (approved)` or
  `stopped at max iterations (NOT approved)`; `scope.state()` dumps the shared blackboard
  (`declineRequest`, `deployment`, `criticResult`, `category`, …). A run-total token line
  follows.
- **Reports — two HTML artifacts written each decline:**
  - `round4-run.html` — LangChain4j's `HtmlReportGenerator`: **System Topology** (node types,
    return types, input/output key wiring) + **Execution History**. (In `1.15.0-beta25` this
    carries no token figures — hence the companion below.)
  - `round4-metrics.html` — our `UsageHtmlReport`: per-agent **token + latency breakdown**
    (calls, input/output/total tokens, a share bar, time), sorted by cost, with a reconciling
    TOTAL row, using the **actual** model each agent reported. Makes the "the reasoning critic
    spent 70% of the tokens" point visual.

Both HTML files are git-ignored (generated at runtime).

## Rounds as branches / worktrees

Everything lives on `main` as one multi-module build (so shared code stays shared and any
round runs from any checkout). For stage isolation, there's a branch per round; check them
out as worktrees so all four can run side-by-side without switching:

```bash
git worktree add ../jclaw-round4 round4
git worktree add ../jclaw-round3 round3
# ...then in each: ./gradlew :roundN-...:run
```

(If you prefer strictly stripped-down per-round trees, each branch is the place to remove
the other rounds' modules.)

## Things to verify before stage

- `ANTHROPIC_API_KEY` set (the default mix uses Claude for deploy/refine), and `o3` access
  for `verify` — otherwise override those phases.
- TamboUI shell in a real terminal (see *TUI*).
- Pre-warm the MCP subprocess (`:mocks:quarkusBuild` once) and confirm `mocks/memory.sqlite`
  is seeded.
