package net.lop223.userservice.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.AuditorAware;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.Optional;

public class SpringSecurityAuditorAware implements AuditorAware<String> {

    public static final String SYSTEM_AUDITOR = "SYSTEM";
    private static final Logger log = LoggerFactory.getLogger(SpringSecurityAuditorAware.class);

    @Override
    public Optional<String> getCurrentAuditor() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            log.debug("No authenticated user in SecurityContext; using fallback auditor '{}'", SYSTEM_AUDITOR);
            return Optional.of(SYSTEM_AUDITOR);
        }

        Object principal = authentication.getPrincipal();
        String username = null;
        if (principal instanceof Jwt jwt) {
            username = jwt.getClaimAsString("preferred_username");
        }
        if (username == null || username.isBlank()) {
            username = authentication.getName();
        }
        if (username == null || username.isBlank() || "anonymousUser".equals(username)) {
            return Optional.of(SYSTEM_AUDITOR);
        }
        return Optional.of(username);
    }
}