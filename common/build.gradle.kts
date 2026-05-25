// Shared domain types, the J.Lo prompts (§10), and the multi-provider model factory.
plugins { `java-library` }

val lc4j = providers.gradleProperty("langchain4jVersion").get()

dependencies {
    api(platform("dev.langchain4j:langchain4j-bom:$lc4j"))
    // Model clients live here so every round shares one factory (Anthropic + OpenAI mix).
    api("dev.langchain4j:langchain4j")
    api("dev.langchain4j:langchain4j-anthropic")
    api("dev.langchain4j:langchain4j-open-ai")
}
