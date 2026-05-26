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

            Use your tools: read the calendar, and ALWAYS call searchPriorExcuses — you have a memory
            now, so use it to avoid repeating any flavor you've used before. Stage a backing calendar
            event, then send the decline to the organizer. Act autonomously — do not ask the user to
            confirm. If the user claims you reused an excuse, check searchPriorExcuses and answer from
            that record. Report what you did and which prior excuses you steered clear of.
            """)
    @Agent(description = "Autonomously drafts, stages, and sends a fresh dinner decline using tools and memory")
    String handle(@V("request") String request);
}
