package ma.emsi.ebank.ebankbot.discord;

import net.dv8tion.jda.api.JDABuilder;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import net.dv8tion.jda.api.events.session.ReadyEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.requests.GatewayIntent;
import net.dv8tion.jda.api.entities.channel.ChannelType;
import ma.emsi.ebank.ebankbot.telegram.AdvisorQueries;
import java.util.concurrent.CompletableFuture;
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
    private final AdvisorQueries advisor;

    @Value("${discord.bot-token:}")
    private String token;

    public DiscordBot(ChatModel chatModel, AdvisorQueries advisor) {
        this.advisor=advisor;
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
        if (event.getChannelType() != ChannelType.PRIVATE) {
            String text=event.getMessage().getContentRaw().toLowerCase(java.util.Locale.ROOT);
            if (text.startsWith("/conseiller"))
                event.getChannel().sendMessage("Envoie le code en message privé au bot.").queue();
            else if (text.startsWith("/clients") || text.startsWith("/comptes") || text.startsWith("/epargne")
                    || text.contains("client") || text.contains("compte") || text.contains("solde"))
                event.getChannel().sendMessage("Consulte les données bancaires en message privé au bot.").queue();
            else if (!text.isBlank()) CompletableFuture.runAsync(() -> respond(event));
            return;
        }
        CompletableFuture.runAsync(() -> respond(event));
    }

    private void respond(MessageReceivedEvent event) {
        String text = event.getMessage().getContentRaw();
        String conversationId = "discord-" + event.getChannel().getId();

        String answer;
        try {
            answer = event.getChannelType() == ChannelType.PRIVATE ? advisor.handleDiscord(event.getAuthor().getId(),text) : null;
            if (answer == null) answer = chatClient.prompt()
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

        while (answer.length() > 1900) {
            int cut=answer.lastIndexOf('\n',1900);
            if (cut < 1) cut=1900;
            send(event,answer.substring(0,cut));
            answer=answer.substring(cut).stripLeading();
        }
        if (!answer.isBlank()) send(event,answer);
    }

    private void send(MessageReceivedEvent event, String text) {
        event.getChannel().sendMessage(text).queue(ignored -> { },
            error -> log.warn("Échec d'envoi de la réponse Discord ({})", error.getClass().getSimpleName()));
    }
}
