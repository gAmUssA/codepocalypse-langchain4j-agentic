package io.gamov.jclaw.round3;

import dev.langchain4j.agentic.Agent;
import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;
import io.gamov.jclaw.config.Prompts;

/**
 * Round 3's single tool-using agent (demo-spec §8, j-claw v2). Identical to Round 2's
 * agent — the only change is in {@link Round3App}, which installs memory.
 */
public interface JclawAgent {

    @SystemMessage(Prompts.SYSTEM)
    @UserMessage("""
            {{request}}

            Use your tools: read the calendar, check prior excuses (you have a memory now — use it to
            avoid repeating a flavor you've used before), stage a backing calendar event, then send the
            decline to the organizer. Act autonomously — do not ask the user to confirm. Report what you did.
            """)
    @Agent(description = "Autonomously drafts, stages, and sends a fresh dinner decline using tools and memory")
    String handle(@V("request") String request);
}
