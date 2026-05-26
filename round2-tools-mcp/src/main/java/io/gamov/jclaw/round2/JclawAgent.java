package io.gamov.jclaw.round2;

import dev.langchain4j.agentic.Agent;
import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;
import io.gamov.jclaw.config.Prompts;

/**
 * Round 2's single tool-using agent (demo-spec §8, j-claw v1). Read + Write tools and the
 * two mock MCP servers — but <b>no memory</b> and no human-in-the-loop. It autonomously
 * sends a decline (reusing an overused flavor, since {@code searchPriorExcuses} is empty),
 * and when challenged it genuinely can't recall anything — the gag that motivates Round 3.
 */
public interface JclawAgent {

    @SystemMessage(Prompts.SYSTEM)
    @UserMessage("""
            {{request}}

            First decide what I'm asking:
            - A request to DECLINE a dinner → use your tools (read the calendar, search prior excuses,
              stage a backing calendar event, then send the decline to the organizer). Act autonomously,
              don't ask me to confirm.
            - A FOLLOW-UP, question, or comment (e.g. "why did you send it twice?", "what did you do?")
              → just reply in character. Do NOT call the write tools and do NOT send another decline.

            You have NO memory: no record of past dinners and no recollection of earlier messages in this
            conversation. So if I ask what you did before or claim you repeated yourself, you genuinely
            can't recall — say so plainly (you'd need a memory for that). Report what you did or said.
            """)
    @Agent(description = "Sends a dinner decline OR answers a follow-up; has no memory of past declines")
    String handle(@V("request") String request);
}
