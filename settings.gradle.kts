rootProject.name = "jclaw-lc4j"

pluginManagement {
    val quarkusPluginVersion: String by settings
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
    plugins {
        id("io.quarkus") version quarkusPluginVersion
    }
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
        // TamboUI publishes only snapshots for now (see demo-spec §7).
        maven("https://central.sonatype.com/repository/maven-snapshots/") {
            mavenContent { snapshotsOnly() }
        }
    }
}

include(
    "common",
    "mocks",
    "tui",
    "tui-tamboui",
    "agent-tools",
    "round1-chatbot",
    "round2-tools-mcp",
    "round3-memory",
    "round4-pipeline",
)
