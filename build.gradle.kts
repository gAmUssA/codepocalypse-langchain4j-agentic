// j-claw (LangChain4j Agentic side) — JNation 2026 demo.
// Root build: shared Java 21 + `-parameters` config for every module.
// `-parameters` is MANDATORY: without it @V("name") binds null silently.

subprojects {
    apply(plugin = "java")

    repositories {
        mavenCentral()
        maven("https://central.sonatype.com/repository/maven-snapshots/") {
            mavenContent { snapshotsOnly() }
        }
    }

    extensions.configure<JavaPluginExtension> {
        toolchain { languageVersion.set(JavaLanguageVersion.of(21)) }
    }

    tasks.withType<JavaCompile>().configureEach {
        options.compilerArgs.add("-parameters")
        options.encoding = "UTF-8"
    }

    tasks.withType<Test>().configureEach { useJUnitPlatform() }
}
