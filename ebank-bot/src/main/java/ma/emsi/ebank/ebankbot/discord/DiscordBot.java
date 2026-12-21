package ma.emsi.ebank.ebankbot.discord;

import net.dv8tion.jda.api.JDABuilder;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import net.dv8tion.jda.api.events.session.ReadyEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.requests.GatewayIntent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
public class DiscordBot extends ListenerAdapter implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DiscordBot.class);
    private final ChatClient chatClient;

    @Value("${discord.bot-token:}")
    private String token;

    public DiscordBot(ChatModel chatModel) {
        this.chatClient = ChatClient.builder(chatModel)
                .defaultSystem("Tu aides à comprendre les services E-Bank. Ne donne aucune donnée bancaire privée.")
                .build();
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        if (token == null || token.isBlank()) {
            log.warn("Discord désactivé : DISCORD_BOT_TOKEN est absent");
            return;
        }
        JDABuilder.createDefault(token)
                .enableIntents(GatewayIntent.MESSAGE_CONTENT)
                .addEventListeners(this)
                .build();
    }

    @Override
    public void onReady(ReadyEvent event) {
        log.info("Discord connecté sous {}", event.getJDA().getSelfUser().getName());
    }

    @Override
    public void onMessageReceived(MessageReceivedEvent event) {
        if (event.getAuthor().isBot()) return;

        String text = event.getMessage().getContentRaw();
        String conversationId = "discord-" + event.getChannel().getId();

        String answer;
        try {
            answer = chatClient.prompt()
                    .user(text)
                    .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, conversationId))
                    .call()
                    .content();
            if (answer == null || answer.isBlank()) {
                answer = "Je n'ai pas reçu de réponse. Réessaie dans un instant.";
            }
        } catch (Exception e) {
            log.warn("Échec de la réponse Discord ({})", e.getClass().getSimpleName());
            answer = "Désolé, je ne peux pas répondre pour le moment. Réessaie dans un instant.";
        }

        if (answer != null && answer.length() > 1900) {
            answer = answer.substring(0, 1900) + "...";
        }
        event.getChannel().sendMessage(answer).queue(
                ignored -> { },
                error -> log.warn("Échec d'envoi de la réponse Discord ({})", error.getClass().getSimpleName())
        );
    }
}
