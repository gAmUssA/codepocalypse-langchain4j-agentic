package io.gamov.jclaw.round3;

import dev.langchain4j.agentic.AgenticServices;
import io.gamov.jclaw.config.Models;
import io.gamov.jclaw.tools.McpBackends;
import io.gamov.jclaw.tools.PersistentConversation;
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
 * <p>Round 2 + memory. The headline is LangChain4j's <b>{@code ChatMemory} API, persisted</b> to
 * the shared {@code mocks/memory.sqlite} ({@link PersistentConversation}): j-claw remembers prior
 * conversations <em>across sessions</em> — so it stops gaslighting you (the payoff to Round 2's
 * "I have no memory" gag) and can recall a dinner you discussed last year. Alongside it,
 * {@link SqlitePriorExcuseMemory} backs the {@code searchPriorExcuses} tool with the three prior
 * declines seeded into the same file (§6), so it also avoids reused flavors.
 */
public final class Round3App {

    private static final String MEMORY = System.getenv().getOrDefault("JCLAW_MEMORY", "mocks/memory.sqlite");

    public static void main(String[] args) {
        JclawUi ui = UiFactory.create("j-claw · LangChain4j Agentic · Round 3 (memory)");

        McpBackends mcp = new McpBackends();
        Path memoryFile = Path.of(MEMORY);

        // No UserTools in Round 3: it runs autonomously. Human-in-the-loop (👍/👎) debuts in Round 4.
        ReadTools readTools = new ReadTools(mcp, new SqlitePriorExcuseMemory(memoryFile));
        WriteTools writeTools = new WriteTools(mcp);

        // THE round-3 headline: LangChain4j's ChatMemory API, PERSISTED to mocks/memory.sqlite (§6).
        // j-claw remembers prior conversations across sessions ("decline the dinner we talked about
        // last year") — the payoff to Round 2's "I have no memory" gag. The persisted history is the
        // clean transcript (user + j-claw replies) preloaded into a live MessageWindowChatMemory.
        PersistentConversation conversation = new PersistentConversation(memoryFile, "viktor");

        JclawAgent agent = AgenticServices.agentBuilder(JclawAgent.class)
                .chatModel(Models.chat())
                .chatMemory(conversation.load(40, 10))   // preloaded with recent persisted turns
                .tools(readTools, writeTools)
                .maxSequentialToolsInvocations(15)
                .name("jclaw")
                .listener(new TuiTraceListener(ui))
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
                    String reply = agent.handle(ask);
                    ui.chat("j-claw", reply);
                    conversation.record(ask, reply);   // persist the exchange for next session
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
