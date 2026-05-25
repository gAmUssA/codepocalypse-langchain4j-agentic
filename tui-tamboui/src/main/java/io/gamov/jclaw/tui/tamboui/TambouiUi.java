package io.gamov.jclaw.tui.tamboui;

import dev.tamboui.toolkit.app.ToolkitRunner;
import dev.tamboui.toolkit.element.Element;
import dev.tamboui.toolkit.elements.Column;
import dev.tamboui.tui.event.Event;
import dev.tamboui.tui.event.KeyCode;
import dev.tamboui.tui.event.KeyEvent;
import io.gamov.jclaw.tui.JclawUi;
import io.gamov.jclaw.tui.Reaction;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.LinkedBlockingQueue;

import static dev.tamboui.toolkit.Toolkit.column;
import static dev.tamboui.toolkit.Toolkit.list;
import static dev.tamboui.toolkit.Toolkit.panel;
import static dev.tamboui.toolkit.Toolkit.text;

/**
 * TamboUI three-pane shell for j-claw (demo-spec §7): CHAT / TRACE / PROMPT, yellow
 * (LC4J) header, {@code y}=👍 / {@code n}=👎 reactions. Loaded reflectively by
 * {@code UiFactory} only when a real terminal is attached.
 *
 * <p>Render-thread discipline (per the {@code jbaruch/tamboui} tile rule): the agent
 * runs on worker threads, so every state mutation nudges a repaint via
 * {@link ToolkitRunner#runOnRenderThread(Runnable)} and the render {@code Supplier}
 * rebuilds the layout from immutable snapshots of the pane state.
 *
 * <p>Built and compiled against TamboUI {@code 0.2.1-SNAPSHOT}. Interactive behavior
 * (key capture, repaint cadence) must be verified in a real TTY — it cannot be
 * exercised from a Gradle/CI task (the scaffold-toolkit-app skill's "real terminal"
 * requirement).
 */
public final class TambouiUi implements JclawUi {

    private enum Mode { IDLE, REACTION, TEXT }

    private final String title;

    private final List<String> chatLines = new CopyOnWriteArrayList<>();
    private final List<String> traceLines = new CopyOnWriteArrayList<>();
    private final LinkedBlockingQueue<Object> answers = new LinkedBlockingQueue<>(1);

    private volatile ToolkitRunner runner;
    private volatile Thread renderThread;
    private volatile Mode mode = Mode.IDLE;
    private volatile String promptText = "type to chat with j-claw — q to quit";
    private volatile String inputBuffer = "";

    public TambouiUi(String title) {
        this.title = title;
    }

    @Override
    public void start() {
        try {
            runner = ToolkitRunner.create();
            runner.eventRouter().addGlobalHandler(this::onEvent);
            // A gentle repaint heartbeat so background state changes surface promptly.
            runner.scheduleRepeating(this::nudge, Duration.ofMillis(120));
            renderThread = new Thread(() -> {
                try {
                    runner.run(this::buildRoot);
                } catch (Exception e) {
                    System.err.println("[tamboui] render loop ended: " + e);
                }
            }, "jclaw-tambo-render");
            renderThread.setDaemon(true);
            renderThread.start();
            // Wait until the loop is live before returning control to the agent.
            for (int i = 0; i < 200 && (runner == null || !runner.isRunning()); i++) {
                Thread.sleep(10);
            }
        } catch (Exception e) {
            throw new IllegalStateException("Failed to start TamboUI shell", e);
        }
    }

    // --- CHAT pane ---

    @Override
    public void chat(String role, String text) {
        chatLines.add(role + ": " + text);
        nudge();
    }

    @Override
    public void pingPrivate(String text) {
        chatLines.add("🔒 (private) " + text);
        nudge();
    }

    // --- TRACE pane ---

    @Override
    public void traceSubtaskStart(String subtask, String model) {
        traceLines.add("▸ " + pad(subtask, 16) + " " + model + "   ⟳");
        nudge();
    }

    @Override
    public void traceSubtaskEnd(String subtask, double seconds, boolean ok) {
        traceLines.add("  " + pad(subtask, 16) + String.format(" %4.1fs ", seconds) + (ok ? "✓" : "✗"));
        nudge();
    }

