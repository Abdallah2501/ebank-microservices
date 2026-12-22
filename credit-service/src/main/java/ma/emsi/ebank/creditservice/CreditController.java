package ma.emsi.ebank.creditservice;

import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.Authentication;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import java.time.*;
import java.util.*;
@RestController @RequestMapping("/api/credits")
public class CreditController {
    private final CreditService service;
    private final CreditRepository repo;
    private final TokenStore tokens;
    private final IdentityDirectory identities;
    public CreditController(CreditService s, CreditRepository r, TokenStore t, IdentityDirectory i) {
        service=s; repo=r; tokens=t; identities=i;
    }
    private CreditRequest withName(CreditRequest r) {
        r.customerName=identities.name(r.customerSubject);
        r.customerId=identities.customerId(r.customerSubject);
        return r;
    }
    public record Deposit(long amount, int months) {}
    public record Decision(String status, String reason) {}
    @PostMapping @PreAuthorize("hasRole('client')")
    public CreditRequest create(@AuthenticationPrincipal Jwt jwt, @RequestBody Deposit d) {
        identities.remember(jwt);
        return withName(service.create(jwt.getSubject(),d.amount(),d.months(),"Angular"));
    }
    @GetMapping("/mine") @PreAuthorize("hasRole('client')")
    public List<CreditRequest> mine(@AuthenticationPrincipal Jwt jwt) {
        identities.remember(jwt);
        return repo.findByCustomerSubject(jwt.getSubject()).stream().map(this::withName).toList();
    }
    @GetMapping("/{ref}") @PreAuthorize("hasAnyRole('client','conseiller')")
    public CreditRequest get(@AuthenticationPrincipal Jwt jwt, @PathVariable String ref, Authentication auth) {
        CreditRequest r=repo.findById(ref).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (!auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_conseiller"))
                && !r.customerSubject.equals(jwt.getSubject())) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        return withName(r);
    }
    @GetMapping @PreAuthorize("hasRole('conseiller')")
    public List<CreditRequest> all() { return repo.findAll().stream().map(this::withName).toList(); }
    @PatchMapping("/{ref}") @PreAuthorize("hasRole('conseiller')")
    public CreditRequest decide(@PathVariable String ref, @RequestBody Decision d, @AuthenticationPrincipal Jwt jwt) {
        return withName(service.decide(ref,d.status(),d.reason(),jwt.getSubject()));
    }
    @GetMapping("/dashboard") @PreAuthorize("hasRole('conseiller')")
    public Map<String,Object> dashboard(@RequestParam(required=false) LocalDate from, @RequestParam(required=false) LocalDate to) {
        if (from != null && to != null && from.isAfter(to)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        var rows=repo.findAll().stream().filter(r -> {
            LocalDate date=r.submittedAt.atZone(ZoneOffset.UTC).toLocalDate();
            return (from == null || !date.isBefore(from)) && (to == null || !date.isAfter(to));
        }).toList();
        double avg=rows.stream().filter(r -> r.decidedAt != null)
            .mapToDouble(r -> Duration.between(r.submittedAt,r.decidedAt).toSeconds()).average().orElse(0);
        return Map.of("pending",rows.stream().filter(r -> "En attente".equals(r.status)).count(),
            "accepted",rows.stream().filter(r -> "Acceptée".equals(r.status)).count(),
            "refused",rows.stream().filter(r -> "Refusée".equals(r.status)).count(),"averageSeconds",avg);
    }
    @PostMapping("/telegram-link") @PreAuthorize("hasRole('client')")
    public Map<String,String> link(@AuthenticationPrincipal Jwt jwt) {
        identities.remember(jwt);
        return Map.of("code",tokens.issue(jwt.getSubject(),"link",0,0));
    }
    @PostMapping("/telegram-advisor-link") @PreAuthorize("hasRole('conseiller')")
    public Map<String,String> advisorLink(@AuthenticationPrincipal Jwt jwt) {
        return Map.of("code",tokens.issue(jwt.getSubject(),"advisor-link",0,0));
    }
}
