package io.gamov.jclaw.config;

import dev.langchain4j.model.anthropic.AnthropicChatModel;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.openai.OpenAiChatModel;
import io.gamov.jclaw.obs.UsageTracker;

/**
 * Multi-provider model factory (Anthropic + OpenAI mix). The four-phase pipeline
 * (demo-spec §4) names fictional models — GPT-5.2 / Sonnet 4 / O3 — which we map
 * onto real ones, per phase, showcasing that LC4J mixes providers freely across a
 * single agentic system:
 *
 * <pre>
 *   identify  → gpt-4o-mini      (OpenAI, cheap)        — spec "GPT-5.2 (cheap)"
 *   deploy    → claude-sonnet-4-5 (Anthropic, mid-tier) — spec "Sonnet 4"
 *   verify    → o3               (OpenAI, reasoning)    — spec "O3 (reasoning)"
 *   refine    → claude-sonnet-4-5 (Anthropic)           — spec "Sonnet 4"
 * </pre>
 *
 * Every default is overridable via env var (e.g. {@code JCLAW_MODEL_VERIFY=claude-opus-4-1})
 * so you can hot-swap on a rate-limit during Q&A. Provider is inferred from the
 * model-name prefix.
 *
 * <p>Requires {@code ANTHROPIC_API_KEY} and/or {@code OPENAI_API_KEY} depending on
 * which providers your chosen models touch.
 */
public final class Models {

    private Models() {}

    private static final int ANTHROPIC_MAX_TOKENS = 4096;

    /** Cheap worker for phase 1 (identify). */
    public static ChatModel identify() {
        return byName(env("JCLAW_MODEL_IDENTIFY", "gpt-4o-mini"));
    }

    /** Mid-tier model for phase 2 (deploy) and phase 4 (refine). */
    public static ChatModel deploy() {
        return byName(env("JCLAW_MODEL_DEPLOY", "claude-sonnet-4-5"));
    }

    /** Reasoning model for the critic (phase 3, verify). */
    public static ChatModel verify() {
        return byName(env("JCLAW_MODEL_VERIFY", "o3"));
    }

    /** Mid-tier model for phase 4 (refine) — same family as deploy. */
    public static ChatModel refine() {
        return byName(env("JCLAW_MODEL_REFINE", "claude-sonnet-4-5"));
    }

    /** Single conversational model for rounds 1–3. */
    public static ChatModel chat() {
        return byName(env("JCLAW_MODEL_CHAT", "claude-sonnet-4-5"));
    }

    /**
     * Fast, cheap input classifier (Round 4 request router). A one-shot intent classifier wants
     * the non-reasoning tier — default gpt-4o-mini; override with {@code JCLAW_MODEL_CLASSIFY}
     * (e.g. {@code o4-mini}) if you want an o-series mini.
     */
    public static ChatModel classify() {
        return byName(env("JCLAW_MODEL_CLASSIFY", "gpt-4o-mini"));
    }

    /** A cheap fallback to hot-swap on a 429 (gotchas §10). */
    public static ChatModel fallback() {
        return byName("gpt-4o-mini");
    }

    /** Build a model by name, inferring the provider from its prefix. */
    public static ChatModel byName(String modelName) {
        if (isOpenAi(modelName)) {
            return OpenAiChatModel.builder()
                    .apiKey(requireKey("OPENAI_API_KEY", modelName))
                    .modelName(modelName)
                    // Leave temperature unset: OpenAI reasoning models (o3) reject non-default values.
                    .listeners(UsageTracker.SHARED)   // per-call token + latency observability (Tier 1)
                    .build();
        }
        return AnthropicChatModel.builder()
                .apiKey(requireKey("ANTHROPIC_API_KEY", modelName))
                .modelName(modelName)
                .maxTokens(ANTHROPIC_MAX_TOKENS)
                .cacheSystemMessages(true)   // cut input-token cost within the prompt-cache TTL
                .listeners(UsageTracker.SHARED)   // per-call token + latency observability (Tier 1)
                .build();
    }

    private static boolean isOpenAi(String modelName) {
        String m = modelName.toLowerCase();
        return m.startsWith("gpt") || m.startsWith("o1") || m.startsWith("o3") || m.startsWith("o4");
    }

    private static String env(String key, String dflt) {
        String v = System.getenv(key);
        return (v == null || v.isBlank()) ? dflt : v;
    }

    private static String requireKey(String envVar, String modelName) {
        String v = System.getenv(envVar);
        if (v == null || v.isBlank()) {
            throw new IllegalStateException(
                    "Missing " + envVar + " (needed for model '" + modelName + "'). "
                    + "Export it, or override the model with the matching JCLAW_MODEL_* env var.");
        }
        return v;
    }
}
