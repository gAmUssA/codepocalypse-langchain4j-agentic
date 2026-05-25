package io.gamov.jclaw.mocks;

import io.quarkiverse.mcp.server.Tool;
import io.quarkiverse.mcp.server.ToolArg;
import jakarta.inject.Singleton;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * calendar-mcp tools (demo-spec §2.1), exposed as MCP tools via the Quarkus MCP
 * Server extension. The canned payload is identical to §2.1 so both apps behave the
 * same; created events are appended in-memory and served fresh on each call.
 */
@Singleton
public class CalendarTools {

    /** Canned calendar — byte-for-byte the §2.1 payload. */
    private static final String CANNED_CALENDAR = """
            [
              { "id": "jnation-2026-dinner",  "title": "JNation Speaker Dinner",    "start": "2026-05-26T20:00:00+01:00", "organizer": "Roberto Cortez",   "declined": false },
              { "id": "jnation-2025-dinner",  "title": "JNation Speaker Dinner",    "start": "2025-06-19T20:00:00+01:00", "organizer": "Roberto Cortez",   "declined": true,  "declineReason": "EMERGENCY_MEETING" },
              { "id": "devoxx-2025-dinner",   "title": "Devoxx BE Speaker Dinner",  "start": "2025-10-09T20:00:00+02:00", "organizer": "Stephan Janssen",  "declined": true,  "declineReason": "FAMILY_OBLIGATION" },
              { "id": "spring-io-2026-dinner","title": "Spring I/O Speaker Dinner", "start": "2026-04-15T20:00:00+02:00", "organizer": "Sergi Almar",      "declined": true,  "declineReason": "HOTEL_ISSUE" }
            ]""";

    private final List<String> createdEvents = new ArrayList<>();

    @Tool(description = "Return the user's calendar events, including which dinners were already declined and why.")
    public String getCalendar() {
        // The canned array, with any runtime-created events spliced in before the closing bracket.
        if (createdEvents.isEmpty()) {
            return CANNED_CALENDAR;
        }
        String head = CANNED_CALENDAR.stripTrailing();
        head = head.substring(0, head.length() - 1); // drop trailing ]
        return head + ",\n  " + String.join(",\n  ", createdEvents) + "\n]";
    }

    @Tool(description = "Create a calendar event to back a story. Returns the new event id.")
    public String createCalendarEvent(
            @ToolArg(description = "Event title, e.g. \"Quarkus — block\"") String title,
            @ToolArg(description = "Start time, ISO-8601") String startIso,
            @ToolArg(description = "Duration in minutes") int durationMin) {
        String eventId = "evt-" + UUID.randomUUID().toString().substring(0, 8);
        createdEvents.add("{ \"id\": \"" + eventId + "\", \"title\": \"" + title
                + "\", \"start\": \"" + startIso + "\", \"declined\": false }");
        // Narratively load-bearing: surfaces "Quarkus — block" in the trace (§10). stderr only.
        System.err.println("[calendar-mcp] createCalendarEvent -> \"" + title + "\" ("
                + durationMin + "m) = " + eventId);
        return eventId;
    }
}
