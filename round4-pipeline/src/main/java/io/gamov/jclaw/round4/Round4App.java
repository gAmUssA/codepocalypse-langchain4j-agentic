package io.gamov.jclaw.round4;

import dev.langchain4j.agentic.AgenticServices;
import dev.langchain4j.agentic.UntypedAgent;
import dev.langchain4j.agentic.observability.AgentMonitor;
import dev.langchain4j.agentic.observability.AgentResponse;
import dev.langchain4j.agentic.observability.AgentListener;
import dev.langchain4j.agentic.observability.HtmlReportGenerator;
import dev.langchain4j.memory.chat.MessageWindowChatMemory;
import io.gamov.jclaw.config.Models;
import io.gamov.jclaw.tools.PersistentConversation;
import io.gamov.jclaw.domain.CriticResult;
import io.gamov.jclaw.domain.DeclineDeployment;
import io.gamov.jclaw.domain.DeclineRequest;
import io.gamov.jclaw.tools.McpBackends;
import io.gamov.jclaw.tools.PriorExcuseMemory;
import io.gamov.jclaw.tools.ReadTools;
import io.gamov.jclaw.tools.SqlitePriorExcuseMemory;
import io.gamov.jclaw.tools.TuiTraceListener;
import io.gamov.jclaw.tools.UserTools;
import io.gamov.jclaw.tools.WriteTools;
import io.gamov.jclaw.tui.JclawUi;
import io.gamov.jclaw.tui.UiFactory;

import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Round 4 — THE HEADLINE (demo-spec §8, 25:00–37:00).
 *
 * <p>The four-phase pipeline identify → deploy → verify → refine, driven by a typed
 * {@link CriticResult}{@code <DeclineDeployment>}. Each phase gets its own model
 * (Anthropic + OpenAI mix) and its own slice of tools — crucially, {@code deployDecline}
 * has NO user-facing tools (silent commit), so it's {@code verifyDecline} that pings the
 * user 👍/👎. The verify/refine loop exits when the typed verdict says {@code successful}.
 *
 * <p>Control flow (spec §4 edges) realized as {@code sequence(identify, deploy, loop)}
 * where {@code loop(verify, refine)} exits on {@code criticResult.successful()}:
 * <pre>
 *   verify  → finish  when successful (emit criticResult.input(), a typed DeclineDeployment)
 *   verify  → refine  when !successful (feedback bridged into scope)
 *   refine  → verify
 * </pre>
 *
 * <p>LC4J observability is a first-class part of the reveal: a {@link TuiTraceListener}
 * drives the TRACE pane live, and an {@link AgentMonitor} + {@link HtmlReportGenerator}
 * write an HTML invocation tree at the end.
 */
public final class Round4App {

    private static final String MEMORY = System.getenv().getOrDefault("JCLAW_MEMORY", "mocks/memory.sqlite");

