package io.gamov.jclaw.tui.tamboui;

import dev.tamboui.style.Color;
import dev.tamboui.text.Line;
import dev.tamboui.toolkit.app.ToolkitRunner;
import dev.tamboui.toolkit.element.Element;
import dev.tamboui.toolkit.elements.Column;
import dev.tamboui.toolkit.elements.Panel;
import dev.tamboui.toolkit.elements.TextElement;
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

    // Persistent list elements (NOT rebuilt each frame) so stickyScroll keeps following the
    // bottom as rows are appended. Rebuilding them every render would reset the scroll to top.
    private final dev.tamboui.toolkit.elements.ListElement<?> chatList = newLogList();
    private final dev.tamboui.toolkit.elements.ListElement<?> traceList = newLogList();
    private volatile dev.tamboui.toolkit.elements.ListElement<?> scrollTarget = chatList;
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
        Color color = "you".equals(role) ? Color.LIGHT_CYAN
                : "j-claw".equals(role) ? Color.LIGHT_GREEN
                : Color.WHITE;
        append(chatList, role + ": " + text, color);
    }

    @Override
    public void pingPrivate(String text) {
        append(chatList, "🔒 (private) " + text, Color.GRAY);
    }

    // --- TRACE pane ---

    @Override
    public void traceSubtaskStart(String subtask, String model) {
        currentSubtask = subtask;
        append(traceList, "▸ " + pad(subtask, 16) + " " + model + "   ⟳", Color.LIGHT_YELLOW);
    }

    @Override
    public void traceSubtaskEnd(String subtask, double seconds, boolean ok) {
        append(traceList, "  " + pad(subtask, 16) + String.format(" %4.1fs ", seconds) + (ok ? "✓" : "✗"),
                ok ? Color.GREEN : Color.LIGHT_RED);
    }

    @Override
    public void traceTool(String toolName, String summary) {
        append(traceList, "    └ " + toolName + " → " + summary, Color.GRAY);
    }

    @Override
    public void traceNote(String text) {
        append(traceList, "  " + text, Color.DARK_GRAY);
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

    /**
     * Heartbeat: animate the spinner while busy. When idle we do NOT repaint, so a manual
     * scroll-back isn't snapped back to the bottom by a forced re-render.
     */
    private void tick() {
        if (busyDepth.get() <= 0) {
            return;
        }
        frame++;
        if (frame % 7 == 0) {
            busyVerb = VERBS[(int) ((frame / 7) % VERBS.length)];
        }
        nudge();
    }

    // --- rendering ---

    private Element buildRoot() {
        boolean chatActive = scrollTarget == chatList;
        boolean traceActive = scrollTarget == traceList;

        Panel chatPanel = panel(chatList);
        styleScrollPane(chatPanel, "CHAT", chatActive, Color.CYAN, Color.LIGHT_CYAN);

        Panel tracePanel = panel(traceList);
        styleScrollPane(tracePanel, "TRACE", traceActive, Color.MAGENTA, Color.LIGHT_MAGENTA);

        TextElement promptEl = text(promptDisplay());
        Panel promptPanel = panel("PROMPT", promptEl).rounded().length(3);
        if (mode == Mode.REACTION) {
            promptEl.yellow();
            promptPanel.borderColor(Color.LIGHT_YELLOW);
        } else if (busyDepth.get() > 0) {
            promptEl.cyan();
            promptPanel.borderColor(Color.LIGHT_BLUE);
        } else if (mode == Mode.TEXT) {
            promptEl.white();
            promptPanel.borderColor(Color.GREEN);
        } else {
            promptEl.gray();
            promptPanel.borderColor(Color.GREEN);
        }

        Column inner = column(chatPanel, tracePanel, promptPanel).spacing(0);
        // Yellow outer frame = LC4J brand color (§7), with a help line along the bottom.
        Panel outer = panel(title, inner);
        outer.rounded();
        outer.borderColor(Color.YELLOW);
        outer.bottomTitle("Tab/←→ switch pane · ↑↓ PgUp/PgDn scroll · q quit");
        return outer;
    }

    /**
     * Style a scrollable pane. The active (scroll-target) pane gets a bold bright border and a
     * full-color title with a ⇕ marker; inactive panes keep their colored border but their
     * title is grayed.
     */
    private static void styleScrollPane(Panel panel, String titleText, boolean active, Color base, Color bright) {
        if (active) {
            panel.thick();            // bold border on the selected pane
            panel.borderColor(bright);
            panel.title(Line.from(titleText + "  ⇕").fg(bright).bold());
        } else {
            panel.rounded();
            panel.borderColor(base);
            panel.title(Line.from(titleText).fg(Color.GRAY));   // grayed title when not active
        }
        panel.fill();
    }

    private static dev.tamboui.toolkit.elements.ListElement<?> newLogList() {
        var el = list();
        el.highlightSymbol("");   // no "> " marker on the newest row
        el.stickyScroll();        // pin to the bottom and keep following appended rows
        el.scrollbar();           // show a scrollbar when content overflows
        // NOT focusable: making it focusable lets the framework eat Tab for focus traversal.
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
        // Switch which pane the scroll keys drive (CHAT <-> TRACE): Tab or Left/Right arrows.
        // Tab may arrive as KeyCode.TAB or as a control char (codepoint 9).
        if (key.isKey(KeyCode.TAB) || key.codePoint() == 9
                || key.isKey(KeyCode.LEFT) || key.isKey(KeyCode.RIGHT)) {
            scrollTarget = (scrollTarget == chatList) ? traceList : chatList;
            log("switch -> scrollTarget=" + (scrollTarget == chatList ? "CHAT" : "TRACE"));
            nudge();
            return dev.tamboui.toolkit.event.EventResult.HANDLED;
        }
        // Manual scroll-back works in any mode (no inline cursor to fight over).
        if (isScrollKey(key)) {
            scrollTarget.handleKeyEvent(key, true);
            nudge();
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

    private static boolean isScrollKey(KeyEvent key) {
        return key.isKey(KeyCode.UP) || key.isKey(KeyCode.DOWN)
                || key.isKey(KeyCode.PAGE_UP) || key.isKey(KeyCode.PAGE_DOWN)
                || key.isKey(KeyCode.HOME) || key.isKey(KeyCode.END);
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

    /** Append {@code content} to a log list as colored, word-wrapped rows (on the render thread). */
    private void append(dev.tamboui.toolkit.elements.ListElement<?> el, String content, Color color) {
        List<String> rows = wrap(content, WRAP);
        Runnable add = () -> {
            for (String row : rows) {
                TextElement t = text(row);
                if (color != null) {
                    t.fg(color);
                }
                el.add(t);
            }
        };
        ToolkitRunner r = runner;
        if (r != null && r.isRunning()) {
            r.runOnRenderThread(add);
        } else {
            add.run();   // before the loop starts (single-threaded); safe
        }
        nudge();
    }

    /** Word-wrap {@code text} (honoring embedded newlines) to {@code width}, hard-breaking long words. */
    private static List<String> wrap(String text, int width) {
        List<String> out = new ArrayList<>();
        for (String paragraph : text.split("\n", -1)) {
            String para = paragraph.replace("\r", "").replace("\t", "  ");
            if (para.isEmpty()) {
                out.add("");
                continue;
            }
            StringBuilder cur = new StringBuilder();
            for (String word : para.split(" ")) {
                while (word.length() > width) {
                    if (cur.length() > 0) {
                        out.add(cur.toString());
                        cur.setLength(0);
                    }
                    out.add(word.substring(0, width));
                    word = word.substring(width);
                }
                if (cur.length() == 0) {
                    cur.append(word);
                } else if (cur.length() + 1 + word.length() <= width) {
                    cur.append(' ').append(word);
                } else {
                    out.add(cur.toString());
                    cur.setLength(0);
                    cur.append(word);
                }
            }
            if (cur.length() > 0) {
                out.add(cur.toString());
            }
        }
        return out;
    }

    private static int parseWrap() {
        try {
            int w = Integer.parseInt(System.getenv().getOrDefault("JCLAW_WRAP", "88"));
            return Math.max(20, w);
        } catch (NumberFormatException e) {
            return 88;
        }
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
