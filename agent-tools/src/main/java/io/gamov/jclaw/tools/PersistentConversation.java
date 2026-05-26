package io.gamov.jclaw.tools;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.memory.chat.MessageWindowChatMemory;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * Persistent conversation memory backed by the shared {@code mocks/memory.sqlite} (demo-spec §6):
 * j-claw remembers what you talked about across sessions ("decline the same dinner we discussed
 * last year"). This is the LangChain4j equivalent of Koog's {@code SqliteChatHistoryProvider}.
 *
 * <p>It persists only the <b>clean transcript</b> — the user's lines and j-claw's final replies —
 * never the intermediate tool-call / tool-result messages. Replaying a tool-calling transcript out
 * of a {@code ChatMemoryStore} trips OpenAI's {@code messages[*].role} validation; keeping the
 * persisted history tool-free makes it replay cleanly on any provider. At startup it preloads the
 * recent turns into a normal {@link MessageWindowChatMemory} (which handles the live tool loop
 * in memory); after each turn you {@link #record} the new exchange for future sessions.
 */
public final class PersistentConversation {

    private final String url;
    private final String conversationId;
    private volatile int loadedTurns;

    public PersistentConversation(Path sqliteFile, String conversationId) {
        this.url = "jdbc:sqlite:" + sqliteFile.toAbsolutePath();
        this.conversationId = conversationId;
        ensureTable();
    }

    /** A live in-memory window, preloaded with the most recent {@code maxTurns} persisted exchanges. */
    public MessageWindowChatMemory load(int maxMessages, int maxTurns) {
        MessageWindowChatMemory memory = MessageWindowChatMemory.withMaxMessages(maxMessages);
        List<ChatMessage> history = recent(maxTurns);
        for (ChatMessage message : history) {
            memory.add(message);
        }
        loadedTurns = history.size() / 2;   // each turn = one user + one ai message
        return memory;
    }

    /** How many prior exchanges the last {@link #load} preloaded — for the trace pane. */
    public int loadedTurns() {
        return loadedTurns;
    }

    /** Append one exchange (user line + j-claw's reply) to the persistent history. */
    public void record(String userText, String assistantText) {
        try (Connection c = DriverManager.getConnection(url);
             PreparedStatement ps = c.prepareStatement(
                     "INSERT INTO conversation_turns(conv_id, user_text, assistant_text) VALUES (?,?,?)")) {
            ps.setString(1, conversationId);
            ps.setString(2, userText == null ? "" : userText);
            ps.setString(3, assistantText == null ? "" : assistantText);
            ps.executeUpdate();
        } catch (Exception ignored) {
            // memory is best-effort — never break the demo over a write
        }
    }

    /** Recent exchanges as alternating User/Ai messages, oldest first. */
    private List<ChatMessage> recent(int maxTurns) {
        List<ChatMessage> out = new ArrayList<>();
        String sql = "SELECT user_text, assistant_text FROM conversation_turns WHERE conv_id = ? "
                + "ORDER BY id DESC LIMIT ?";
        try (Connection c = DriverManager.getConnection(url);
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, conversationId);
            ps.setInt(2, maxTurns);
            List<String[]> rows = new ArrayList<>();
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    rows.add(new String[]{rs.getString(1), rs.getString(2)});
                }
            }
            for (int i = rows.size() - 1; i >= 0; i--) { // reverse → chronological
                out.add(UserMessage.from(rows.get(i)[0]));
                out.add(AiMessage.from(rows.get(i)[1]));
            }
        } catch (Exception e) {
            return List.of();
        }
        return out;
    }

    private void ensureTable() {
        try (Connection c = DriverManager.getConnection(url);
             Statement st = c.createStatement()) {
            st.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS conversation_turns (
                        id             INTEGER PRIMARY KEY AUTOINCREMENT,
                        conv_id        TEXT NOT NULL,
                        user_text      TEXT NOT NULL,
                        assistant_text TEXT NOT NULL
                    )""");
        } catch (Exception e) {
            throw new RuntimeException("Failed to open conversation memory at " + url, e);
        }
    }
}
