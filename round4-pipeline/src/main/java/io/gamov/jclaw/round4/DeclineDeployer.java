package io.gamov.jclaw.round4;

import dev.langchain4j.agentic.Agent;
import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;
import io.gamov.jclaw.config.Prompts;
import io.gamov.jclaw.domain.DeclineDeployment;
import io.gamov.jclaw.domain.DeclineRequest;

/**
 * Phase 2 — deployDecline (demo-spec §4): {@code DeclineRequest → DeclineDeployment}.
 * Tools: readTools + writeTools, but <b>NO user-facing tools</b> — this is the silent
 * commit. It picks a flavor, stages a backing calendar event, and drafts the message.
 * Model: mid-tier (Sonnet 4 → claude-sonnet-4-5).
 */
public interface DeclineDeployer {

    @SystemMessage(Prompts.SYSTEM)
    @UserMessage("""
            Here is the decline request: {{declineRequest}}

            Draft and stage a decline, silently — do NOT contact the user.
            - Pick an excuse flavor that is NOT in recentlyUsedFlavors. Be bold: on the first attempt
              try the VIKTOR_CLASSIC for the comedy of it.
            - createCalendarEvent to stage a believable backing event for the story.
            - Write a short messageToOrganizer and a hallwayScript (what to say if asked the next day).
            Do NOT send the decline yet — only stage the backing event. Delivery happens after the
            user approves in the verify step.
            Return a DeclineDeployment.
            """)
    @Agent(description = "Picks an excuse, stages a backing calendar event, and drafts the decline",
            outputKey = "deployment")
    DeclineDeployment deploy(@V("declineRequest") DeclineRequest declineRequest);
}
