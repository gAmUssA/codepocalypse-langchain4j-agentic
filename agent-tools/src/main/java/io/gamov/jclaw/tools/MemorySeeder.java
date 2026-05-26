package io.gamov.jclaw.tools;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.Statement;

/**
 * Seeds {@code mocks/memory.sqlite} with the three prior declines (demo-spec §6),
 * matching the canned calendar in §2.1. Pre-seeding makes the demo work on first run
 * with no warm-up. Seeds the {@code prior_excuses} table read by {@code searchPriorExcuses()}.
 * Run: {@code ./gradlew :agent-tools:seedMemory}.
 */
public final class MemorySeeder {

    /** {flavor, organizer, summary} — the §6 plain-language entries. */
    private static final String[][] PRIOR = {
            {"EMERGENCY_MEETING", "Roberto Cortez",  "Declined JNation 2025 — told Roberto it was an emergency meeting"},
            {"FAMILY_OBLIGATION", "Stephan Janssen", "Declined Devoxx 2025 — told Stephan it was a family obligation"},
            {"HOTEL_ISSUE",       "Sergi Almar",     "Declined Spring I/O 2026 — told Sergi the hotel had a problem"},
    };

    public static void main(String[] args) throws Exception {
        Path db = Path.of(args.length > 0 ? args[0] : "mocks/memory.sqlite");
        String url = "jdbc:sqlite:" + db.toAbsolutePath();
        try (Connection c = DriverManager.getConnection(url)) {
            try (Statement st = c.createStatement()) {
                st.executeUpdate("DROP TABLE IF EXISTS prior_excuses");
                st.executeUpdate("""
                        CREATE TABLE prior_excuses (
                            id        INTEGER PRIMARY KEY AUTOINCREMENT,
                            flavor    TEXT NOT NULL,
                            organizer TEXT NOT NULL,
                            summary   TEXT NOT NULL
                        )""");
                // Persistent chat memory (§6): seed one prior-year exchange so j-claw can recall it.
                st.executeUpdate("DROP TABLE IF EXISTS conversation_turns");
                st.executeUpdate("""
                        CREATE TABLE conversation_turns (
                            id             INTEGER PRIMARY KEY AUTOINCREMENT,
                            conv_id        TEXT NOT NULL,
                            user_text      TEXT NOT NULL,
                            assistant_text TEXT NOT NULL
                        )""");
            }
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO prior_excuses(flavor, organizer, summary) VALUES (?,?,?)")) {
                for (String[] row : PRIOR) {
                    ps.setString(1, row[0]);
                    ps.setString(2, row[1]);
                    ps.setString(3, row[2]);
                    ps.addBatch();
                }
                ps.executeBatch();
            }
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO conversation_turns(conv_id, user_text, assistant_text) VALUES (?,?,?)")) {
                ps.setString(1, "viktor");
                ps.setString(2, "Decline the JNation 2025 speaker dinner from Roberto Cortez.");
                ps.setString(3, "Done — I declined JNation 2025 and told Roberto it was an emergency meeting.");
                ps.executeUpdate();
            }
        }
        System.out.println("Seeded " + PRIOR.length + " prior declines + 1 prior conversation into "
                + db.toAbsolutePath());
    }

    private MemorySeeder() {}
}
