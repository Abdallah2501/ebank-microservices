package ma.emsi.ebank.creditservice;

import jakarta.persistence.*;

@Entity
public class ClientIdentity {
    @Id public String subject;
    public String displayName;
    public String customerId;
    public ClientIdentity() {}
    public ClientIdentity(String subject, String displayName) {
        this.subject=subject;
        this.displayName=displayName;
    }
}
