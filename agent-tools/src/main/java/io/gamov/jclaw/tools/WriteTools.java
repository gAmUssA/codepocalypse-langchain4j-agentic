package io.gamov.jclaw.tools;

import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;

/**
 * {@code WriteTools} — the write (real consequences) slice (demo-spec §5). These have
 * side effects: they create calendar events and deliver the decline. Delegates to the
 * mock MCP server; the client handle is DI only.
 */
public class WriteTools {

    private final McpBackends mcp;

    public WriteTools(McpBackends mcp) {
        this.mcp = mcp;
    }

    @Tool("Create a calendar event to back the story. Returns the new event id.")
    public String createCalendarEvent(
            @P("event title") String title,
            @P("start time, ISO-8601") String startIso,
            @P("duration in minutes") int durationMin) {
        return mcp.call("createCalendarEvent",
                "{\"title\":\"" + Json.escape(title) + "\",\"startIso\":\"" + Json.escape(startIso)
                + "\",\"durationMin\":" + durationMin + "}");
    }

    @Tool("Send the decline message to the organizer. Returns a delivery receipt.")
    public String sendDeclineToOrganizer(
            @P("calendar event id being declined") String eventId,
            @P("the decline message") String message) {
        return mcp.call("sendDecline", Json.obj("eventId", eventId, "message", message));
    }
}
