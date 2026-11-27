package net.lop223.helpdesksystem.utils.idempotency;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.lop223.helpdesksystem.entity.IdempotencyRecord;
import net.lop223.helpdesksystem.service.IdempotencyService;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

@Slf4j
@Component
@RequiredArgsConstructor
public class IdempotencyFilter extends OncePerRequestFilter {

    public static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";
    public static final String REPLAY_HEADER = "X-Idempotent-Replay";
    private static final String TARGET_PATH = "/api/tickets";
    private static final int MAX_KEY_LENGTH = 255;

    private final IdempotencyService idempotencyService;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (!HttpMethod.POST.matches(request.getMethod())) {
            return true;
        }
        String path = request.getServletPath();
        return !TARGET_PATH.equals(path);
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String rawKey = request.getHeader(IDEMPOTENCY_KEY_HEADER);
        if (rawKey == null || rawKey.isBlank()) {
            filterChain.doFilter(request, response);
            return;
        }

        String idempotencyKey = rawKey.trim();
        if (idempotencyKey.length() > MAX_KEY_LENGTH) {
            response.sendError(
                    HttpStatus.BAD_REQUEST.value(),
                    "Idempotency-Key header must not exceed 255 characters"
            );
            return;
        }

        String username = resolveUsername();
        if (username == null || username.isBlank()) {
            filterChain.doFilter(request, response);
            return;
        }

        Optional<IdempotencyRecord> existing = idempotencyService.findExisting(username, idempotencyKey);
        if (existing.isPresent()) {
            writeCachedResponse(response, existing.get());
            log.info("Returned cached idempotent response for user='{}', key='{}', status={}",
                    username, idempotencyKey, existing.get().getHttpStatus());
            return;
        }

        ContentCachingResponseWrapper responseWrapper = new ContentCachingResponseWrapper(response);
        try {
            filterChain.doFilter(request, responseWrapper);
            int status = responseWrapper.getStatus();
            String body = new String(responseWrapper.getContentAsByteArray(), StandardCharsets.UTF_8);
            String contentType = responseWrapper.getContentType() != null
                    ? responseWrapper.getContentType()
                    : MediaType.APPLICATION_JSON_VALUE;

            idempotencyService.saveIfEligible(username, idempotencyKey, status, contentType, body);
        } finally {
            responseWrapper.copyBodyToResponse();
        }
    }

    private void writeCachedResponse(HttpServletResponse response, IdempotencyRecord cached) throws IOException {
        response.setStatus(cached.getHttpStatus());
        response.setContentType(cached.getContentType());
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setHeader(REPLAY_HEADER, "true");
        response.getWriter().write(cached.getResponseBody());
    }

    private String resolveUsername() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return null;
        }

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