package io.gamov.jclaw.round4;

import dev.langchain4j.agentic.Agent;
import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;
import io.gamov.jclaw.config.Prompts;
import io.gamov.jclaw.domain.DeclineRequest;

/**
 * Phase 1 — identifyDecline (demo-spec §4): {@code String → DeclineRequest}.
 * Tools: userTools + readTools. Model: cheap (GPT-5.2 → gpt-4o-mini).
 */
public interface DeclineIdentifier {

    @SystemMessage(Prompts.SYSTEM)
    @UserMessage("""
            The user said: "{{request}}"

            Work out which calendar event they want to decline and assemble a DeclineRequest.
            - readCalendar to find the event and its organizer.
            - searchPriorExcuses to learn which excuse flavors are already used (so we don't repeat them).
            - getAttendeeList for who will be in the room.
            Return a DeclineRequest with the eventId, the organizer, the known attendees, and the
            recentlyUsedFlavors you discovered.
            """)
    @Agent(description = "Identifies which event to decline and gathers the context for a decline",
            outputKey = "declineRequest")
    DeclineRequest identify(@V("request") String request);
}
