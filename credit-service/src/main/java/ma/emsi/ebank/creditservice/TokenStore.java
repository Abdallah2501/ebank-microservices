package ma.emsi.ebank.creditservice;

import org.springframework.stereotype.Service;
import java.time.Instant;
import java.security.SecureRandom;
import java.util.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
@Service
public class TokenStore {
    public record Entry(String subject, String purpose, long amount, int months, Instant expires) {}
    private final Map<String,Entry> tokens=new HashMap<>();
    private final SecureRandom random=new SecureRandom();
    public synchronized String issue(String subject, String purpose, long amount, int months) {
        tokens.values().removeIf(e -> e.expires().isBefore(Instant.now()));
        byte[] bytes=new byte[32]; random.nextBytes(bytes);
        String token=Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        tokens.put(token,new Entry(subject,purpose,amount,months,Instant.now().plusSeconds(300)));
        return token;
    }
    public synchronized Entry consume(String token, String purpose) {
        Entry e=tokens.remove(token);
        if (e == null || e.expires().isBefore(Instant.now()) || !e.purpose().equals(purpose))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Code invalide ou expiré");
        return e;
    }
}
