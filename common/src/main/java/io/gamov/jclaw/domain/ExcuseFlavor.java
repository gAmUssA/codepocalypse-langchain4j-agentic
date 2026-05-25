package io.gamov.jclaw.domain;

/**
 * The catalogue of excuse flavors (demo-spec §3). Overused flavors appear in the
 * canned calendar and the pre-seeded memory; the agent must pick a fresh one.
 */
public enum ExcuseFlavor {
    EMERGENCY_MEETING,   // overused — JNation 2025
    FAMILY_OBLIGATION,   // overused — Devoxx 2025
    DEADLINE,            // unused, available
    HOTEL_ISSUE,         // overused — Spring I/O 2026
    JET_LAG_HONEST,      // unused, available — the "good" answer
    VIKTOR_CLASSIC,      // §10 — the comedy answer ("cold start times" / "Quarkus — block")
}
