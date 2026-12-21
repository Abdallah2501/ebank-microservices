package ma.emsi.ebank.creditservice;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import java.util.*;
@Configuration
@org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity
public class SecurityConfig {
    @Bean @org.springframework.core.annotation.Order(2) SecurityFilterChain security(HttpSecurity http) throws Exception {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(jwt -> {
            Object access = jwt.getClaims().get("realm_access");
            List<org.springframework.security.core.GrantedAuthority> roles = new ArrayList<>();
            if (access instanceof Map<?,?> m && m.get("roles") instanceof Collection<?> rs)
                for (Object role : rs) roles.add(new SimpleGrantedAuthority("ROLE_" + role));
            return roles;
        });
        http.csrf(c -> c.disable()).authorizeHttpRequests(a -> a
            .requestMatchers("/actuator/health", "/error").permitAll()
            .requestMatchers("/mcp", "/mcp/**", "/internal/**").permitAll()
            .anyRequest().authenticated())
            .oauth2ResourceServer(o -> o.jwt(j -> j.jwtAuthenticationConverter(converter)));
        return http.build();
    }
}