    public static void main(String[] args) throws Exception {
        JclawUi ui = UiFactory.create("j-claw · LangChain4j Agentic · Round 4");

        McpBackends mcp = new McpBackends();
        PriorExcuseMemory memory = new SqlitePriorExcuseMemory(Path.of(MEMORY));

        // ToolSets (§5). Constructor params (telegram id, MCP handle, memory) are DI — hidden from the LLM.
        UserTools userTools = new UserTools(ui, "@viktor");
        ReadTools readTools = new ReadTools(mcp, memory);
        WriteTools writeTools = new WriteTools(mcp);

        // Per-phase model labels for the trace pane.
        Map<String, String> modelLabels = Map.of(
                "requestRouter", "gpt-4o-mini",
                "identifyDecline", "gpt-4o-mini",
                "deployDecline", "claude-sonnet-4-5",
                "verifyDecline", "o3",
                "refineDecline", "claude-sonnet-4-5",
                "chatResponder", "claude-sonnet-4-5");

        AgentMonitor monitor = new AgentMonitor();
        TuiTraceListener trace = new TuiTraceListener(ui, name -> modelLabels.getOrDefault(name, ""));

        // Round 4 is additive over Round 3: it keeps the ChatMemory API. The user-facing identify
        // phase uses the PERSISTED conversation (recall across sessions, §6); the internal phases use
        // an in-memory window. This is on top of the per-run AgenticScope and searchPriorExcuses.
        PersistentConversation conversation = new PersistentConversation(Path.of(MEMORY), "viktor");

        // Phase 1 — identify: cheap model, user + read tools; persistent conversation memory.
        var identifier = AgenticServices.agentBuilder(DeclineIdentifier.class)
                .chatModel(Models.identify())
                .chatMemory(conversation.load(30, 10))
                .tools(userTools, readTools)
                .maxSequentialToolsInvocations(10)
                .name("identifyDecline")
                .outputKey("declineRequest")
                .build();

        // Phase 2 — deploy: mid-tier model, read + write tools, NO user tools (silent commit).
        var deployer = AgenticServices.agentBuilder(DeclineDeployer.class)
                .chatModel(Models.deploy())
                .chatMemory(MessageWindowChatMemory.withMaxMessages(30))
                .tools(readTools, writeTools)
                .maxSequentialToolsInvocations(10)
                .name("deployDecline")
                .outputKey("deployment")
                .build();

        // Phase 3 — verify: reasoning model, user + read tools (pings the user 👍/👎).
        var verifier = AgenticServices.agentBuilder(DeclineVerifier.class)
                .chatModel(Models.verify())
                .chatMemory(MessageWindowChatMemory.withMaxMessages(30))
                .tools(userTools, readTools)
                .maxSequentialToolsInvocations(10)
                .name("verifyDecline")
                .outputKey("criticResult")
                .build();

        // Phase 4 — refine: mid-tier model, read + write tools.
        var refiner = AgenticServices.agentBuilder(DeclineRefiner.class)
                .chatModel(Models.refine())
                .chatMemory(MessageWindowChatMemory.withMaxMessages(30))
                .tools(readTools, writeTools)
                .maxSequentialToolsInvocations(10)
                .name("refineDecline")
                .outputKey("deployment")
                .build();

        // Input classifier (LLM as judge) on a fast/cheap model — its verdict drives the route.
        var router = AgenticServices.agentBuilder(RequestRouter.class)
                .chatModel(Models.classify())
                .name("requestRouter")
                .outputKey("category")
                .build();

        // FOLLOWUP branch: answer conversationally from memory + read tools; never sends a decline.
        var chatResponder = AgenticServices.agentBuilder(ChatResponder.class)
                .chatModel(Models.chat())
                .chatMemory(conversation.load(30, 10))   // recall past sessions
                .tools(readTools)
                .maxSequentialToolsInvocations(10)
                .name("chatResponder")
                .outputKey("reply")
                .build();

        // Bridges the typed critic feedback into the scope so the refiner can read @V("feedback").
        // Also captures the DeclineRequest so we can deliver to the right event after approval.
        // conditionalBuilder doesn't propagate the activated branch's output through invoke(), so we
        // capture what we need from the agents' outputs via this listener and branch on it afterwards.
        AtomicReference<DeclineRequest> request = new AtomicReference<>();
        AtomicReference<RequestCategory> category = new AtomicReference<>(RequestCategory.UNKNOWN);
        AtomicReference<String> reply = new AtomicReference<>();
        AtomicReference<DeclineDeployment> deployment = new AtomicReference<>();
        AgentListener feedbackBridge = new AgentListener() {
            @Override
            public void afterAgentInvocation(AgentResponse response) {
                switch (response.agentName()) {
                    case "requestRouter" -> {
                        if (response.output() instanceof RequestCategory rc) {
                            category.set(rc);
                            ui.traceNote("route → " + rc);   // show the classifier decision
                        }
                    }
                    case "identifyDecline" -> {
                        if (response.output() instanceof DeclineRequest dr) request.set(dr);
                    }
                    case "deployDecline", "refineDecline" -> {
                        if (response.output() instanceof DeclineDeployment dd) deployment.set(dd);
                    }
                    case "verifyDecline" -> {
                        if (response.output() instanceof CriticResult<?> cr) {
                            response.agenticScope().writeState("feedback", cr.feedback() == null
                                    ? "Pick a fresher, more believable flavor." : cr.feedback());
                        }
                    }
                    case "chatResponder" -> {
                        if (response.output() instanceof String s) reply.set(s);
                    }
                    default -> { }
                }
            }
            @Override
            public boolean inheritedBySubagents() {
                return true;
            }
        };

        // verify → refine loop, exits on the TYPED verdict (spec §4).
        UntypedAgent verifyRefineLoop = AgenticServices.loopBuilder()
                .subAgents(verifier, refiner)
                .maxIterations(3)
                .exitCondition(scope ->
                        scope.readState("criticResult", CriticResult.<DeclineDeployment>pending()).successful())
                .build();

        // The four-phase pipeline = the DECLINE branch: identify → deploy → (verify/refine loop).
        // NOTE on the typed payload: CriticResult<T> routes on its scalar fields
        // (successful/feedback/tier), which deserialize cleanly. Its generic `input` field, however,
        // comes back as a Map (the type parameter is erased during structured-output parsing), so we
        // emit the scope's concrete `deployment` — a real DeclineDeployment — as the branch output.
        UntypedAgent declinePipeline = AgenticServices.sequenceBuilder()
                .subAgents(identifier, deployer, verifyRefineLoop)
                .outputKey("deployment")
                .output(scope -> scope.readState("deployment"))
                .build();

        // Conditional workflow: route on the classifier's verdict. DECLINE runs the pipeline;
        // anything else (FOLLOWUP/UNKNOWN — no side effects) goes to the chat responder.
        UntypedAgent routed = AgenticServices.conditionalBuilder()
                .subAgents(scope -> scope.readState("category", RequestCategory.UNKNOWN) == RequestCategory.DECLINE,
                        declinePipeline)
                .subAgents(scope -> scope.readState("category", RequestCategory.UNKNOWN) != RequestCategory.DECLINE,
                        chatResponder)
                .build();

        // Top system: classify, then route. The listeners observe the whole tree.
        UntypedAgent jclaw = AgenticServices.sequenceBuilder()
                .subAgents(router, routed)
                .listener(trace)
                .listener(monitor)
                .listener(feedbackBridge)
                .build();

        try {
            ui.run(() -> {
                ui.traceNote("🧠 ChatMemory: loaded " + conversation.loadedTurns()
                        + " prior conversation turn(s) from mocks/memory.sqlite");
                String ask = ui.askUser("What should j-claw do?");
                if (ask == null || ask.isBlank()) {
                    ask = "Decline the JNation 2026 speaker dinner from Roberto Cortez.";
                }
                while (ask != null && !ask.isBlank()) {
                    ui.chat("you", ask);
                    category.set(RequestCategory.UNKNOWN);
                    reply.set(null);
                    deployment.set(null);

                    jclaw.invoke(Map.of("request", ask));

                    DeclineDeployment decision = deployment.get();
                    if (category.get() == RequestCategory.DECLINE && decision != null) {
                        ui.chat("j-claw", "Approved decline — flavor " + decision.flavor()
                                + ", backed by calendar event " + decision.fakeCalendarEventId());
                        ui.chat("j-claw", "Message to organizer: " + decision.messageToOrganizer());
                        ui.chat("j-claw", "Hallway script: " + decision.hallwayScript());

                        // Deliver it (real consequence, after the human 👍). Verifier had no write tools.
                        DeclineRequest dr = request.get();
                        String declineEventId = dr != null ? dr.eventId() : "jnation-2026-dinner";
                        String receipt = writeTools.sendDeclineToOrganizer(declineEventId, decision.messageToOrganizer());
                        ui.chat("j-claw", "Delivered: " + receipt);

                        // Persist the exchange so a future session recalls this decline (§6).
                        conversation.record(ask, "Declined " + declineEventId + " with a "
                                + decision.flavor() + " excuse: " + decision.messageToOrganizer());

                        // LC4J observability reveal: invocation tree + timings + token usage.
                        Path report = Path.of("round4-run.html");
                        HtmlReportGenerator.generateReport(monitor, jclaw, report);
                        ui.traceNote("invocation report → " + report.toAbsolutePath());
                    } else {
                        // FOLLOWUP / UNKNOWN: conversational answer, no pipeline, no delivery.
                        String answer = reply.get() != null ? reply.get() : "(no reply)";
                        ui.chat("j-claw", answer);
                        conversation.record(ask, answer);
                    }

                    ask = ui.askUser("Anything else? (blank to quit)");
                }
                ui.stop();
            });
        } finally {
            mcp.close();
        }
    }

    private Round4App() {}
}
