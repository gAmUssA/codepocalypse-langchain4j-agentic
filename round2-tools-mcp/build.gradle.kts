// Round 2 (§8, 10:00–18:00) — j-claw v1: a single agent wired to UserTools +
// ReadTools + WriteTools and the two mock MCP servers. No memory yet, so it
// happily reuses an overused excuse and verify FAILS.
plugins { application }

dependencies {
    implementation(project(":common"))
    implementation(project(":tui"))
    implementation(project(":agent-tools"))
    runtimeOnly(project(":tui-tamboui"))
}

application { mainClass.set("io.gamov.jclaw.round2.Round2App") }

tasks.named<JavaExec>("run") {
    workingDir = rootProject.projectDir
    standardInput = System.`in`
}

// Silence SLF4J "no providers" noise (and keep stray logs off the TUI screen).
dependencies { runtimeOnly("org.slf4j:slf4j-nop:${providers.gradleProperty("slf4jVersion").get()}") }
