package ma.emsi.ebank.creditservice;

import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;

@Service
public class IdentityDirectory {
    private final ClientIdentities identities;
    public IdentityDirectory(ClientIdentities identities) { this.identities=identities; }
    public void remember(Jwt jwt) {
        String customerId=jwt.getClaimAsString("customer_id");
        String name=customerId == null ? jwt.getClaimAsString("name") : jwt.getClaimAsString("given_name");
        if (name == null || name.isBlank()) name=jwt.getClaimAsString("preferred_username");
        if (name == null || name.isBlank()) name=jwt.getSubject();
        ClientIdentity identity=new ClientIdentity(jwt.getSubject(),name);
        identity.customerId=customerId;
        identities.save(identity);
    }
    public String name(String subject) {
        return identities.findById(subject).map(i -> i.displayName).orElse("Client inconnu");
    }
    public String customerId(String subject) {
        return identities.findById(subject).map(i -> i.customerId).orElse(null);
    }
}
