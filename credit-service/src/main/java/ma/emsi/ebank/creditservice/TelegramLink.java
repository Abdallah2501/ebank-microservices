package ma.emsi.ebank.creditservice;

import jakarta.persistence.*;
@Entity
public class TelegramLink {
    @Id public String chatId;
    @Column(nullable=false) public String subject;
    public TelegramLink() {}
    public TelegramLink(String chatId, String subject) { this.chatId=chatId; this.subject=subject; }
}
