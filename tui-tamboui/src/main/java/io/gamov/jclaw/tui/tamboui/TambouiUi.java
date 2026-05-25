package io.gamov.jclaw.tui.tamboui;

import dev.tamboui.toolkit.app.ToolkitRunner;
import dev.tamboui.toolkit.element.Element;
import dev.tamboui.toolkit.elements.Column;
import dev.tamboui.tui.event.Event;
import dev.tamboui.tui.event.KeyCode;
import dev.tamboui.tui.event.KeyEvent;
import io.gamov.jclaw.tui.JclawUi;
import io.gamov.jclaw.tui.Reaction;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalTime;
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
 * {@code UiFactory} when {@code JCLAW_UI=tamboui}.
 *
 * <p><b>Threading:</b> the TamboUI render loop must own the thread it's started on, so
 * {@link #run(Runnable)} drives {@code ToolkitRunner.run(...)} on the calling (main)
 * thread and runs the agent on a worker. State mutations from the worker mark the UI
 * for repaint via {@link ToolkitRunner#runOnRenderThread(Runnable)}.
 *
 * <p>Diagnostics are appended to {@code /tmp/jclaw-tamboui.log} — if the screen is blank,
 * that file says why.
 *
 * <p>Built against TamboUI {@code 0.2.1-SNAPSHOT}; must be run from a real terminal (the
 * Gradle daemon has no TTY — use {@code scripts/run.sh}).
 */
public final class TambouiUi implements JclawUi {

    private enum Mode { IDLE, REACTION, TEXT }

    private static final Path LOG = Path.of(System.getProperty("java.io.tmpdir"), "jclaw-tamboui.log");

    private final String title;

    private final List<String> chatLines = new CopyOnWriteArrayList<>();
    private final List<String> traceLines = new CopyOnWriteArrayList<>();
    private final LinkedBlockingQueue<Object> answers = new LinkedBlockingQueue<>(1);

    private volatile ToolkitRunner runner;
    private volatile Mode mode = Mode.IDLE;
    private volatile String promptText = "type to chat with j-claw — q to quit";
    private volatile String inputBuffer = "";

    // "Thinking" indicator: spinner + a rotating, faintly ridiculous verb.
    private static final String[] SPINNER = {"⠋", "⠙", "⠹", "⠸", "⠼", "⠴", "⠦", "⠧", "⠇", "⠏"};
    private static final String[] VERBS = {
            "Finagling", "Conjuring", "Scheming", "Marinating", "Percolating", "Noodling",
            "Concocting", "Confabulating", "Bamboozling", "Manifesting", "Plotting", "Wrangling",
            "Stalling", "Ghosting the dinner", "Excusing", "Vibing", "Ruminating", "Wriggling free"};
    private final java.util.concurrent.atomic.AtomicInteger busyDepth =
            new java.util.concurrent.atomic.AtomicInteger();
    private volatile String currentSubtask = "";
    private volatile String busyVerb = VERBS[0];
    private volatile long frame = 0;

    public TambouiUi(String title) {
        this.title = title;
    }

    @Override
    public void run(Runnable agentTask) {
        log("run() entered on thread " + Thread.currentThread().getName());
        try {
            runner = ToolkitRunner.create();
            log("ToolkitRunner created");
            runner.eventRouter().addGlobalHandler(this::onEvent);
            runner.scheduleRepeating(this::tick, Duration.ofMillis(120));

            Thread worker = new Thread(() -> {
                try {
                    agentTask.run();
                } catch (Throwable t) {
                    log("agent task error: " + t);
                    chat("j-claw", "error: " + t.getMessage());
                } finally {
                    promptText = "done — press q to quit";
                    nudge();
                }
            }, "jclaw-agent");
            worker.setDaemon(true);
            worker.start();

            log("entering render loop");
            runner.run(this::buildRoot);   // blocks on THIS thread until quit
            log("render loop returned");
        } catch (Throwable t) {
            log("run() failed: " + t);
            throw new IllegalStateException(
                    "TamboUI shell failed to start (" + t + "). Re-run with JCLAW_UI=console. "
                    + "See " + LOG, t);
        }
    }

    // Wrap width (chars). Lines longer than this overflow the pane and trample borders,
    // so we word-wrap and split on newlines before adding. Override with JCLAW_WRAP.
    private static final int WRAP = parseWrap();

    // --- CHAT pane ---

    @Override
    public void chat(String role, String text) {
        addWrapped(chatLines, role + ": " + text);
        nudge();
    }

    @Override
    public void pingPrivate(String text) {
        addWrapped(chatLines, "🔒 (private) " + text);
        nudge();
    }

    // --- TRACE pane ---

    @Override
    public void traceSubtaskStart(String subtask, String model) {
        currentSubtask = subtask;
        addWrapped(traceLines, "▸ " + pad(subtask, 16) + " " + model + "   ⟳");
        nudge();
    }

    @Override
    public void traceSubtaskEnd(String subtask, double seconds, boolean ok) {
        addWrapped(traceLines, "  " + pad(subtask, 16) + String.format(" %4.1fs ", seconds) + (ok ? "✓" : "✗"));
        nudge();
    }

    @Override
    public void traceTool(String toolName, String summary) {
        addWrapped(traceLines, "    └ " + toolName + " → " + summary);
        nudge();
    }

    @Override
    public void traceNote(String text) {
        addWrapped(traceLines, "  " + text);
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
    public void thinking(boolean on) {
        if (on) {
            if (busyDepth.getAndIncrement() == 0) {
                busyVerb = VERBS[(int) (System.nanoTime() % VERBS.length)];
            }
        } else {
            if (busyDepth.decrementAndGet() <= 0) {
                busyDepth.set(0);
                currentSubtask = "";
            }
        }
        nudge();
    }

    @Override
    public void stop() {
        ToolkitRunner r = runner;
        if (r != null && r.isRunning()) {
            r.quit();
        }
    }

    /** Heartbeat: advance the spinner, occasionally rotate the verb, request a repaint. */
    private void tick() {
        frame++;
        if (busyDepth.get() > 0 && frame % 7 == 0) {
            busyVerb = VERBS[(int) ((frame / 7) % VERBS.length)];
        }
        nudge();
    }

    // --- rendering ---

    private Element buildRoot() {
        Column inner = column(
                panel("CHAT", bottomList(chatLines)).rounded().fill(),
                panel("TRACE", bottomList(traceLines)).rounded().fill(),
                panel("PROMPT", text(promptDisplay())).rounded().length(3)
        ).spacing(0);
        // Yellow outer frame = LC4J brand color (§7).
        return panel(title, inner).rounded().yellow();
    }

    /** A list that keeps recent history and auto-scrolls to the newest line. */
    private static dev.tamboui.toolkit.elements.ListElement<?> bottomList(List<String> lines) {
        List<String> rows = tail(lines, 500);
        var el = list(rows);
        el.highlightSymbol("");   // no "> " marker on the newest row
        el.stickyScroll();        // keep following the bottom as rows are appended
        el.scrollToEnd();         // and start pinned to the newest line
        return el;
    }

    private String promptDisplay() {
        if (mode == Mode.TEXT) {
            return "> " + promptText + "  " + inputBuffer + "▌";
        }
        if (mode == Mode.REACTION) {
            return "> " + promptText;
        }
        if (busyDepth.get() > 0) {
            String spin = SPINNER[(int) (frame % SPINNER.length)];
            String where = currentSubtask.isEmpty() ? "" : "  (" + currentSubtask + ")";
            return spin + " " + busyVerb + "…" + where;
        }
        return "> " + promptText;
    }

    // --- event handling ---

    private dev.tamboui.toolkit.event.EventResult onEvent(Event event) {
        if (!(event instanceof KeyEvent key)) {
            return dev.tamboui.toolkit.event.EventResult.UNHANDLED;
        }
        if (key.isCtrlC()) {
            stop();
            return dev.tamboui.toolkit.event.EventResult.HANDLED;
        }
        if (mode != Mode.IDLE) {
            log("key in " + mode + ": code=" + key.code() + " cp=" + key.codePoint());
        }
        switch (mode) {
            case REACTION -> {
                if (key.isCharIgnoreCase('y')) submit(Reaction.THUMBS_UP);
                else if (key.isCharIgnoreCase('n')) submit(Reaction.THUMBS_DOWN);
                else if (isEnter(key)) submit(Reaction.THUMBS_UP);   // Enter = approve
                return dev.tamboui.toolkit.event.EventResult.HANDLED;
            }
            case TEXT -> {
                if (isEnter(key)) {
                    log("submit TEXT: \"" + inputBuffer + "\"");
                    submit(inputBuffer);
                } else if (isBackspace(key)) {
                    if (!inputBuffer.isEmpty()) inputBuffer = inputBuffer.substring(0, inputBuffer.length() - 1);
                    nudge();
                } else if (isPrintable(key)) {
                    inputBuffer += key.character();
                    nudge();
                }
                return dev.tamboui.toolkit.event.EventResult.HANDLED;
            }
            default -> {
                if (key.isCharIgnoreCase('q')) {
                    stop();
                    return dev.tamboui.toolkit.event.EventResult.HANDLED;
                }
                return dev.tamboui.toolkit.event.EventResult.UNHANDLED;
            }
        }
    }

    // Enter and Backspace arrive as KeyCode on some terminals and as control chars (CR/LF, DEL)
    // on others — accept both so submit always works.
    private static boolean isEnter(KeyEvent key) {
        return key.isKey(KeyCode.ENTER) || key.codePoint() == 13 || key.codePoint() == 10;
    }

    private static boolean isBackspace(KeyEvent key) {
        return key.isKey(KeyCode.BACKSPACE) || key.codePoint() == 127 || key.codePoint() == 8;
    }

    private static boolean isPrintable(KeyEvent key) {
        return key.code() == KeyCode.CHAR && key.codePoint() >= 32;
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

    /** Word-wrap {@code text} (honoring embedded newlines) to {@link #WRAP} and append each row. */
    private static void addWrapped(List<String> target, String text) {
        for (String paragraph : text.split("\n", -1)) {
            String para = paragraph.replace("\r", "").replace("\t", "  ");
            if (para.isEmpty()) {
                target.add("");
                continue;
            }
            StringBuilder cur = new StringBuilder();
            for (String word : para.split(" ")) {
                // Hard-break a word that's longer than the wrap width.
                while (word.length() > WRAP) {
                    if (cur.length() > 0) {
                        target.add(cur.toString());
                        cur.setLength(0);
                    }
                    target.add(word.substring(0, WRAP));
                    word = word.substring(WRAP);
                }
                if (cur.length() == 0) {
                    cur.append(word);
                } else if (cur.length() + 1 + word.length() <= WRAP) {
                    cur.append(' ').append(word);
                } else {
                    target.add(cur.toString());
                    cur.setLength(0);
                    cur.append(word);
                }
            }
            if (cur.length() > 0) {
                target.add(cur.toString());
            }
        }
    }

    private static int parseWrap() {
        try {
            int w = Integer.parseInt(System.getenv().getOrDefault("JCLAW_WRAP", "88"));
            return Math.max(20, w);
        } catch (NumberFormatException e) {
            return 88;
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

    private static void log(String msg) {
        try (PrintStream ps = new PrintStream(Files.newOutputStream(LOG,
                java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND))) {
            ps.println(LocalTime.now() + "  " + msg);
        } catch (IOException ignored) {
            // diagnostics are best-effort
        }
    }
}
