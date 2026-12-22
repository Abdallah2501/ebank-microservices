package ma.emsi.ebank.creditservice;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import java.time.Instant;

@Entity
public class TelegramAdvisorLink {
    @Id public String chatId;
    public String subject;
    public Instant expiresAt;
    public TelegramAdvisorLink() {}
    public TelegramAdvisorLink(String chatId, String subject) {
        this.chatId=chatId; this.subject=subject; this.expiresAt=Instant.now().plusSeconds(3600);
    }
}
