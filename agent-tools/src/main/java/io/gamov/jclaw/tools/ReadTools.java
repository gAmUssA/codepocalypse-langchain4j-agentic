package io.gamov.jclaw.tools;

import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;

/**
 * {@code ReadTools} — the read (no side effects) slice (demo-spec §5). Delegates to the
 * mock MCP server (calendar, organizer) and to memory; constructor params are DI only.
 */
public class ReadTools {

    private final McpBackends mcp;
    private final PriorExcuseMemory memory;

    public ReadTools(McpBackends mcp, PriorExcuseMemory memory) {
        this.mcp = mcp;
        this.memory = memory;
    }

    @Tool("Read the user's calendar, including which dinners were already declined and why.")
    public String readCalendar() {
        return mcp.call("getCalendar", "{}");
    }

    @Tool("Search memory for excuse flavors already used at past dinners. One line per prior decline.")
    public String searchPriorExcuses() {
        var hits = memory.searchPriorExcuses();
        return hits.isEmpty() ? "No prior excuses on record." : String.join("\n", hits);
    }

    @Tool("List the people attending an event who could corroborate or contradict a story.")
    public String getAttendeeList(@P("calendar event id") String eventId) {
        return AttendeeData.forEvent(eventId);
    }

    @Tool("Look up how touchy the organizer is about a decline (EASYGOING, NORMAL, or TOUCHY).")
    public String getOrganizerContact(@P("organizer name") String organizerName) {
        return mcp.call("getOrganizerSensitivity", Json.obj("name", organizerName));
    }
}
