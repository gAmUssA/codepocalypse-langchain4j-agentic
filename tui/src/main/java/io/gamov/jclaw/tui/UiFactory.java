package io.gamov.jclaw.tui;

/**
 * Selects a {@link JclawUi} implementation at runtime.
 *
 * <ul>
 *   <li>{@code JCLAW_UI=console} → always {@link ConsoleUi}.</li>
 *   <li>{@code JCLAW_UI=tamboui} → force the TamboUI shell (fails loudly if absent).</li>
 *   <li>otherwise → TamboUI when a real terminal is attached and the optional
 *       {@code :tui-tamboui} module is on the classpath; else console.</li>
 * </ul>
 *
 * The TamboUI implementation is loaded reflectively so the core demo compiles and
 * runs even when the snapshot artifact can't be resolved (demo-spec §7 risk).
 */
public final class UiFactory {

    private static final String TAMBOUI_IMPL = "io.gamov.jclaw.tui.tamboui.TambouiUi";

    private UiFactory() {}

    public static JclawUi create(String title) {
        String mode = System.getenv().getOrDefault("JCLAW_UI", "auto").toLowerCase();
        return switch (mode) {
            case "console" -> new ConsoleUi(title);
            case "tamboui" -> tamboui(title).orElseThrow(() -> new IllegalStateException(
                    "JCLAW_UI=tamboui but " + TAMBOUI_IMPL + " is not on the classpath "
                    + "(is :tui-tamboui a runtime dependency and the snapshot resolvable?)"));
            default -> {
                boolean hasTty = System.console() != null;
                yield (hasTty ? tamboui(title) : java.util.Optional.<JclawUi>empty())
                        .orElseGet(() -> new ConsoleUi(title));
            }
        };
    }

    private static java.util.Optional<JclawUi> tamboui(String title) {
        try {
            Class<?> impl = Class.forName(TAMBOUI_IMPL);
            JclawUi ui = (JclawUi) impl.getConstructor(String.class).newInstance(title);
            return java.util.Optional.of(ui);
        } catch (Throwable t) {
            return java.util.Optional.empty();
        }
    }
}
