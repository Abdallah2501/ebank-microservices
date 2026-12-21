package ma.emsi.ebank.gatewayservice;
import org.springframework.context.annotation.*;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.web.server.SecurityWebFilterChain;
@Configuration
public class GatewaySecurity {
    @Bean SecurityWebFilterChain security(ServerHttpSecurity http) {
        return http.csrf(c -> c.disable()).authorizeExchange(a -> a
            .pathMatchers(org.springframework.http.HttpMethod.OPTIONS,"/**").permitAll()
            .pathMatchers("/actuator/health").permitAll().anyExchange().authenticated())
            .oauth2ResourceServer(o -> o.jwt(j -> {})).build();
    }
}
