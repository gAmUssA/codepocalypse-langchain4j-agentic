package io.gamov.jclaw.round2;

import dev.langchain4j.agentic.Agent;
import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;
import io.gamov.jclaw.config.Prompts;

/**
 * Round 2's single tool-using agent (demo-spec §8, j-claw v1). One agent, all three
 * ToolSets, the two mock MCP servers — but no memory yet, so {@code searchPriorExcuses}
 * comes back empty and it happily reuses an overused flavor.
 */
public interface JclawAgent {

    @SystemMessage(Prompts.SYSTEM)
    @UserMessage("""
            {{request}}

            Use your tools: read the calendar, check prior excuses, stage a backing calendar event,
            ask the user to confirm, then send the decline to the organizer. Report what you did.
            """)
    @Agent(description = "Drafts, stages, confirms, and sends a dinner decline using tools")
    String handle(@V("request") String request);
}
