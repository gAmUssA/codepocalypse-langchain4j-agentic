package io.gamov.jclaw.tui;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/**
 * A plain-terminal {@link JclawUi}: CHAT / TRACE / PROMPT rendered as prefixed,
 * ANSI-colored lines on a single scrolling stream. Always works (no TTY required,
 * survives piped stdin), so it is the headless and fallback implementation.
 *
 * <p>Under this implementation {@link #run} simply executes the agent task on the
 * calling thread — input is read straight from stdin — and returns when it completes.
 */
public final class ConsoleUi implements JclawUi {

    private static final String RESET = "[0m";
    private static final String YELLOW = "[33m";   // LC4J brand color (§7)
    private static final String DIM = "[2m";
    private static final String CYAN = "[36m";
    private static final String GREEN = "[32m";
    private static final String RED = "[31m";

    private final String title;
    private final Object lock = new Object();
    private final BufferedReader in =
            new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));

    public ConsoleUi(String title) {
        this.title = title;
    }

    @Override
    public void run(Runnable agentTask) {
        synchronized (lock) {
            System.out.println(YELLOW + "┌─ " + title + " " + "─".repeat(Math.max(0, 50 - title.length()))
                    + RESET);
            System.out.println(DIM + "  CHAT · TRACE · PROMPT   (press y=👍 / n=👎 when asked)" + RESET);
        }
        try {
            agentTask.run();
        } finally {
            synchronized (lock) {
                System.out.println(YELLOW + "└" + "─".repeat(52) + RESET);
            }
        }
    }

    @Override
    public void chat(String role, String text) {
        line("💬 " + CYAN + role + RESET + ": " + text);
    }

    @Override
    public void pingPrivate(String text) {
        line("🔒 " + DIM + "(private) " + text + RESET);
    }

    @Override
    public void traceSubtaskStart(String subtask, String model) {
        line("▸ " + YELLOW + pad(subtask, 18) + RESET + DIM + " " + model + "   ⟳" + RESET);
    }

    @Override
    public void traceSubtaskEnd(String subtask, double seconds, boolean ok, String metrics) {
        String mark = ok ? GREEN + "✓" : RED + "✗";
        String suffix = (metrics == null || metrics.isEmpty()) ? "" : DIM + "  " + metrics + RESET;
        line("  " + pad(subtask, 18) + DIM + String.format(" %4.1fs ", seconds) + RESET + mark + RESET + suffix);
    }

    @Override
    public void traceTool(String toolName, String summary) {
        line("    └ " + toolName + DIM + " → " + summary + RESET);
    }

    @Override
    public void traceNote(String text) {
        line("  " + DIM + text + RESET);
    }

    @Override
    public String askUser(String prompt) {
        synchronized (lock) {
            System.out.print("> " + prompt + " ");
            System.out.flush();
            try {
                String response = in.readLine();
                return response == null ? "" : response.trim();
            } catch (Exception e) {
                return "";
            }
        }
    }

    @Override
    public Reaction awaitReaction(String prompt) {
        synchronized (lock) {
            while (true) {
                System.out.print("> " + prompt + " [y=👍 / n=👎] ");
                System.out.flush();
                try {
                    String response = in.readLine();
                    if (response == null) return Reaction.THUMBS_DOWN; // EOF → decline
                    response = response.trim().toLowerCase();
                    if (response.startsWith("y")) return Reaction.THUMBS_UP;
                    if (response.startsWith("n")) return Reaction.THUMBS_DOWN;
                } catch (Exception e) {
                    return Reaction.THUMBS_DOWN;
                }
            }
        }
    }

    @Override
    public void thinking(boolean on) {
        // No-op: the streaming TRACE lines already convey progress on the console.
    }

    @Override
    public void stop() {
        // Nothing to tear down — run() returns when the agent task completes.
    }

    private void line(String s) {
        synchronized (lock) {
            System.out.println(s);
        }
    }

    private static String pad(String s, int width) {
        if (s.length() >= width) return s;
        return s + " ".repeat(width - s.length());
    }
}
