package io.gamov.jclaw.domain;

import dev.langchain4j.model.output.structured.Description;

/**
 * A decline drafted, staged, and ready to send (demo-spec §3). This is the typed
 * payload that flows on the success edge of the {@link CriticResult} loop.
 */
public record DeclineDeployment(
        @Description("Excuse flavor selected")
        ExcuseFlavor flavor,

        @Description("Calendar event id created to back the story")
        String fakeCalendarEventId,

        @Description("The decline message that will go to the organizer")
        String messageToOrganizer,

        @Description("Hallway script — what to say if the organizer asks the next day")
        String hallwayScript
) {}