    @Override
    public void traceTool(String toolName, String summary) {
        traceLines.add("    └ " + toolName + " → " + summary);
        nudge();
    }

    @Override
    public void traceNote(String text) {
        traceLines.add("  " + text);
        nudge();
    }

    // --- PROMPT pane (the only input surface) ---

    @Override
    public String askUser(String prompt) {
        promptText = prompt;
        inputBuffer = "";
        mode = Mode.TEXT;
        nudge();
        Object answer = take();
        mode = Mode.IDLE;
        return answer instanceof String s ? s : "";
    }

    @Override
    public Reaction awaitReaction(String prompt) {
        promptText = prompt + "   [y=👍 / n=👎]";
        mode = Mode.REACTION;
        nudge();
        Object answer = take();
        mode = Mode.IDLE;
        promptText = "type to chat with j-claw — q to quit";
        nudge();
        return answer instanceof Reaction r ? r : Reaction.THUMBS_DOWN;
    }

    @Override
    public void close() {
        ToolkitRunner r = runner;
        if (r != null && r.isRunning()) {
            r.quit();
        }
    }

    // --- rendering ---

    private Element buildRoot() {
        Column inner = column(
                panel("CHAT", list(tail(chatLines, 200))).rounded().fill(),
                panel("TRACE", list(tail(traceLines, 200))).rounded().fill(),
                panel("PROMPT", text(promptDisplay())).rounded().length(3)
        ).spacing(0);
        // Yellow outer frame = LC4J brand color (§7).
        return panel(title, inner).rounded().yellow();
    }

    private String promptDisplay() {
        if (mode == Mode.TEXT) {
            return "> " + promptText + "  " + inputBuffer + "▌";
        }
        return "> " + promptText;
    }

    // --- event handling ---

    private dev.tamboui.toolkit.event.EventResult onEvent(Event event) {
        if (!(event instanceof KeyEvent key)) {
            return dev.tamboui.toolkit.event.EventResult.UNHANDLED;
        }
        if (key.isCtrlC()) {
            runner.quit();
            return dev.tamboui.toolkit.event.EventResult.HANDLED;
        }
        switch (mode) {
            case REACTION -> {
                if (key.isCharIgnoreCase('y')) submit(Reaction.THUMBS_UP);
                else if (key.isCharIgnoreCase('n')) submit(Reaction.THUMBS_DOWN);
                return dev.tamboui.toolkit.event.EventResult.HANDLED;
            }
            case TEXT -> {
                if (key.isKey(KeyCode.ENTER)) {
                    submit(inputBuffer);
                } else if (key.isKey(KeyCode.BACKSPACE)) {
                    if (!inputBuffer.isEmpty()) inputBuffer = inputBuffer.substring(0, inputBuffer.length() - 1);
                    nudge();
                } else if (key.code() == KeyCode.CHAR) {
                    inputBuffer += key.character();
                    nudge();
                }
                return dev.tamboui.toolkit.event.EventResult.HANDLED;
            }
            default -> {
                if (key.isCharIgnoreCase('q')) {
                    runner.quit();
                    return dev.tamboui.toolkit.event.EventResult.HANDLED;
                }
                return dev.tamboui.toolkit.event.EventResult.UNHANDLED;
            }
        }
    }

    private void submit(Object value) {
        answers.offer(value);
    }

    private Object take() {
        try {
            return answers.take();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return mode == Mode.REACTION ? Reaction.THUMBS_DOWN : "";
        }
    }

    private void nudge() {
        ToolkitRunner r = runner;
        if (r != null && r.isRunning()) {
            r.runOnRenderThread(() -> { /* state already mutated; this requests a repaint */ });
        }
    }

    private static List<String> tail(List<String> src, int n) {
        int size = src.size();
        if (size <= n) return new ArrayList<>(src);
        return new ArrayList<>(src.subList(size - n, size));
    }

    private static String pad(String s, int width) {
        return s.length() >= width ? s : s + " ".repeat(width - s.length());
    }
}
