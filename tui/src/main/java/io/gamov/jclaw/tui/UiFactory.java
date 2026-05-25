package io.gamov.jclaw.tui;

/**
 * Selects a {@link JclawUi} implementation at runtime.
 *
 * <ul>
 *   <li>{@code JCLAW_UI=tamboui} → the TamboUI three-pane shell. Needs a <b>real terminal</b>,
 *       so run the installed dist binary, not {@code ./gradlew run} (the Gradle daemon has no
 *       TTY → JLine falls back to a "dumb terminal").</li>
 *   <li>{@code JCLAW_UI=console} or unset (default) → {@link ConsoleUi} — clean, always works,
 *       correct under {@code ./gradlew run} and piped/headless invocations.</li>
 * </ul>
 *
 * The TamboUI implementation is loaded reflectively so the core demo compiles and runs even
 * when the snapshot artifact can't be resolved (demo-spec §7 risk).
 */
public final class UiFactory {

    private static final String TAMBOUI_IMPL = "io.gamov.jclaw.tui.tamboui.TambouiUi";

    private UiFactory() {}

    public static JclawUi create(String title) {
        String mode = System.getenv().getOrDefault("JCLAW_UI", "console").toLowerCase();
        if ("tamboui".equals(mode)) {
            return tamboui(title).orElseThrow(() -> new IllegalStateException(
                    "JCLAW_UI=tamboui but " + TAMBOUI_IMPL + " is not on the classpath "
                    + "(is :tui-tamboui a runtime dependency and the snapshot resolvable?)"));
        }
        // Default is console: it's the clean, reliable choice and the only sane option under
        // the Gradle daemon. The TamboUI shell is an explicit opt-in run from a real terminal.
        return new ConsoleUi(title);
    }

    private static java.util.Optional<JclawUi> tamboui(String title) {
        // JLine logs a WARNING via java.util.logging when it can't get a real terminal — keep
        // the screen clean; ConsoleUi is the fallback path anyway.
        java.util.logging.Logger.getLogger("org.jline").setLevel(java.util.logging.Level.OFF);
        try {
            Class<?> impl = Class.forName(TAMBOUI_IMPL);
            JclawUi ui = (JclawUi) impl.getConstructor(String.class).newInstance(title);
            return java.util.Optional.of(ui);
        } catch (Throwable t) {
            return java.util.Optional.empty();
        }
    }
}
