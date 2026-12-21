package ma.emsi.ebank.ebankbot.telegram;

import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.spec.McpSchema;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class CreditConversation {
    private record Draft(long amount, int months) {}
    private final Map<String,Draft> drafts=new ConcurrentHashMap<>();
    private final Map<String,Long> amounts=new ConcurrentHashMap<>();
    private final List<McpSyncClient> clients;
    private final RestClient http=RestClient.create();
    @Value("${CREDIT_INTERNAL_URL:http://localhost:8084}") private String url;
    @Value("${TELEGRAM_SERVICE_SECRET:}") private String secret;
    public CreditConversation(List<McpSyncClient> clients) { this.clients=clients; }

    private String permit(String path, Map<String,Object> body, String field) {
        Map<?,?> response=http.post().uri(url + "/internal/telegram/" + path)
            .header("X-Service-Secret",secret).body(body).retrieve().body(Map.class);
        return field.isEmpty() ? "" : (String) Objects.requireNonNull(response).get(field);
    }
    private String tool(String name, String token) {
        for (McpSyncClient client : clients) {
            if (client.listTools().tools().stream().anyMatch(t -> t.name().equals(name))) {
                var result=client.callTool(new McpSchema.CallToolRequest(name,Map.of("token",token)));
                if (Boolean.TRUE.equals(result.isError())) throw new IllegalStateException("Échec de l’outil crédit");
                return result.content().toString();
            }
        }
        throw new IllegalStateException("Outil crédit indisponible");
    }
    public String handle(String chat, String text) {
        String[] parts=text.trim().split("\\s+");
        try {
            if (parts[0].equalsIgnoreCase("/lier")) {
                if (parts.length != 2) return "Utilise /lier CODE obtenu dans Angular.";
                permit("link",Map.of("chatId",chat,"code",parts[1]),"");
                return "Compte Telegram associé.";
            }
            if (parts[0].equalsIgnoreCase("/credit")) {
                drafts.remove(chat);
                amounts.remove(chat);
                if (parts.length == 1) {
                    amounts.put(chat,0L);
                    return "Quel montant souhaites-tu emprunter en MAD ?";
                }
                if (parts.length != 3) return "Utilise /credit MONTANT DUREE_EN_MOIS.";
                long amount=Long.parseLong(parts[1]); int months=Integer.parseInt(parts[2]);
                if (amount <= 0 || months < 1 || months > 360) return "Montant ou durée invalide.";
                drafts.put(chat,new Draft(amount,months));
                return "Demande de " + amount + " MAD sur " + months + " mois. Confirme avec /confirmer ou annule avec /annuler.";
            }
            if (parts[0].equalsIgnoreCase("/annuler")) {
                drafts.remove(chat); amounts.remove(chat); return "Demande annulée.";
            }
            if (parts[0].equalsIgnoreCase("/confirmer")) {
                Draft d=drafts.remove(chat);
                if (d == null) return "Aucune demande à confirmer.";
                String token=permit("permit",Map.of("chatId",chat,"amount",d.amount(),"months",d.months()),"token");
                return tool("submit_credit",token);
            }
            if (parts[0].equalsIgnoreCase("/statut")) {
                String token=permit("status-permit",Map.of("chatId",chat),"token");
                return tool("my_credit_status",token);
            }
            if (text.toLowerCase(Locale.ROOT).contains("demande de crédit")) {
                drafts.remove(chat); amounts.put(chat,0L);
                return "Quel montant souhaites-tu emprunter en MAD ?";
            }
            if (amounts.containsKey(chat) && parts.length == 1) {
                long value=Long.parseLong(parts[0]);
                if (amounts.get(chat)==0L) {
                    if (value <= 0 || value > 100000000) return "Montant invalide.";
                    amounts.put(chat,value);
                    return "Pour combien de mois ?";
                }
                if (value < 1 || value > 360) return "Durée invalide.";
                long amount=amounts.remove(chat);
                drafts.put(chat,new Draft(amount,(int)value));
                return "Demande de " + amount + " MAD sur " + value + " mois. Confirme avec /confirmer ou annule avec /annuler.";
            }
            return null;
        } catch (Exception e) {
            return "Impossible de traiter la demande. Vérifie ton association Telegram et réessaie.";
        }
    }
}
