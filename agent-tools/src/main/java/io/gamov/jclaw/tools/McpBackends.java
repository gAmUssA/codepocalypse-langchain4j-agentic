package io.gamov.jclaw.tools;

import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.mcp.client.DefaultMcpClient;
import dev.langchain4j.mcp.client.McpClient;
import dev.langchain4j.mcp.client.transport.stdio.StdioMcpTransport;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Connects to the mock MCP server over stdio and exposes a thin {@code call(tool, argsJson)}
 * helper that the ToolSets delegate to. The MCP client handle is a DI detail — the LLM never
 * sees it (demo-spec §5).
 *
 * <p>By default it launches the bundled Quarkus stand-in
 * ({@code mocks/build/quarkus-app/quarkus-run.jar}). To swap in Baruch's real binaries, set
 * {@code JCLAW_MCP_COMMAND} to his launch command — no agent code changes (§2.3).
 *
 * <p>A shutdown hook closes the client so the subprocess is never orphaned (gotchas §6).
 */
public final class McpBackends implements AutoCloseable {

    private final McpClient client;

    public McpBackends() {
        this(defaultCommand());
    }

    public McpBackends(List<String> command) {
        StdioMcpTransport transport = new StdioMcpTransport.Builder()
                .command(command)
                .logEvents(false)
                .build();
        this.client = new DefaultMcpClient.Builder()
                .transport(transport)
                .build();
        Runtime.getRuntime().addShutdownHook(new Thread(this::close, "jclaw-mcp-shutdown"));
    }

    public McpClient client() {
        return client;
    }

    /** Invoke an MCP tool by name with a JSON-object argument string; returns its text result. */
    public String call(String tool, String argsJson) {
        return client.executeTool(ToolExecutionRequest.builder()
                .name(tool)
                .arguments(argsJson)
                .build()).resultText();
    }

    @Override
    public void close() {
        try {
            client.close();
        } catch (Exception ignored) {
            // best-effort
        }
    }

    private static List<String> defaultCommand() {
        String override = System.getenv("JCLAW_MCP_COMMAND");
        if (override != null && !override.isBlank()) {
            return List.of(override.trim().split("\\s+"));
        }
        Path jar = findMockJar();
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        return List.of(java, "-jar", jar.toString());
    }

    /** Walk up from the working directory to find the built Quarkus mock jar. */
    private static Path findMockJar() {
        String rel = "mocks/build/quarkus-app/quarkus-run.jar";
        Path dir = Path.of("").toAbsolutePath();
        for (int i = 0; i < 6 && dir != null; i++, dir = dir.getParent()) {
            Path candidate = dir.resolve(rel);
            if (Files.isRegularFile(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException(
                "Could not find " + rel + ". Build it first: ./gradlew :mocks:quarkusBuild "
                + "(or set JCLAW_MCP_COMMAND to your MCP server launch command).");
    }
}
