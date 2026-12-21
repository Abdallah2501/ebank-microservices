package ma.emsi.ebank.creditservice;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
public interface CreditRepository extends JpaRepository<CreditRequest,String> {
    List<CreditRequest> findByCustomerSubject(String subject);
}
