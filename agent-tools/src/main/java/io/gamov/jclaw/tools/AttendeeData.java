package io.gamov.jclaw.tools;

import java.util.List;
import java.util.Map;

/**
 * Canned attendee lists (demo-spec §5, {@code getAttendeeList}). Who is in the room
 * decides whether a story can be corroborated or contradicted.
 */
final class AttendeeData {

    private static final Map<String, List<String>> BY_EVENT = Map.of(
            "jnation-2026-dinner", List.of("Roberto Cortez", "Baruch Sadogursky", "the entire JNation audience"),
            "jnation-2025-dinner", List.of("Roberto Cortez", "Baruch Sadogursky"),
            "devoxx-2025-dinner",  List.of("Stephan Janssen", "Josh Long"),
            "spring-io-2026-dinner", List.of("Sergi Almar", "Juergen Hoeller")
    );

    private AttendeeData() {}

    static String forEvent(String eventId) {
        List<String> attendees = BY_EVENT.getOrDefault(eventId, List.of("(no attendee data on record)"));
        return String.join(", ", attendees);
    }
}
