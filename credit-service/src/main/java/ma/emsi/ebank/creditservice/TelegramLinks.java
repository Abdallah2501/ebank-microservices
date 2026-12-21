package ma.emsi.ebank.creditservice;

import org.springframework.data.jpa.repository.JpaRepository;
public interface TelegramLinks extends JpaRepository<TelegramLink,String> {}
