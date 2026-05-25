package io.gamov.jclaw.mocks;

import io.quarkiverse.mcp.server.Tool;
import io.quarkiverse.mcp.server.ToolArg;
import jakarta.inject.Singleton;

import java.time.Instant;

/**
 * organizer-mcp tools (demo-spec §2.2). Canned sensitivity: Roberto Cortez →
 * EASYGOING; anyone else → NORMAL. (A TOUCHY entry is reserved for the live
 * audience-Q&A bit.)
 */
@Singleton
public class OrganizerTools {

    @Tool(description = "How touchy the organizer is about a decline: EASYGOING, NORMAL, or TOUCHY.")
    public String getOrganizerSensitivity(
            @ToolArg(description = "Organizer name") String name) {
        String result = "Roberto Cortez".equalsIgnoreCase(name == null ? "" : name.trim())
                ? "EASYGOING" : "NORMAL";
        System.err.println("[organizer-mcp] getOrganizerSensitivity(" + name + ") = " + result);
        return result;
    }

    @Tool(description = "Deliver the decline message to the organizer. Returns a delivery receipt as JSON.")
    public String sendDecline(
            @ToolArg(description = "Calendar event id being declined") String eventId,
            @ToolArg(description = "The decline message to deliver") String message) {
        System.err.println("[organizer-mcp] sendDecline -> " + eventId + ": " + message);
        return "{ \"delivered\": true, \"deliveredAt\": \"" + Instant.now() + "\" }";
    }
}
