// Round 4 (§8, 25:00–37:00) — THE HEADLINE. The four-phase pipeline
// identify → deploy → verify → refine, driven by a typed CriticResult<T>,
// with per-phase models and per-phase tool slicing, plus the LC4J observability
// reveal (AgentMonitor + HtmlReportGenerator).
plugins { application }

dependencies {
    implementation(project(":common"))
    implementation(project(":tui"))
    implementation(project(":agent-tools"))
    runtimeOnly(project(":tui-tamboui"))
}

application { mainClass.set("io.gamov.jclaw.round4.Round4App") }

// Run from the repo root so mocks/memory.sqlite and the mock jar resolve by relative path,
// and forward the console's stdin/out so the TUI works in a real terminal.
tasks.named<JavaExec>("run") {
    workingDir = rootProject.projectDir
    standardInput = System.`in`
}

// Silence SLF4J "no providers" noise (and keep stray logs off the TUI screen).
dependencies { runtimeOnly("org.slf4j:slf4j-nop:${providers.gradleProperty("slf4jVersion").get()}") }
