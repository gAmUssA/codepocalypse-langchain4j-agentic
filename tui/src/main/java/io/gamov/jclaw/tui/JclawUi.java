package io.gamov.jclaw.tui;

/**
 * The audience-visible interface for j-claw (demo-spec §7), expressed as a pure-JDK
 * abstraction so the agent side never depends on a specific TUI library. Two
 * implementations exist: {@code ConsoleUi} (always works, used for piped/headless
 * runs) and {@code TambouiUi} (the three-pane shell, loaded reflectively by
 * {@link UiFactory} when {@code JCLAW_UI=tamboui}).
 *
 * <p><b>Threading contract:</b> {@link #run(Runnable)} owns the calling thread (a TUI
 * render loop must run on the thread that owns the terminal) and executes the agent
 * work on a worker thread. The agent thread calls {@link #chat}, {@code trace*},
 * {@link #askUser} and {@link #awaitReaction}; the implementation marshals those onto
 * the render thread as needed.
 */
public interface JclawUi extends AutoCloseable {

    /**
     * Bring the UI up and run {@code agentTask} on a worker thread. Blocks until the UI
     * exits (the user quits, or — for the console — the task returns).
     */
    void run(Runnable agentTask);

    // --- CHAT pane ---

    /** Append a line to the CHAT pane (role e.g. "you", "j-claw"). */
    void chat(String role, String text);

    /** A private DM-style ping to the user (UserTools.pingUserPrivate). */
    void pingPrivate(String text);

    // --- TRACE pane (driven by AgentListener, §7) ---

    /** A subtask started: a new ⟳ line "▸ name   model". */
    void traceSubtaskStart(String subtask, String model);

    /**
     * A subtask finished: mark the line ✓/✗ with its duration and an optional {@code metrics}
     * suffix (e.g. token usage like {@code "1,240 tok"}); pass {@code ""} for none.
     */
    void traceSubtaskEnd(String subtask, double seconds, boolean ok, String metrics);

    /** A tool call under the current subtask: "└ name → summary". */
    void traceTool(String toolName, String summary);

    /** A free-form trace note. */
    void traceNote(String text);

    // --- PROMPT pane (the only input surface, §7) ---

    /** Ask the user a free-text question (UserTools.askUser); blocks for a line. */
    String askUser(String prompt);

    /** Block until the user presses y (👍) or n (👎) (UserTools.awaitReaction). */
    Reaction awaitReaction(String prompt);

    /**
     * Mark the agent as busy ({@code on=true}) or done ({@code on=false}). Calls nest
     * (one {@code false} per {@code true}); while the count is positive the UI shows a
     * spinner with a rotating "thinking" verb. No-op for the console.
     */
    void thinking(boolean on);

    /** Request the UI to exit (so {@link #run} returns). */
    void stop();

    @Override
    default void close() {
        stop();
    }
}
