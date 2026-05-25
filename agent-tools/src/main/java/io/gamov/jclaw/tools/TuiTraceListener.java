package io.gamov.jclaw.tools;

import dev.langchain4j.agentic.observability.AfterAgentToolExecution;
import dev.langchain4j.agentic.observability.AgentListener;
import dev.langchain4j.agentic.observability.AgentRequest;
import dev.langchain4j.agentic.observability.AgentResponse;
import io.gamov.jclaw.tui.JclawUi;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * Bridges LangChain4j's observability callbacks to the TUI TRACE pane (demo-spec §7):
 * every subtask entry/exit and every tool call becomes a trace line. This is the LC4J
 * equivalent of Koog's {@code handleEvents { ... }}.
 *
 * <p>Register it on any builder with {@code .listener(new TuiTraceListener(ui, modelLabels))}.
 * {@link #inheritedBySubagents()} returns {@code true} so a single registration on the
 * top-level system reports every sub-agent at any depth.
 */
public final class TuiTraceListener implements AgentListener {

    private final JclawUi ui;
    private final Function<String, String> modelLabel;
    private final Map<String, Long> startNanos = new ConcurrentHashMap<>();

    public TuiTraceListener(JclawUi ui) {
        this(ui, name -> "");
    }

    /** @param modelLabel maps an agent name to the model label shown in the trace (e.g. "Sonnet 4"). */
    public TuiTraceListener(JclawUi ui, Function<String, String> modelLabel) {
        this.ui = ui;
        this.modelLabel = modelLabel;
    }

    @Override
    public void beforeAgentInvocation(AgentRequest request) {
        startNanos.put(request.agentName(), System.nanoTime());
        ui.thinking(true);
        ui.traceSubtaskStart(request.agentName(), modelLabel.apply(request.agentName()));
    }

    @Override
    public void afterAgentInvocation(AgentResponse response) {
        Long start = startNanos.remove(response.agentName());
        double seconds = start == null ? 0.0 : (System.nanoTime() - start) / 1_000_000_000.0;
        ui.traceSubtaskEnd(response.agentName(), seconds, true);
        ui.thinking(false);
    }

    @Override
    public void onAgentInvocationError(dev.langchain4j.agentic.observability.AgentInvocationError error) {
        ui.thinking(false);
    }

    @Override
    public void afterAgentToolExecution(AfterAgentToolExecution execution) {
        var tool = execution.toolExecution();
        String name = tool.request().name();
        String result = tool.result() == null ? "" : tool.result();
        ui.traceTool(name, summarize(result));
    }

    @Override
    public boolean inheritedBySubagents() {
        return true;
    }

    private static String summarize(String result) {
        String oneLine = result.replaceAll("\\s+", " ").trim();
        return oneLine.length() <= 60 ? oneLine : oneLine.substring(0, 57) + "...";
    }
}
