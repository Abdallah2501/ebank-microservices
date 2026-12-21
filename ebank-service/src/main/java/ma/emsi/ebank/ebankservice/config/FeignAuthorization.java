package ma.emsi.ebank.ebankservice.config;
import feign.RequestInterceptor;
import org.springframework.context.annotation.*;
import org.springframework.web.context.request.*;
@Configuration
public class FeignAuthorization {
    @Bean RequestInterceptor forwardAuthorization() {
        return template -> {
            if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes request) {
                String authorization=request.getRequest().getHeader("Authorization");
                if (authorization != null) template.header("Authorization",authorization);
            }
        };
    }
}
