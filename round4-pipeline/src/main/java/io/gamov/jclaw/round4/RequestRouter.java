package io.gamov.jclaw.round4;

import dev.langchain4j.agentic.Agent;
import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;

/**
 * The Round 4 input classifier ("LLM as judge"): decides whether a user message is a request to
 * decline a dinner or a follow-up to answer conversationally. Runs on a fast, cheap model
 * ({@code Models.classify()}); its output drives the {@code conditionalBuilder} routing.
 */
public interface RequestRouter {

    @SystemMessage("You are a fast intent classifier for a dinner-declining assistant.")
    @UserMessage("""
            Classify this user message into exactly one category:
            - DECLINE: they want a dinner/event declined (e.g. "decline the JNation dinner",
              "get me out of the speaker dinner").
            - FOLLOWUP: a question, comment, or follow-up about what was already done or said
              (e.g. "why did you send it twice?", "what did we tell Roberto last year?", "thanks").
            If unsure, answer UNKNOWN.

            Message: "{{request}}"
            """)
    @Agent(description = "Classifies a user message as DECLINE, FOLLOWUP, or UNKNOWN", outputKey = "category")
    RequestCategory classify(@V("request") String request);
}
