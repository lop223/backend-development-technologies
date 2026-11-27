package net.lop223.helpdesksystem.config;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SpringSecurityAuditorAwareTest {

    private final SpringSecurityAuditorAware auditorAware = new SpringSecurityAuditorAware();

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Повертає preferred_username із JWT-токена")
    void getCurrentAuditor_jwt_returnsPreferredUsername() {
        Jwt jwt = Jwt.withTokenValue("token")
                .header("alg", "none")
                .claim("sub", "user-sub-1")
                .claim("preferred_username", "admin")
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of()));

        assertEquals(Optional.of("admin"), auditorAware.getCurrentAuditor());
    }

    @Test
    @DisplayName("Повертає preferred_username з OIDC-користувача")
    void getCurrentAuditor_oidcUser_returnsPreferredUsername() {
        OidcIdToken idToken = OidcIdToken.withTokenValue("id-token")
                .claim("sub", "oidc-sub-1")
                .claim("preferred_username", "agent1")
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();
        OidcUser oidcUser = new DefaultOidcUser(
                List.of(new SimpleGrantedAuthority("ROLE_AGENT")),
                idToken
        );
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(oidcUser, null, oidcUser.getAuthorities())
        );

        assertEquals(Optional.of("agent1"), auditorAware.getCurrentAuditor());
    }

    @Test
    @DisplayName("Повертає fallback 'SYSTEM', коли автентифікація відсутня")
    void getCurrentAuditor_noAuthentication_returnsSystem() {
        SecurityContextHolder.clearContext();

        assertEquals(Optional.of("SYSTEM"), auditorAware.getCurrentAuditor());
    }

    @Test
    @DisplayName("Повертає fallback 'SYSTEM' для AnonymousAuthenticationToken")
    void getCurrentAuditor_anonymousAuthentication_returnsSystem() {
        SecurityContextHolder.getContext().setAuthentication(
                new AnonymousAuthenticationToken(
                        "key",
                        "anonymousUser",
                        List.of(new SimpleGrantedAuthority("ROLE_ANONYMOUS"))
                )
        );

        assertEquals(Optional.of("SYSTEM"), auditorAware.getCurrentAuditor());
    }

    @Test
    @DisplayName("Повертає технічну identity 'batch-import', встановлену пакетним процесом")
    void getCurrentAuditor_batchAuthentication_returnsBatchIdentity() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        "batch-import",
                        null,
                        List.of(new SimpleGrantedAuthority("ROLE_BATCH_IMPORT"))
                )
        );

        assertEquals(Optional.of("batch-import"), auditorAware.getCurrentAuditor());
    }
}