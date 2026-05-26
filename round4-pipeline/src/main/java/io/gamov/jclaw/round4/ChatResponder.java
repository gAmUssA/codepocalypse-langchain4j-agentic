package io.gamov.jclaw.round4;

import dev.langchain4j.agentic.Agent;
import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;
import io.gamov.jclaw.config.Prompts;

/**
 * The FOLLOWUP branch of the Round 4 conditional: answers questions/comments conversationally
 * instead of running the decline pipeline. It has the persistent conversation memory and read
 * tools, so it can recall what j-claw did or said ("what did we tell Roberto last year?") and
 * never sends a decline.
 */
public interface ChatResponder {

    @SystemMessage(Prompts.SYSTEM)
    @UserMessage("""
            {{request}}

            This is a follow-up, not a new decline. Answer conversationally in character. You may use
            your read tools and your memory of our past conversations to recall what you did or said.
            Do NOT decline anything and do NOT send any message to an organizer.
            """)
    @Agent(description = "Answers follow-up questions from memory; never sends a decline", outputKey = "reply")
    String answer(@V("request") String request);
}
