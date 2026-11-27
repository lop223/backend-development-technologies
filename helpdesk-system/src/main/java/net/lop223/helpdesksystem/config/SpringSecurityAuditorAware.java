package net.lop223.helpdesksystem.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.AuditorAware;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.Optional;

@Slf4j
public class SpringSecurityAuditorAware implements AuditorAware<String> {

    public static final String SYSTEM_AUDITOR = "SYSTEM";

    @Override
    public Optional<String> getCurrentAuditor() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            log.debug("No authenticated user in SecurityContext; using fallback auditor '{}'", SYSTEM_AUDITOR);
            return Optional.of(SYSTEM_AUDITOR);
        }

        String username = extractUsername(authentication);
        if (username == null || username.isBlank() || "anonymousUser".equals(username)) {
            log.debug("Blank or anonymous principal in SecurityContext; using fallback auditor '{}'", SYSTEM_AUDITOR);
            return Optional.of(SYSTEM_AUDITOR);
        }

        return Optional.of(username);
    }

    private String extractUsername(Authentication authentication) {
        Object principal = authentication.getPrincipal();
        if (principal instanceof Jwt jwt) {
            String preferred = jwt.getClaimAsString("preferred_username");
            if (preferred != null && !preferred.isBlank()) {
                return preferred;
            }
        } else if (principal instanceof OidcUser oidcUser) {
            String preferred = oidcUser.getPreferredUsername();
            if (preferred != null && !preferred.isBlank()) {
                return preferred;
            }
        }
        return authentication.getName();
    }
}