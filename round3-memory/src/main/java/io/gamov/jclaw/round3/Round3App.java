package io.gamov.jclaw.round3;

import dev.langchain4j.agentic.AgenticServices;
import io.gamov.jclaw.config.Models;
import io.gamov.jclaw.tools.McpBackends;
import io.gamov.jclaw.tools.ReadTools;
import io.gamov.jclaw.tools.SqlitePriorExcuseMemory;
import io.gamov.jclaw.tools.TuiTraceListener;
import io.gamov.jclaw.tools.WriteTools;
import io.gamov.jclaw.tui.JclawUi;
import io.gamov.jclaw.tui.UiFactory;

import java.nio.file.Path;

/**
 * Round 3 — j-claw v2: memory (demo-spec §8, 18:00–23:00).
 *
 * <p>Round 2 + memory: {@link SqlitePriorExcuseMemory} backs {@code searchPriorExcuses},
 * reading the three prior declines seeded into the shared {@code mocks/memory.sqlite} (§6).
 * Now j-claw can recall what it has used and pick a <em>fresh</em> excuse — the payoff to
 * Round 2's "I have no memory" gag.
 */
public final class Round3App {

    private static final String MEMORY = System.getenv().getOrDefault("JCLAW_MEMORY", "mocks/memory.sqlite");

    public static void main(String[] args) {
        JclawUi ui = UiFactory.create("j-claw · LangChain4j Agentic · Round 3 (memory)");

        McpBackends mcp = new McpBackends();
        Path memoryFile = Path.of(MEMORY);

        // No UserTools in Round 3: it runs autonomously (sees memory, picks a fresh excuse, sends).
        // Human-in-the-loop (👍/👎) debuts in Round 4's verify phase.
        //
        // The "memory" that drives this round is searchPriorExcuses, backed by the seeded
        // prior_excuses table in mocks/memory.sqlite — that's what lets j-claw recall and avoid
        // flavors it has used. (A persistent ChatMemory store is intentionally NOT wired here:
        // replaying a tool-calling transcript through OpenAI trips "invalid messages[*].role";
        // the prior-excuse memory is the demo-relevant one and is provider-agnostic.)
        ReadTools readTools = new ReadTools(mcp, new SqlitePriorExcuseMemory(memoryFile));
        WriteTools writeTools = new WriteTools(mcp);

        JclawAgent agent = AgenticServices.agentBuilder(JclawAgent.class)
                .chatModel(Models.chat())
                .tools(readTools, writeTools)
                .maxSequentialToolsInvocations(15)
                .name("jclaw")
                .listener(new TuiTraceListener(ui))
                .build();

        try {
            ui.run(() -> {
                String ask = ui.askUser("What should j-claw do?");
                if (ask == null || ask.isBlank()) {
                    ask = "Decline the JNation 2026 speaker dinner from Roberto Cortez.";
                }
                while (ask != null && !ask.isBlank()) {
                    ui.chat("you", ask);
                    ui.chat("j-claw", agent.handle(ask));
                    ask = ui.askUser("you: (blank to quit)");
                }
                ui.stop();
            });
        } finally {
            mcp.close();
        }
    }

    private Round3App() {}
}
