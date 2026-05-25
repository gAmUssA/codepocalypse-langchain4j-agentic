package io.gamov.jclaw.tui;

/**
 * The audience-visible interface for j-claw (demo-spec §7), expressed as a pure-JDK
 * abstraction so the agent side never depends on a specific TUI library. Two
 * implementations exist: {@code ConsoleUi} (always works, used for piped/headless
 * runs) and {@code TambouiUi} (the three-pane shell, loaded reflectively by
 * {@link UiFactory} when a real terminal is present).
 *
 * <p>Implementations own thread-safety: agent callbacks arrive from worker threads,
 * so a TamboUI implementation must hop onto the render thread (the tile's
 * {@code render-thread-discipline} rule).
 */
public interface JclawUi extends AutoCloseable {

    /** Bring the UI up. */
    void start();

    // --- CHAT pane ---

    /** Append a line to the CHAT pane (role e.g. "you", "j-claw"). */
    void chat(String role, String text);

    /** A private DM-style ping to the user (UserTools.pingUserPrivate). */
    void pingPrivate(String text);

    // --- TRACE pane (driven by AgentListener, §7) ---

    /** A subtask started: a new ⟳ line "▸ name   model". */
    void traceSubtaskStart(String subtask, String model);

    /** A subtask finished: mark the line ✓/✗ with its duration. */
    void traceSubtaskEnd(String subtask, double seconds, boolean ok);

    /** A tool call under the current subtask: "└ name → summary". */
    void traceTool(String toolName, String summary);

    /** A free-form trace note. */
    void traceNote(String text);

    // --- PROMPT pane (the only input surface, §7) ---

    /** Ask the user a free-text question (UserTools.askUser); blocks for a line. */
    String askUser(String prompt);

    /** Block until the user presses y (👍) or n (👎) (UserTools.awaitReaction). */
    Reaction awaitReaction(String prompt);

    @Override
    void close();
}
