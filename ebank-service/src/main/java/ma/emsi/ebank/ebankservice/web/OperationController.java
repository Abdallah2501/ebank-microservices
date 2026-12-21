package ma.emsi.ebank.ebankservice.web;

import ma.emsi.ebank.ebankservice.repositories.BankAccountRepository;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import java.time.Instant;
import java.util.UUID;

@RestController @RequestMapping("/api/operations")
public class OperationController {
    private final BankAccountRepository accounts;
    private final KafkaTemplate<String,String> kafka;
    private final com.fasterxml.jackson.databind.ObjectMapper json = new com.fasterxml.jackson.databind.ObjectMapper();
    public OperationController(BankAccountRepository accounts, KafkaTemplate<String,String> kafka) {
        this.accounts=accounts; this.kafka=kafka;
    }
    public record Input(String accountId, String type, double amount) {}
    public record Event(String id, String accountId, String type, double amount, String timestamp) {}
    @PostMapping @Transactional
    public Event record(@RequestBody Input input) throws Exception {
        if (!Double.isFinite(input.amount()) || input.amount() <= 0 ||
                !("DEBIT".equals(input.type()) || "CREDIT".equals(input.type())))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        var account=accounts.findById(input.accountId()).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if ("DEBIT".equals(input.type()) && account.getBalance() < input.amount())
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Solde insuffisant");
        account.setBalance(account.getBalance() + ("CREDIT".equals(input.type()) ? input.amount() : -input.amount()));
        accounts.save(account);
        Event event=new Event(UUID.randomUUID().toString(),input.accountId(),input.type(),input.amount(),Instant.now().toString());
        String payload=json.writeValueAsString(event);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCommit() { kafka.send("bank-operations",event.accountId(),payload); }
        });
        return event;
    }
}
