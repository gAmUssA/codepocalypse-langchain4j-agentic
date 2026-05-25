// Round 1 (§8, 4:00–9:00) — "chatbot in 5 min". A plain AiService one-liner,
// no agentic module, no tools, no memory. The deliberate before-picture.
plugins { application }

val lc4j = providers.gradleProperty("langchain4jVersion").get()

dependencies {
    implementation(project(":common"))
    implementation(project(":tui"))
    implementation(platform("dev.langchain4j:langchain4j-bom:$lc4j"))
    implementation("dev.langchain4j:langchain4j")
    runtimeOnly(project(":tui-tamboui"))
}

application { mainClass.set("io.gamov.jclaw.round1.Round1App") }

tasks.named<JavaExec>("run") {
    workingDir = rootProject.projectDir
    standardInput = System.`in`
}

// Silence SLF4J "no providers" noise (and keep stray logs off the TUI screen).
dependencies { runtimeOnly("org.slf4j:slf4j-nop:${providers.gradleProperty("slf4jVersion").get()}") }
