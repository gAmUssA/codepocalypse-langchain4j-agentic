// The three ToolSets (§5) and the plumbing they need: MCP stdio clients, the
// SQLite-backed memory store, and canned attendee data. DI constructor params
// (telegram id, MCP handles, memory) are hidden from the LLM — only @Tool
// methods are exposed.
plugins { `java-library` }

val lc4j = providers.gradleProperty("langchain4jVersion").get()
val agentic = providers.gradleProperty("langchain4jAgenticVersion").get()
val sqlite = providers.gradleProperty("sqliteVersion").get()

dependencies {
    api(project(":common"))
    api(project(":tui"))
    api(platform("dev.langchain4j:langchain4j-bom:$lc4j"))
    api("dev.langchain4j:langchain4j")
    // Pinned betas — NOT managed by the BOM.
    api("dev.langchain4j:langchain4j-agentic:$agentic")
    api("dev.langchain4j:langchain4j-mcp:$agentic")
    implementation("org.xerial:sqlite-jdbc:$sqlite")
    // Silence SLF4J "no providers" noise (e.g. during the seedMemory task).
    runtimeOnly("org.slf4j:slf4j-nop:${providers.gradleProperty("slf4jVersion").get()}")
}

// `./gradlew :agent-tools:seedMemory` writes mocks/memory.sqlite with the 3 prior declines (§6).
tasks.register<JavaExec>("seedMemory") {
    group = "jclaw"
    description = "Seed mocks/memory.sqlite with the three prior declines (§6)."
    mainClass.set("io.gamov.jclaw.tools.MemorySeeder")
    classpath = sourceSets["main"].runtimeClasspath
    args(rootProject.layout.projectDirectory.file("mocks/memory.sqlite").asFile.absolutePath)
}
