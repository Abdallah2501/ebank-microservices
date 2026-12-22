package ma.emsi.ebank.ebankbot.telegram;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.spec.McpSchema;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import java.util.*;

@Service
public class AdvisorQueries {
    private final List<McpSyncClient> clients;
    private final ObjectMapper json=new ObjectMapper();
    private final RestClient http=RestClient.create();
    @Value("${CREDIT_INTERNAL_URL:http://localhost:8084}") private String url;
    @Value("${TELEGRAM_SERVICE_SECRET:}") private String secret;

    public AdvisorQueries(List<McpSyncClient> clients) { this.clients=clients; }

    private Map<?,?> access(String path, Map<String,Object> body) {
        return http.post().uri(url+"/internal/telegram/"+path).header("X-Service-Secret",secret)
            .body(body).retrieve().body(Map.class);
    }

    private String list(String tool, boolean savingsOnly) throws Exception {
        for (McpSyncClient client : clients) {
            if (client.listTools().tools().stream().noneMatch(t -> t.name().equals(tool))) continue;
            var result=client.callTool(new McpSchema.CallToolRequest(tool,Map.of()));
            if (Boolean.TRUE.equals(result.isError())) throw new IllegalStateException("Outil indisponible");
            List<JsonNode> rows=new ArrayList<>();
            for (var content : result.content()) {
                if (content instanceof McpSchema.TextContent text) {
                    JsonNode node=json.readTree(text.text());
                    if (node.isArray()) node.forEach(rows::add); else rows.add(node);
                }
            }
            StringJoiner output=new StringJoiner("\n");
            for (JsonNode row : rows) {
                if (savingsOnly && !"SAVING_ACCOUNT".equals(row.path("type").asText())) continue;
                if (tool.equals("get_all_customers")) {
                    output.add(row.path("id").asText()+" · "+row.path("name").asText());
                } else {
                    output.add(row.path("accountId").asText()+" · client "+row.path("customerId").asText()
                        +" · "+row.path("balance").asText()+" "+row.path("currency").asText());
                }
            }
            return output.length()==0 ? "Aucun résultat." : output.toString();
        }
        throw new IllegalStateException("Outil indisponible");
    }

    public String handle(String chat, String text) {
        return handle(chat,text,"Telegram");
    }
    public String handleDiscord(String userId, String text) {
        return handle("discord:"+userId,text,"Discord");
    }
    private String handle(String chat, String text, String platform) {
        String q=java.text.Normalizer.normalize(text.toLowerCase(Locale.ROOT),java.text.Normalizer.Form.NFD)
            .replaceAll("\\p{M}","").trim();
        if (q.startsWith("/conseiller")) {
            String[] parts=text.trim().split("\\s+");
            if (parts.length!=2) return "Utilise /conseiller CODE obtenu dans Angular.";
            try { access("advisor-link",Map.of("chatId",chat,"code",parts[1])); return "Accès conseiller associé pour 1 heure."; }
            catch (Exception e) { return "Code invalide ou expiré. Génère un nouveau code dans Angular."; }
        }
        if (q.equals("/deconnexion")) {
            try { access("advisor-unlink",Map.of("chatId",chat)); return "Accès conseiller retiré."; }
            catch (Exception e) { return "Impossible de retirer l’accès pour le moment."; }
        }
        boolean customers=q.equals("/clients") || (q.contains("client") && (q.contains("liste") || q.contains("tous") || q.contains("donne")));
        boolean savings=q.equals("/epargne") || q.contains("saving account") || (q.contains("compte") && q.contains("epargne"));
        boolean accounts=q.equals("/comptes") || (q.contains("compte") && (q.contains("liste") || q.contains("tous") || q.contains("donne")));
        if (!customers && !savings && !accounts) return null;
        try {
            if (!Boolean.TRUE.equals(access("advisor-check",Map.of("chatId",chat)).get("authorized")))
                return "Associe ton compte conseiller dans Angular avec « Associer "+platform+" conseiller », puis envoie /conseiller CODE ici en privé.";
            return list(customers ? "get_all_customers" : "get_all_accounts",savings && !customers);
        } catch (Exception e) { return "Le service bancaire est temporairement indisponible. Réessaie plus tard."; }
    }
}
