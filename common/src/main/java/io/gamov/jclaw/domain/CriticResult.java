package io.gamov.jclaw.domain;

import dev.langchain4j.model.output.structured.Description;

/**
 * The typed verdict that drives the Identify → Deploy → Verify → Refine loop —
 * the flagship LC4J pattern. This is Viktor's equivalent of Koog's
 * {@code CriticResult<T>} (demo-spec §3) and carries the same fields.
 *
 * <p>Routing reads {@link #successful()} and {@link #input()} — real fields, not a
 * stringly-typed score — so branch decisions are compile-checked and the success
 * edge returns a fully typed {@link DeclineDeployment}.
 *
 * @param <T> the domain artifact under review (here {@link DeclineDeployment})
 */
public record CriticResult<T>(
        @Description("true only if the decline is fresh and believable enough to send")
        boolean successful,

        @Description("Why it failed and how to adjust — null when successful")
        String feedback,

        @Description("The plausibility tier the deployment scored")
        PlausibilityTier tier,

        @Description("The artifact that was judged")
        T input
) {
    /** A not-yet-verified placeholder, used as the {@code readState} default. */
    public static <T> CriticResult<T> pending() {
        return new CriticResult<>(false, null, null, null);
    }
}
