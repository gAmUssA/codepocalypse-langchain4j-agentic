package io.gamov.jclaw.domain;

/**
 * How believable a decline is (demo-spec §3). {@link #JENNY_FROM_THE_BLOCK} is the
 * worst tier and the shared joke (§10) — verify always fails on it. The tier name
 * stays identical on both Koog and LC4J sides.
 */
public enum PlausibilityTier {
    AIRTIGHT,
    CREDIBLE,
    THIN,
    JENNY_FROM_THE_BLOCK,
}
