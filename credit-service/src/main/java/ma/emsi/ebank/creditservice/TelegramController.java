package ma.emsi.ebank.creditservice;

import org.springframework.web.bind.annotation.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import java.util.*;
@RestController @RequestMapping("/internal/telegram")
public class TelegramController {
    private final TokenStore tokens;
    private final TelegramLinks links;
    private final TelegramAdvisorLinks advisors;
    @Value("$"+"{TELEGRAM_SERVICE_SECRET:}") private String secret;
    public TelegramController(TokenStore t, TelegramLinks l, TelegramAdvisorLinks a) { tokens=t; links=l; advisors=a; }
    private void check(String supplied) {
        if (secret.isBlank() || !MessageDigest.isEqual(secret.getBytes(StandardCharsets.UTF_8),
                supplied.getBytes(StandardCharsets.UTF_8))) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }
    public record Input(String chatId, String code, Long amount, Integer months) {}
    @PostMapping("/link") public void link(@RequestHeader("X-Service-Secret") String key, @RequestBody Input i) {
        check(key); var e=tokens.consume(i.code(),"link");
        links.save(new TelegramLink(i.chatId(),e.subject()));
    }
    @PostMapping("/advisor-link") public void advisorLink(@RequestHeader("X-Service-Secret") String key, @RequestBody Input i) {
        check(key); var e=tokens.consume(i.code(),"advisor-link");
        advisors.save(new TelegramAdvisorLink(i.chatId(),e.subject()));
    }
    @PostMapping("/advisor-check") public Map<String,Boolean> advisorCheck(@RequestHeader("X-Service-Secret") String key, @RequestBody Input i) {
        check(key); return Map.of("authorized",advisors.findById(i.chatId())
            .map(a -> a.expiresAt != null && a.expiresAt.isAfter(java.time.Instant.now())).orElse(false));
    }
    @PostMapping("/advisor-unlink") public void advisorUnlink(@RequestHeader("X-Service-Secret") String key, @RequestBody Input i) {
        check(key); advisors.deleteById(i.chatId());
    }
    private String subject(String chat) {
        return links.findById(chat).orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN,
            "Associez d'abord Telegram depuis Angular")).subject;
    }
    @PostMapping("/permit") public Map<String,String> permit(@RequestHeader("X-Service-Secret") String key, @RequestBody Input i) {
        check(key);
        if (i.amount() == null || i.months() == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        CreditService.validate(i.amount(),i.months());
        return Map.of("token",tokens.issue(subject(i.chatId()),"submit",i.amount(),i.months()));
    }
    @PostMapping("/status-permit") public Map<String,String> status(@RequestHeader("X-Service-Secret") String key, @RequestBody Input i) {
        check(key); return Map.of("token",tokens.issue(subject(i.chatId()),"status",0,0));
    }
}
