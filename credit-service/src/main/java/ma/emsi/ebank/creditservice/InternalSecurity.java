package ma.emsi.ebank.creditservice;
import org.springframework.context.annotation.*;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
@Configuration
public class InternalSecurity {
    @Bean @Order(1) SecurityFilterChain internal(HttpSecurity http) throws Exception {
        return http.securityMatcher("/internal/telegram/**")
            .csrf(c -> c.disable()).authorizeHttpRequests(a -> a.anyRequest().permitAll()).build();
    }
}
