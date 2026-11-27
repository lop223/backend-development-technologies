package net.lop223.helpdesksystem.utils.idempotency;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletResponse;
import net.lop223.helpdesksystem.entity.IdempotencyRecord;
import net.lop223.helpdesksystem.service.IdempotencyService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class IdempotencyFilterTest {

    @Mock
    private IdempotencyService idempotencyService;

    @Mock
    private FilterChain filterChain;

    @InjectMocks
    private IdempotencyFilter filter;

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void authenticateAs(String username) {
        Jwt jwt = Jwt.withTokenValue("token")
                .header("alg", "none")
                .claim("sub", "sub-" + username)
                .claim("preferred_username", username)
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();
        SecurityContextHolder.getContext().setAuthentication(
                new JwtAuthenticationToken(jwt, List.of())
        );
    }

    private MockHttpServletRequest postTicketsRequest(String key) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/tickets");
        request.setServletPath("/api/tickets");
        if (key != null) {
            request.addHeader(IdempotencyFilter.IDEMPOTENCY_KEY_HEADER, key);
        }
        return request;
    }

    @Test
    @DisplayName("Запит без Idempotency-Key проходить у звичному режимі")
    void requestWithoutHeader_passesThroughWithoutSaving() throws Exception {
        authenticateAs("user1");
        MockHttpServletRequest request = postTicketsRequest(null);
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, filterChain);

        verify(filterChain, times(1)).doFilter(request, response);
        verifyNoInteractions(idempotencyService);
    }

    @Test
    @DisplayName("Перший POST із Idempotency-Key виконується та зберігає відповідь")
    void firstRequestWithKey_executesAndSavesResponse() throws Exception {
        authenticateAs("user1");
        MockHttpServletRequest request = postTicketsRequest("req-100");
        MockHttpServletResponse response = new MockHttpServletResponse();

        when(idempotencyService.findExisting("user1", "req-100")).thenReturn(Optional.empty());
        doAnswer(invocation -> {
            HttpServletResponse wrapped = invocation.getArgument(1);
            wrapped.setStatus(201);
            wrapped.setContentType("application/json");
            wrapped.getWriter().write("{\"id\":100}");
            return null;
        }).when(filterChain).doFilter(any(), any());

        filter.doFilter(request, response, filterChain);

        assertEquals(201, response.getStatus());
        assertEquals("{\"id\":100}", response.getContentAsString());
        verify(idempotencyService).saveIfEligible(
                eq("user1"),
                eq("req-100"),
                eq(201),
                contains("application/json"),
                eq("{\"id\":100}")
        );
    }

    @Test
    @DisplayName("Повторний POST того самого користувача з тим самим ключем повертає збережену відповідь без створення об'єкта")
    void duplicateRequestSameUser_returnsCachedResponseWithoutInvokingChain() throws Exception {
        authenticateAs("user1");
        MockHttpServletRequest request = postTicketsRequest("req-100");
        MockHttpServletResponse response = new MockHttpServletResponse();

        IdempotencyRecord cached = IdempotencyRecord.builder()
                .username("user1")
                .idempotencyKey("req-100")
                .httpStatus(201)
                .contentType("application/json")
                .responseBody("{\"id\":100}")
                .build();
        when(idempotencyService.findExisting("user1", "req-100")).thenReturn(Optional.of(cached));

        filter.doFilter(request, response, filterChain);

        verifyNoInteractions(filterChain);
        verify(idempotencyService, never()).saveIfEligible(any(), any(), anyInt(), any(), any());
        assertEquals(201, response.getStatus());
        assertEquals("{\"id\":100}", response.getContentAsString());
        assertEquals("true", response.getHeader(IdempotencyFilter.REPLAY_HEADER));
    }

    @Test
    @DisplayName("Однаковий ключ від іншого користувача обробляється як окремий запит")
    void sameKeyDifferentUser_executesAsSeparateRequest() throws Exception {
        authenticateAs("user2");
        MockHttpServletRequest request = postTicketsRequest("req-100");
        MockHttpServletResponse response = new MockHttpServletResponse();

        when(idempotencyService.findExisting("user2", "req-100")).thenReturn(Optional.empty());
        doAnswer(invocation -> {
            HttpServletResponse wrapped = invocation.getArgument(1);
            wrapped.setStatus(201);
            wrapped.setContentType("application/json");
            wrapped.getWriter().write("{\"id\":200}");
            return null;
        }).when(filterChain).doFilter(any(), any());

        filter.doFilter(request, response, filterChain);

        verify(filterChain, times(1)).doFilter(any(), any());
        verify(idempotencyService).saveIfEligible(
                eq("user2"),
                eq("req-100"),
                eq(201),
                contains("application/json"),
                eq("{\"id\":200}")
        );
    }

    @Test
    @DisplayName("GET або інший URI ігноруються фільтром")
    void nonTargetRequest_bypassesFilter() throws Exception {
        MockHttpServletRequest getRequest = new MockHttpServletRequest("GET", "/api/tickets");
        getRequest.setServletPath("/api/tickets");
        getRequest.addHeader(IdempotencyFilter.IDEMPOTENCY_KEY_HEADER, "req-1");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(getRequest, response, filterChain);

        verify(filterChain).doFilter(getRequest, response);
        verifyNoInteractions(idempotencyService);
    }
}