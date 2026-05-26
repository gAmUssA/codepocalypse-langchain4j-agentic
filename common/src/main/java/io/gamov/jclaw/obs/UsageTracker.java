package io.gamov.jclaw.obs;

import dev.langchain4j.model.chat.listener.ChatModelListener;
import dev.langchain4j.model.chat.listener.ChatModelRequestContext;
import dev.langchain4j.model.chat.listener.ChatModelResponseContext;
import dev.langchain4j.model.output.TokenUsage;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Model-call observability (Tier 1): a {@link ChatModelListener} that records token usage
 * and latency for every LLM call and attributes it to the agent that made it.
 *
 * <p>This sits one layer <em>below</em> {@code AgentListener}: the agentic layer reports
 * which sub-agent ran, but only this model-level hook sees real token counts — and it sums
 * across the multiple round-trips a tool-using agent makes (which {@code AgentResponse
 * .chatResponse()} cannot, being the last call only).
 *
 * <p><b>Correlation.</b> Agents run synchronously on the invoking thread, so a {@link
 * ThreadLocal} "current agent" set from the agent layer ({@code TuiTraceListener
 * .beforeAgentInvocation} calls {@link #beginAgent}) lines up with the model calls that
 * agent then makes on the same thread. {@link #forFinishedAgent} returns the usage for that
 * one invocation (fresh each {@code beginAgent}), so a looped agent reports per-pass — while
 * {@link #total} accumulates across the whole run.
 *
 * <p>A single {@link #SHARED} instance is attached to every model by the {@code Models}
 * factory, so all rounds get per-call token figures in the TRACE pane for free.
 */
public final class UsageTracker implements ChatModelListener {

    /** Process-wide tracker attached to every model built by {@code Models}. */
    public static final UsageTracker SHARED = new UsageTracker();

    /** Aggregated token + latency figures for one agent invocation or a whole run. */
    public record Usage(long inputTokens, long outputTokens, int calls, double seconds) {
        public static final Usage EMPTY = new Usage(0, 0, 0, 0);

        public long totalTokens() {
            return inputTokens + outputTokens;
        }

        Usage plus(long in, long out, double sec) {
            return new Usage(inputTokens + in, outputTokens + out, calls + 1, seconds + sec);
        }
    }

    /** Per-thread accumulator for the agent invocation currently running on that thread. */
    private static final class Frame {
        final String agent;
        Usage usage = Usage.EMPTY;

        Frame(String agent) {
            this.agent = agent;
        }
    }

    private static final String START_NANOS = "io.gamov.jclaw.start-nanos";

    private final ThreadLocal<Frame> current = new ThreadLocal<>();
    private final AtomicReference<Usage> total = new AtomicReference<>(Usage.EMPTY);
    // Per-agent totals accumulated across the run (survives loop iterations) for the breakdown report.
    private final Map<String, Usage> byAgent = new ConcurrentHashMap<>();
    // The actual model name each agent's calls reported (so the report shows real models, not labels).
    private final Map<String, String> modelByAgent = new ConcurrentHashMap<>();

    /** Called from the agent layer right before an agent runs: starts a fresh per-invocation tally. */
    public void beginAgent(String agentName) {
        current.set(new Frame(agentName == null ? "" : agentName));
    }

    @Override
    public void onRequest(ChatModelRequestContext ctx) {
        // The same attributes map is handed to onResponse for this call — stash the start time there.
        ctx.attributes().put(START_NANOS, System.nanoTime());
    }

    @Override
    public void onResponse(ChatModelResponseContext ctx) {
        Object start = ctx.attributes().get(START_NANOS);
        double seconds = start instanceof Long s ? (System.nanoTime() - s) / 1_000_000_000.0 : 0.0;

        TokenUsage tu = ctx.chatResponse() == null ? null : ctx.chatResponse().tokenUsage();
        long in = count(tu == null ? null : tu.inputTokenCount());
        long out = count(tu == null ? null : tu.outputTokenCount());

        Frame f = current.get();
        if (f != null) {
            f.usage = f.usage.plus(in, out, seconds);
            byAgent.merge(f.agent, new Usage(in, out, 1, seconds),
                          (a, b) -> a.plus(b.inputTokens(), b.outputTokens(), b.seconds()));
            String model = ctx.chatResponse() == null ? null : ctx.chatResponse().modelName();
            if (model != null && !model.isBlank()) {
                modelByAgent.put(f.agent, model);
            }
        }
        total.updateAndGet(u -> u.plus(in, out, seconds));
    }

    /**
     * Usage for the agent that just finished on this thread — or {@link Usage#EMPTY} if the
     * named agent isn't the current frame (e.g. an orchestrator that made no model calls).
     */
    public Usage forFinishedAgent(String agentName) {
        Frame f = current.get();
        return f != null && f.agent.equals(agentName) ? f.usage : Usage.EMPTY;
    }

    /** Cumulative usage since the last {@link #reset()} (use for the per-run summary line). */
    public Usage total() {
        return total.get();
    }

    /** Per-agent totals accumulated across the run (looped agents are summed over all passes). */
    public Map<String, Usage> perAgentTotals() {
        return new LinkedHashMap<>(byAgent);
    }

    /** The actual model name each agent reported this run (empty until a response arrives). */
    public Map<String, String> modelByAgent() {
        return new LinkedHashMap<>(modelByAgent);
    }

    /** Zero the run totals and drop this thread's frame — call at the start of each user turn. */
    public void reset() {
        total.set(Usage.EMPTY);
        byAgent.clear();
        modelByAgent.clear();
        current.remove();
    }

    private static long count(Integer i) {
        return i == null ? 0 : i;
    }
}
