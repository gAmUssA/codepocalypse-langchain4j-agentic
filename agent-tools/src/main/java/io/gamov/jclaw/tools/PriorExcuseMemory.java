package io.gamov.jclaw.tools;

import java.util.List;

/**
 * The memory that {@code searchPriorExcuses()} queries (demo-spec §6). Memory is what
 * makes the agent's job hard — it must pick an excuse it hasn't used before.
 *
 * <p>Round 2 wires {@link Empty} (no memory yet → agent reuses an overused flavor and
 * verify fails). Round 3 wires {@link SqlitePriorExcuseMemory} pointed at the seeded
 * {@code mocks/memory.sqlite} → the agent sees the prior declines and avoids them.
 */
public interface PriorExcuseMemory {

    /** Plain-language summaries of prior declines, newest-first; empty when nothing is on record. */
    List<String> searchPriorExcuses();

    /** No memory installed — the Round 2 state. */
    PriorExcuseMemory EMPTY = List::of;

    /** A named, explicit empty implementation for clarity at call sites. */
    final class Empty implements PriorExcuseMemory {
        @Override
        public List<String> searchPriorExcuses() {
            return List.of();
        }
    }
}
