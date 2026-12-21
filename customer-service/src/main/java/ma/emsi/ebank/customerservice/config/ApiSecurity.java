package ma.emsi.ebank.customerservice.config;
import org.springframework.context.annotation.*;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import java.util.*;
@Configuration
public class ApiSecurity {
    @Bean SecurityFilterChain security(HttpSecurity http) throws Exception {
        JwtAuthenticationConverter converter=new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(jwt -> {
            List<GrantedAuthority> roles=new ArrayList<>();
            if (jwt.getClaims().get("realm_access") instanceof Map<?,?> access &&
                    access.get("roles") instanceof Collection<?> values)
                for (Object role : values) roles.add(new SimpleGrantedAuthority("ROLE_"+role));
            return roles;
        });
        http.csrf(c -> c.disable()).authorizeHttpRequests(a -> a
            .requestMatchers("/actuator/health", "/mcp", "/mcp/**").permitAll()
            .anyRequest().hasRole("conseiller"))
            .oauth2ResourceServer(o -> o.jwt(j -> j.jwtAuthenticationConverter(converter)));
        return http.build();
    }
}
