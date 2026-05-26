package io.gamov.jclaw.tui.tamboui;

import dev.tamboui.style.Color;
import dev.tamboui.text.Line;
import dev.tamboui.toolkit.app.ToolkitRunner;
import dev.tamboui.toolkit.element.Element;
import dev.tamboui.toolkit.elements.Column;
import dev.tamboui.toolkit.elements.Panel;
import dev.tamboui.toolkit.elements.TextElement;
import dev.tamboui.tui.TuiConfig;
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
 * <p>Scroll &amp; focus follow the TamboUI rules from the {@code jbaruch/tamboui} tile:
 * <ul>
 *   <li><b>persistent-stateful-elements</b>: the CHAT/TRACE {@code ListElement}s are fields,
 *       reused across renders, so stickyScroll/selection survive.</li>
 *   <li><b>enable-mouse-capture-when-scrollable</b>: the runner is created with
 *       {@code mouseCapture(true)} so the wheel reaches the lists' built-in scroll handling.</li>
 *   <li><b>focusable-needs-id</b>: each list is {@code .id(...).focusable()} so the focus
 *       manager registers it; <b>Tab</b> cycles focus and arrows/PgUp/PgDn scroll the focused
 *       pane (handled by the framework — we don't route keys manually).</li>
 * </ul>
 *
 * <p>Must run from a real terminal (the Gradle daemon has no TTY — use {@code scripts/run.sh}).
 * Diagnostics: {@code $TMPDIR/jclaw-tamboui.log}.
 */
public final class TambouiUi implements JclawUi {

    private enum Mode { IDLE, REACTION, TEXT }

    private static final Path LOG = Path.of(System.getProperty("java.io.tmpdir"), "jclaw-tamboui.log");
    private static final int WRAP = parseWrap();

    private final String title;

    // Persistent, focusable list elements (rule: persistent-stateful-elements + focusable-needs-id).
    private final dev.tamboui.toolkit.elements.ListElement<?> chatList = newLogList("chat");
    private final dev.tamboui.toolkit.elements.ListElement<?> traceList = newLogList("trace");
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
            // mouseCapture(true): without it the wheel never reaches ListElement.handleMouseEvent.
            runner = ToolkitRunner.create(TuiConfig.builder().mouseCapture(true).build());
            runner.eventRouter().addGlobalHandler(this::onEvent);
            runner.scheduleRepeating(this::tick, Duration.ofMillis(120));
            // Give CHAT the initial keyboard focus once the first render has registered it.
            runner.schedule(() -> runner.runOnRenderThread(() -> {
                try {
                    if (isBlank(runner.focusManager().focusedId())) {
                        runner.focusManager().setFocus("chat");
                    }
                } catch (Exception ignored) {
                    // focus is best-effort; Tab still works
                }
            }), Duration.ofMillis(200));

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

            runner.run(this::buildRoot);   // blocks on THIS thread until quit
            log("render loop returned");
        } catch (Throwable t) {
            log("run() failed: " + t);
            throw new IllegalStateException(
                    "TamboUI shell failed to start (" + t + "). Re-run with JCLAW_UI=console. See " + LOG, t);
        }
    }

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
        append(chatList, "🔒 (private) " + text, Color.LIGHT_MAGENTA);
    }

    // --- TRACE pane (projector-safe colors: saturated primaries, no gray fg) ---

    @Override
    public void traceSubtaskStart(String subtask, String model) {
        currentSubtask = subtask;
        append(traceList, "▸ " + pad(subtask, 16) + " " + model + "   ⟳", Color.LIGHT_YELLOW);
    }

    @Override
    public void traceSubtaskEnd(String subtask, double seconds, boolean ok, String metrics) {
        String suffix = (metrics == null || metrics.isEmpty()) ? "" : "  " + metrics;
        append(traceList, "  " + pad(subtask, 16) + String.format(" %4.1fs ", seconds) + (ok ? "✓" : "✗") + suffix,
                ok ? Color.GREEN : Color.LIGHT_RED);
    }

    @Override
    public void traceTool(String toolName, String summary) {
        append(traceList, "    └ " + toolName + " → " + summary, Color.LIGHT_CYAN);
    }

    @Override
    public void traceNote(String text) {
        append(traceList, "  " + text, Color.LIGHT_BLUE);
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
        } else if (busyDepth.decrementAndGet() <= 0) {
            busyDepth.set(0);
            currentSubtask = "";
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

    /** Heartbeat: animate the spinner while busy (no repaint when idle, so a scroll-back holds). */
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
        String focused = "chat";
        ToolkitRunner r = runner;
        if (r != null) {
            String f = r.focusManager().focusedId();
            if (!isBlank(f)) {
                focused = f;
            }
        }
        boolean chatActive = "chat".equals(focused);
        boolean traceActive = "trace".equals(focused);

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
        } else {
            promptEl.white();
            promptPanel.borderColor(Color.GREEN);
        }

        Column inner = column(chatPanel, tracePanel, promptPanel).spacing(0);
        Panel outer = panel(title, inner);
        outer.rounded();
        outer.borderColor(Color.YELLOW);   // LC4J brand
        outer.bottomTitle("Tab switch pane · ↑↓ PgUp/PgDn / wheel scroll · y/n approve · q quit");
        return outer;
    }

    /** Active (focused) pane: bold bright border + full-color title with ⇕; inactive: grayed title. */
    private static void styleScrollPane(Panel panel, String titleText, boolean active, Color base, Color bright) {
        if (active) {
            panel.thick();
            panel.borderColor(bright);
            panel.title(Line.from(titleText + "  ⇕").fg(bright).bold());
        } else {
            panel.rounded();
            panel.borderColor(base);
            panel.title(Line.from(titleText).fg(Color.GRAY));
        }
        panel.fill();
    }

    private static dev.tamboui.toolkit.elements.ListElement<?> newLogList(String id) {
        var el = list();
        el.id(id);                // rule: focusable-needs-id (paired with focusable below)
        el.focusable();           // Tab focus + keyboard scroll routing
        el.highlightSymbol("");   // no "> " marker on the newest row
        el.stickyScroll();        // pin to the bottom and keep following appended rows
        el.scrollbar();           // show a scrollbar when content overflows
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
    // We only capture what the prompt needs; everything else (Tab focus, arrow/PgUp scroll,
    // mouse wheel) is left UNHANDLED so the framework routes it to the focused list.

    private dev.tamboui.toolkit.event.EventResult onEvent(Event event) {
        if (!(event instanceof KeyEvent key)) {
            return dev.tamboui.toolkit.event.EventResult.UNHANDLED;   // mouse → framework (wheel scroll)
        }
        if (key.isCtrlC()) {
            stop();
            return dev.tamboui.toolkit.event.EventResult.HANDLED;
        }
        switch (mode) {
            case REACTION -> {
                if (key.isCharIgnoreCase('y')) {
                    submit(Reaction.THUMBS_UP);
                    return dev.tamboui.toolkit.event.EventResult.HANDLED;
                }
                if (key.isCharIgnoreCase('n') || isEnter(key)) {
                    submit(key.isCharIgnoreCase('n') ? Reaction.THUMBS_DOWN : Reaction.THUMBS_UP);
                    return dev.tamboui.toolkit.event.EventResult.HANDLED;
                }
                return dev.tamboui.toolkit.event.EventResult.UNHANDLED;   // arrows scroll the focused pane
            }
            case TEXT -> {
                if (isEnter(key)) {
                    submit(inputBuffer);
                    return dev.tamboui.toolkit.event.EventResult.HANDLED;
                }
                if (isBackspace(key)) {
                    if (!inputBuffer.isEmpty()) inputBuffer = inputBuffer.substring(0, inputBuffer.length() - 1);
                    nudge();
                    return dev.tamboui.toolkit.event.EventResult.HANDLED;
                }
                if (isPrintable(key)) {
                    inputBuffer += key.character();
                    nudge();
                    return dev.tamboui.toolkit.event.EventResult.HANDLED;
                }
                return dev.tamboui.toolkit.event.EventResult.UNHANDLED;   // Tab/arrows → focus + scroll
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

    // Enter/Backspace may arrive as KeyCode or as control chars (CR/LF, DEL) depending on terminal.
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

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private static int parseWrap() {
        try {
            return Math.max(20, Integer.parseInt(System.getenv().getOrDefault("JCLAW_WRAP", "88")));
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
