package ma.emsi.ebank.creditservice;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import java.time.*;
import java.util.*;
@Service
public class CreditService {
    private final CreditRepository repo;
    public CreditService(CreditRepository repo) { this.repo=repo; }
    public static void validate(long amount, int months) {
        if (amount <= 0 || amount > 100000000 || months < 1 || months > 360)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Montant ou durée invalide");
    }
    @Transactional public CreditRequest create(String subject, long amount, int months, String channel) {
        validate(amount, months);
        CreditRequest r=new CreditRequest();
        r.reference="CR-"+UUID.randomUUID(); r.customerSubject=subject; r.amount=amount; r.months=months;
        r.channel=channel; r.status="En attente"; r.submittedAt=Instant.now();
        return repo.save(r);
    }
    @Transactional public CreditRequest decide(String ref, String status, String reason, String advisor) {
        if (!Set.of("Acceptée","Refusée").contains(status) || reason == null || reason.isBlank())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Décision et motif requis");
        CreditRequest r=repo.findById(ref).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (!"En attente".equals(r.status)) throw new ResponseStatusException(HttpStatus.CONFLICT, "Demande déjà traitée");
        r.status=status; r.reason=reason; r.decidedBy=advisor; r.decidedAt=Instant.now();
        return repo.save(r);
    }
}
