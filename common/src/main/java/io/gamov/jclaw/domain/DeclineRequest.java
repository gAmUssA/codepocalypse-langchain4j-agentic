package io.gamov.jclaw.domain;

import dev.langchain4j.model.output.structured.Description;

import java.util.List;

/**
 * A request to decline a social obligation on the user's behalf (demo-spec §3).
 *
 * <p>{@code @Description} is LangChain4j's equivalent of Koog's {@code @LLMDescription}:
 * it feeds the JSON schema the model sees, so the shapes are interchangeable across
 * both sides of the talk.
 */
public record DeclineRequest(
        @Description("Calendar event the user is declining")
        String eventId,

        @Description("Excuse flavors used at this venue or with these attendees in the last 90 days")
        List<ExcuseFlavor> recentlyUsedFlavors,

        @Description("Names of people attending who can corroborate or contradict a story")
        List<String> knownAttendees,

        @Description("Who organized the event — they will receive the decline")
        String organizerName
) {}
