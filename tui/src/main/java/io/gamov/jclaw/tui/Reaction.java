package io.gamov.jclaw.tui;

/** The 👍/👎 the user presses in the PROMPT pane (demo-spec §7). */
public enum Reaction {
    THUMBS_UP("👍"),
    THUMBS_DOWN("👎");

    private final String glyph;

    Reaction(String glyph) {
        this.glyph = glyph;
    }

    public String glyph() {
        return glyph;
    }

    public boolean approved() {
        return this == THUMBS_UP;
    }
}
