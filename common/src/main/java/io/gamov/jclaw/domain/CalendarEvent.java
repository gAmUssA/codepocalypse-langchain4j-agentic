package io.gamov.jclaw.domain;

/** A calendar event as served by calendar-mcp's {@code getCalendar()} (demo-spec §2.1). */
public record CalendarEvent(
        String id,
        String title,
        String start,
        String organizer,
        boolean declined,
        String declineReason   // nullable
) {}
