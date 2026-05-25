// TamboUI three-pane shell (§7). Optional module: depends on a SNAPSHOT artifact.
// Rounds load this implementation reflectively via UiFactory, so the core build
// stays green even if the snapshot repo is unreachable on stage.
plugins { `java-library` }

val tamboui = providers.gradleProperty("tambouiVersion").get()

dependencies {
    api(project(":tui"))
    implementation(platform("dev.tamboui:tamboui-bom:$tamboui"))
    implementation("dev.tamboui:tamboui-toolkit")
    runtimeOnly("dev.tamboui:tamboui-jline3-backend")
}
