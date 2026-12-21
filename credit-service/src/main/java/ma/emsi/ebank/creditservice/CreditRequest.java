package ma.emsi.ebank.creditservice;

import jakarta.persistence.*;
import java.time.Instant;
@Entity
public class CreditRequest {
    @Id public String reference;
    public String customerSubject;
    @Transient public String customerName;
    @Transient public String customerId;
    public long amount;
    public int months;
    public String channel, status, reason, decidedBy;
    public Instant submittedAt, decidedAt;
    @Version public long version;
}
