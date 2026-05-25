package io.gamov.jclaw.round4;

import dev.langchain4j.agentic.Agent;
import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;
import io.gamov.jclaw.config.Prompts;
import io.gamov.jclaw.domain.DeclineDeployment;

/**
 * Phase 4 — refineDecline (demo-spec §4): {@code (deployment, feedback) → DeclineDeployment}.
 * Tools: readTools + writeTools. Model: mid-tier (Sonnet 4). Runs only when verify failed,
 * consuming the critic's feedback to pick a fresher, more believable flavor (e.g. JET_LAG_HONEST).
 */
public interface DeclineRefiner {

    @SystemMessage(Prompts.SYSTEM)
    @UserMessage("""
            The previous decline was rejected.
            Previous deployment: {{deployment}}
            Reviewer feedback: {{feedback}}

            Revise it using the feedback. Pick a fresher, more believable flavor (JET_LAG_HONEST is a
            strong honest choice). Re-stage the backing calendar event if the story changed.
            Do NOT send the decline yet — delivery happens after the user approves.
            Return an improved DeclineDeployment.
            """)
    @Agent(description = "Revises a rejected decline using the critic's feedback",
            outputKey = "deployment")
    DeclineDeployment refine(@V("deployment") DeclineDeployment deployment,
                             @V("feedback") String feedback);
}
