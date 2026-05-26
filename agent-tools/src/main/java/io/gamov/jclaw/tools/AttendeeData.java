package io.gamov.jclaw.tools;

import java.util.List;
import java.util.Map;

/**
 * Canned attendee lists (demo-spec §5, {@code getAttendeeList}). Who is in the room decides
 * whether a story can be corroborated or contradicted.
 *
 * <p>Populated with <b>real speakers from the real conferences</b> (JNation / Devoxx BE /
 * Spring I/O) so the names land with a Java-community audience — fetched from the conference
 * programmes, then baked in for stage reliability (no live network).
 */
final class AttendeeData {

    private static final Map<String, List<String>> BY_EVENT = Map.of(
            // JNation 2026 (Coimbra, PT, May 26–27) — organized by Roberto Cortez. The dinner being
            // declined; Roberto and Baruch are in the room, which makes a fake excuse high-risk.
            // (2026 CfP is still open, so this is a representative roster of real JNation regulars.)
            "jnation-2026-dinner", List.of(
                    "Roberto Cortez", "Baruch Sadogursky", "Holly Cummins", "Mario Fusco",
                    "Eric Deandrea", "Bruno Borges", "Sébastien Blanc", "and the entire JNation audience"),
            "jnation-2025-dinner", List.of(
                    "Roberto Cortez", "Baruch Sadogursky", "Holly Cummins"),
            // Devoxx Belgium (Antwerp) — organized by Stephan Janssen.
            "devoxx-2025-dinner", List.of(
                    "Stephan Janssen", "Paul Sandoz", "Stuart Marks", "Adam Bien", "Ana-Maria Mihalceanu"),
            // Spring I/O (Barcelona) — organized by Sergi Almar.
            "spring-io-2026-dinner", List.of(
                    "Sergi Almar", "Josh Long", "Oliver Drotbohm", "Juergen Hoeller"));

    private AttendeeData() {}

    static String forEvent(String eventId) {
        List<String> attendees = BY_EVENT.getOrDefault(eventId, List.of("(no attendee data on record)"));
        return String.join(", ", attendees);
    }
}
