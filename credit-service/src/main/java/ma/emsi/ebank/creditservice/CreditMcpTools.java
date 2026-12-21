package ma.emsi.ebank.creditservice;

import org.springframework.stereotype.Service;
import org.springframework.ai.mcp.annotation.*;
import java.util.List;
@Service
public class CreditMcpTools {
    private final TokenStore tokens;
    private final CreditService service;
    private final CreditRepository repo;
    public CreditMcpTools(TokenStore t, CreditService s, CreditRepository r) { tokens=t; service=s; repo=r; }
    @McpTool(name="submit_credit", description="Dépose une demande avec un jeton de confirmation")
    public CreditRequest submit(@McpToolParam(description="Jeton à usage unique", required=true) String token) {
        var e=tokens.consume(token,"submit");
        return service.create(e.subject(),e.amount(),e.months(),"Telegram");
    }
    @McpTool(name="my_credit_status", description="Consulte les demandes du client vérifié")
    public List<CreditRequest> status(@McpToolParam(description="Jeton de consultation", required=true) String token) {
        var e=tokens.consume(token,"status");
        return repo.findByCustomerSubject(e.subject());
    }
}
