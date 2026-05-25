package io.gamov.jclaw.round2;

import dev.langchain4j.agentic.AgenticServices;
import io.gamov.jclaw.config.Models;
import io.gamov.jclaw.tools.McpBackends;
import io.gamov.jclaw.tools.PriorExcuseMemory;
import io.gamov.jclaw.tools.ReadTools;
import io.gamov.jclaw.tools.TuiTraceListener;
import io.gamov.jclaw.tools.UserTools;
import io.gamov.jclaw.tools.WriteTools;
import io.gamov.jclaw.tui.JclawUi;
import io.gamov.jclaw.tui.UiFactory;

/**
 * Round 2 — j-claw v1: tools + mock MCPs (demo-spec §8, 10:00–18:00).
 *
 * <p>One agent wired to {@code UserTools} + {@code ReadTools} + {@code WriteTools} and the
 * two mock MCP servers. <b>No memory</b> ({@link PriorExcuseMemory#EMPTY}), so the agent
 * can't see prior declines and reuses an overused flavor — the failure that motivates
 * Round 3.
 */
public final class Round2App {

    public static void main(String[] args) {
        JclawUi ui = UiFactory.create("j-claw · LangChain4j Agentic · Round 2 (tools + MCP)");

        McpBackends mcp = new McpBackends();

        UserTools userTools = new UserTools(ui, "@viktor");
        ReadTools readTools = new ReadTools(mcp, PriorExcuseMemory.EMPTY); // no memory yet
        WriteTools writeTools = new WriteTools(mcp);

        JclawAgent agent = AgenticServices.agentBuilder(JclawAgent.class)
                .chatModel(Models.chat())
                .tools(userTools, readTools, writeTools)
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

    private Round2App() {}
}
