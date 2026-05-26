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

            You have PERSISTENT memory of our past conversations (including earlier sessions) plus tools.
            - If I'm asking you to DECLINE a dinner: read the calendar, call searchPriorExcuses to avoid a
              flavor you've used before, stage a backing calendar event, then send the decline. Act
              autonomously — don't ask me to confirm.
            - If I'm asking ABOUT a past dinner or what we said/did before: answer from your memory of our
              earlier conversations. Don't start a new decline unless I actually ask for one.
            Report what you recalled or did.
            """)
    @Agent(description = "Conversational decliner with persistent memory: recalls past chats, sends fresh declines")
    String handle(@V("request") String request);
}
