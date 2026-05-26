package io.gamov.jclaw.round4;

/**
 * What the user's message is asking for — the output of the Round 4 input classifier
 * ({@link RequestRouter}). Drives the {@code conditionalBuilder}: DECLINE runs the four-phase
 * pipeline, anything else is answered conversationally.
 */
public enum RequestCategory {
    /** "Decline the JNation dinner" — run the identify → deploy → verify → refine pipeline. */
    DECLINE,
    /** "Why did you send it twice?", "what did we tell Roberto last year?" — answer from memory. */
    FOLLOWUP,
    /** Couldn't tell — treated like a follow-up (safe: no side effects). */
    UNKNOWN
}
