package io.gamov.jclaw.tools;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.Statement;

/**
 * Seeds {@code mocks/memory.sqlite} with the three prior declines (demo-spec §6),
 * matching the canned calendar in §2.1. Pre-seeding makes the demo work on first run
 * with no warm-up. Run: {@code ./gradlew :agent-tools:seedMemory}.
 *
 * <p>Two tables: {@code prior_excuses} (read by {@code searchPriorExcuses()}) and
 * {@code chat_messages} (the LC4J {@link SqliteChatMemoryStore} table; fills at runtime).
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
                st.executeUpdate("""
                        CREATE TABLE IF NOT EXISTS chat_messages (
                            memory_id     TEXT PRIMARY KEY,
                            messages_json TEXT NOT NULL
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
        }
        System.out.println("Seeded " + PRIOR.length + " prior declines into " + db.toAbsolutePath());
    }

    private MemorySeeder() {}
}
