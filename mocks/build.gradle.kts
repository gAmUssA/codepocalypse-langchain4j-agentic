// Self-contained stand-in for Baruch's shared MCP servers (§2), built the idiomatic
// way: a Quarkus stdio MCP-server app whose tools are plain @Tool-annotated methods.
// `./gradlew :mocks:quarkusBuild` produces build/quarkus-app/quarkus-run.jar, which
// the agent launches over stdio (StdioMcpTransport). Baruch's real binaries swap in
// by pointing the launch command elsewhere — no agent code changes (§2.3).
plugins {
    java
    id("io.quarkus")
}

val quarkusPlatform = providers.gradleProperty("quarkusPlatformVersion").get()
val mcpServer = providers.gradleProperty("quarkusMcpServerVersion").get()

dependencies {
    implementation(enforcedPlatform("io.quarkus.platform:quarkus-bom:$quarkusPlatform"))
    implementation("io.quarkiverse.mcp:quarkus-mcp-server-stdio:$mcpServer")
    implementation("io.quarkus:quarkus-arc")
}
