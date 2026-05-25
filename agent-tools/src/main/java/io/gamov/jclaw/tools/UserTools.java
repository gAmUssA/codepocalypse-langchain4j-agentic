package io.gamov.jclaw.tools;

import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import io.gamov.jclaw.tui.JclawUi;
import io.gamov.jclaw.tui.Reaction;

/**
 * {@code UserTools(userTelegramId)} — the communication-with-the-user slice (demo-spec §5).
 * The {@code userTelegramId} and the {@link JclawUi} handle are DI constructor params; the
 * LLM only ever sees the {@code @Tool} methods.
 *
 * <p>Granting/withholding this slice is narratively load-bearing: {@code deployDecline}
 * does NOT get these tools (silent commit), so it's {@code verifyDecline} that pings the
 * user for 👍/👎.
 */
public class UserTools {

    private final JclawUi ui;
    private final String userTelegramId; // DI only — never exposed to the model

    public UserTools(JclawUi ui, String userTelegramId) {
        this.ui = ui;
        this.userTelegramId = userTelegramId;
    }

    @Tool("Ask the user a question and return their typed answer.")
    public String askUser(@P("question") String question) {
        ui.chat("j-claw", question);
        return ui.askUser(question);
    }

    @Tool("Send the user a private note that does not require a response.")
    public String pingUserPrivate(@P("note") String note) {
        ui.pingPrivate(note);
        return "delivered to " + userTelegramId;
    }

    @Tool("Ask the user to approve an action with a thumbs up or down. Returns 👍 or 👎.")
    public String awaitReaction(@P("what the user is approving") String summary) {
        ui.chat("j-claw", summary);
        Reaction reaction = ui.awaitReaction("Confirm?");
        return reaction.glyph();
    }
}
