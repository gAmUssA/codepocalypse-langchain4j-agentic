package io.gamov.jclaw.round4;

import dev.langchain4j.agentic.Agent;
import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;
import io.gamov.jclaw.config.Prompts;
import io.gamov.jclaw.domain.CriticResult;
import io.gamov.jclaw.domain.DeclineDeployment;

/**
 * Phase 3 — verifyDecline (demo-spec §4): {@code DeclineDeployment → CriticResult<DeclineDeployment>}.
 * Tools: userTools + readTools (it's the phase that pings the user 👍/👎). Model: reasoning
 * (O3). The typed {@link CriticResult} is what drives the loop — routing reads real fields.
 */
public interface DeclineVerifier {

    @SystemMessage(Prompts.SYSTEM)
    @UserMessage("""
            Verify this staged decline before it goes out: {{deployment}}

            - searchPriorExcuses and readCalendar to confirm the flavor is genuinely fresh.
            - Score a PlausibilityTier. VIKTOR_CLASSIC ALWAYS scores JENNY_FROM_THE_BLOCK (the worst)
              and must fail.
            - Use awaitReaction to ask the user to approve (👍/👎).
            Set successful=true only if the tier is CREDIBLE or AIRTIGHT and the user approved (👍).
            Otherwise successful=false with concrete feedback on what to change (e.g. pick a fresher,
            more believable flavor). Always echo the deployment you judged back in the input field.
            """)
    @Agent(description = "Judges a staged decline, asks the user to approve, returns a typed verdict",
            outputKey = "criticResult")
    CriticResult<DeclineDeployment> verify(@V("deployment") DeclineDeployment deployment);
}
