package io.gamov.jclaw.round1;

import dev.langchain4j.service.AiServices;
import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import io.gamov.jclaw.config.Models;
import io.gamov.jclaw.config.Prompts;
import io.gamov.jclaw.tui.JclawUi;
import io.gamov.jclaw.tui.UiFactory;

/**
 * Round 1 — "chatbot in 5 minutes" (demo-spec §8, 4:00–9:00).
 *
 * <p>A plain LangChain4j {@link AiServices} one-liner: prompt in, text out. No agentic
 * module, no tools, no memory. This is the deliberate before-picture for the pivot
 * "this isn't an agent" (§8, 9:00–10:00).
 */
public final class Round1App {

    /** The whole "agent": a system prompt and a chat method. */
    interface Jclaw {
        @SystemMessage(Prompts.SYSTEM_OPENER)
        String chat(@UserMessage String message);
    }

    public static void main(String[] args) {
        JclawUi ui = UiFactory.create("j-claw · LangChain4j · Round 1 (chatbot)");

        Jclaw jclaw = AiServices.builder(Jclaw.class)
                .chatModel(Models.chat())
                .build();

        ui.run(() -> {
            ui.chat("j-claw", "Hey, it's j-claw. Ask me to get you out of a dinner. (blank line to quit)");
            String line;
            while (!(line = ui.askUser("you:")).isBlank()) {
                ui.chat("you", line);
                ui.thinking(true);
                try {
                    ui.chat("j-claw", jclaw.chat(line));
                } finally {
                    ui.thinking(false);
                }
            }
            ui.stop();
        });
    }

    private Round1App() {}
}
