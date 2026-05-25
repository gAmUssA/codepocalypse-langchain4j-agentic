package io.gamov.jclaw.tools;

import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.ChatMessageDeserializer;
import dev.langchain4j.data.message.ChatMessageSerializer;
import dev.langchain4j.store.memory.chat.ChatMemoryStore;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.List;

/**
 * LC4J {@link ChatMemoryStore} backed by the same {@code mocks/memory.sqlite} file the
 * other side uses (demo-spec §6/§11). This is the LangChain4j equivalent of Koog's
 * {@code SqliteChatHistoryProvider}: install it on a {@code MessageWindowChatMemory} and
 * the conversation persists in the shared sqlite file.
 */
public final class SqliteChatMemoryStore implements ChatMemoryStore {

    private final String url;

    public SqliteChatMemoryStore(Path sqliteFile) {
        this.url = "jdbc:sqlite:" + sqliteFile.toAbsolutePath();
        ensureTable();
    }

    @Override
    public List<ChatMessage> getMessages(Object memoryId) {
        try (Connection c = DriverManager.getConnection(url);
             PreparedStatement ps = c.prepareStatement(
                     "SELECT messages_json FROM chat_messages WHERE memory_id = ?")) {
            ps.setString(1, String.valueOf(memoryId));
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return ChatMessageDeserializer.messagesFromJson(rs.getString(1));
                }
            }
        } catch (Exception e) {
            return List.of();
        }
        return List.of();
    }

    @Override
    public void updateMessages(Object memoryId, List<ChatMessage> messages) {
        String json = ChatMessageSerializer.messagesToJson(messages);
        try (Connection c = DriverManager.getConnection(url);
             PreparedStatement ps = c.prepareStatement(
                     "INSERT INTO chat_messages(memory_id, messages_json) VALUES (?, ?) "
                     + "ON CONFLICT(memory_id) DO UPDATE SET messages_json = excluded.messages_json")) {
            ps.setString(1, String.valueOf(memoryId));
            ps.setString(2, json);
            ps.executeUpdate();
        } catch (Exception e) {
            throw new RuntimeException("Failed to persist chat memory", e);
        }
    }

    @Override
    public void deleteMessages(Object memoryId) {
        try (Connection c = DriverManager.getConnection(url);
             PreparedStatement ps = c.prepareStatement(
                     "DELETE FROM chat_messages WHERE memory_id = ?")) {
            ps.setString(1, String.valueOf(memoryId));
            ps.executeUpdate();
        } catch (Exception ignored) {
            // best-effort
        }
    }

    private void ensureTable() {
        try (Connection c = DriverManager.getConnection(url);
             PreparedStatement ps = c.prepareStatement(
                     "CREATE TABLE IF NOT EXISTS chat_messages "
                     + "(memory_id TEXT PRIMARY KEY, messages_json TEXT NOT NULL)")) {
            ps.executeUpdate();
        } catch (Exception e) {
            throw new RuntimeException("Failed to open chat memory store at " + url, e);
        }
    }
}
