package io.gamov.jclaw.round3;

import dev.langchain4j.agentic.AgenticServices;
import dev.langchain4j.memory.chat.MessageWindowChatMemory;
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
 * <p>Round 2 + memory. The headline is LangChain4j's <b>{@code ChatMemory} API</b>
 * (a {@code MessageWindowChatMemory}): j-claw now remembers the conversation, so it stops
 * gaslighting you and the "I have no memory" gag from Round 2 gets its payoff. Alongside it,
 * {@link SqlitePriorExcuseMemory} backs the {@code searchPriorExcuses} tool with the three
 * prior declines seeded into {@code mocks/memory.sqlite} (§6), so it also avoids reused flavors.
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

        // THE round-3 headline: LangChain4j's ChatMemory API. j-claw now remembers the
        // conversation, so the "I have no memory" gag from Round 2 gets its payoff.
        // (In-memory MessageWindowChatMemory — a persistent sqlite-backed ChatMemoryStore would
        // be the §6 ideal, but replaying a tool-calling transcript out of a store trips OpenAI's
        // "invalid messages[*].role" check; the in-memory window is the same API and is robust
        // across providers.)
        JclawAgent agent = AgenticServices.agentBuilder(JclawAgent.class)
                .chatModel(Models.chat())
                .chatMemory(MessageWindowChatMemory.withMaxMessages(40))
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
