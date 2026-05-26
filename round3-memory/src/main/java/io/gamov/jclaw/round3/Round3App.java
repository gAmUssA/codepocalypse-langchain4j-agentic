package io.gamov.jclaw.round3;

import dev.langchain4j.agentic.AgenticServices;
import dev.langchain4j.memory.chat.MessageWindowChatMemory;
import io.gamov.jclaw.config.Models;
import io.gamov.jclaw.tools.McpBackends;
import io.gamov.jclaw.tools.PriorExcuseMemory;
import io.gamov.jclaw.tools.ReadTools;
import io.gamov.jclaw.tools.SqliteChatMemoryStore;
import io.gamov.jclaw.tools.SqlitePriorExcuseMemory;
import io.gamov.jclaw.tools.TuiTraceListener;
import io.gamov.jclaw.tools.WriteTools;
import io.gamov.jclaw.tui.JclawUi;
import io.gamov.jclaw.tui.UiFactory;

import java.nio.file.Path;

/**
 * Round 3 — j-claw v2: memory (demo-spec §8, 18:00–23:00).
 *
 * <p>Round 2 + memory backed by the shared {@code mocks/memory.sqlite}. Two memory facets,
 * both pointed at the same file (§6):
 * <ul>
 *   <li>{@link SqlitePriorExcuseMemory} backs {@code searchPriorExcuses} → the agent now sees
 *       the three prior declines and avoids those flavors.</li>
 *   <li>{@link SqliteChatMemoryStore} on a {@link MessageWindowChatMemory} → the conversation
 *       persists (the LC4J equivalent of Koog's {@code SqliteChatHistoryProvider}).</li>
 * </ul>
 */
public final class Round3App {

    private static final String MEMORY = System.getenv().getOrDefault("JCLAW_MEMORY", "mocks/memory.sqlite");

    public static void main(String[] args) {
        JclawUi ui = UiFactory.create("j-claw · LangChain4j Agentic · Round 3 (memory)");

        McpBackends mcp = new McpBackends();
        Path memoryFile = Path.of(MEMORY);

        // No UserTools in Round 3: it runs autonomously (sees memory, picks a fresh excuse, sends).
        // Human-in-the-loop (👍/👎) debuts in Round 4's verify phase.
        ReadTools readTools = new ReadTools(mcp, new SqlitePriorExcuseMemory(memoryFile)); // memory installed
        WriteTools writeTools = new WriteTools(mcp);

        // Chat memory backed by the same sqlite file (§6).
        var chatMemory = MessageWindowChatMemory.builder()
                .id("viktor")
                .maxMessages(20)
                .chatMemoryStore(new SqliteChatMemoryStore(memoryFile))
                .build();

        JclawAgent agent = AgenticServices.agentBuilder(JclawAgent.class)
                .chatModel(Models.chat())
                .chatMemory(chatMemory)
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
