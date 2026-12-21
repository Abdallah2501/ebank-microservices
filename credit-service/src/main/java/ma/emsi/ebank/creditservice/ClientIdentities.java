package ma.emsi.ebank.creditservice;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ClientIdentities extends JpaRepository<ClientIdentity,String> {}
