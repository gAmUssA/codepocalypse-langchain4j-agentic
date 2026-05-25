package io.gamov.jclaw.domain;

/** Receipt returned by organizer-mcp's {@code sendDecline()} (demo-spec §2.2). */
public record DeclineReceipt(
        boolean delivered,
        String deliveredAt
) {}
