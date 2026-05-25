// Round 3 (§8, 18:00–23:00) — j-claw v2: Round 2 + ChatMemory backed by the
// shared mocks/memory.sqlite. Same prompt; now the agent sees prior declines
// and avoids them.
plugins { application }

dependencies {
    implementation(project(":common"))
    implementation(project(":tui"))
    implementation(project(":agent-tools"))
    runtimeOnly(project(":tui-tamboui"))
}

application { mainClass.set("io.gamov.jclaw.round3.Round3App") }

tasks.named<JavaExec>("run") {
    workingDir = rootProject.projectDir
    standardInput = System.`in`
}

// Silence SLF4J "no providers" noise (and keep stray logs off the TUI screen).
dependencies { runtimeOnly("org.slf4j:slf4j-nop:${providers.gradleProperty("slf4jVersion").get()}") }
