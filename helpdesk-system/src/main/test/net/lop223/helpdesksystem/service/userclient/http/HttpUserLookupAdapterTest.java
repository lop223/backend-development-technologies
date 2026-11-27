package net.lop223.helpdesksystem.service.userclient.http;

import net.lop223.helpdesksystem.service.userclient.UserReference;
import net.lop223.helpdesksystem.utils.exception.RemoteServiceUnavailableException;
import net.lop223.helpdesksystem.utils.exception.ResourceNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.support.RestClientAdapter;
import org.springframework.web.service.invoker.HttpServiceProxyFactory;

import java.net.SocketTimeoutException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class HttpUserLookupAdapterTest {

    private MockRestServiceServer mockServer;
    private HttpUserLookupAdapter adapter;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        mockServer = MockRestServiceServer.bindTo(builder).build();

        RestClient restClient = builder
                .baseUrl("http://localhost:8082")
                .defaultHeader("X-Internal-Token", "secret-token")
                .build();

        UserHttpExchangeClient client = HttpServiceProxyFactory
                .builderFor(RestClientAdapter.create(restClient))
                .build()
                .createClient(UserHttpExchangeClient.class);

        adapter = new HttpUserLookupAdapter(client);
    }

    @Test
    @DisplayName("getAll повертає список користувачів і передає X-Internal-Token")
    void getAll_ok_returnsUsers() {
        mockServer.expect(requestTo("http://localhost:8082/internal/users"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("X-Internal-Token", "secret-token"))
                .andRespond(withSuccess(
                        "[{\"id\":1,\"username\":\"admin\"},{\"id\":2,\"username\":\"agent1\"}]",
                        MediaType.APPLICATION_JSON
                ));

        List<UserReference> users = adapter.getAll();

        assertEquals(2, users.size());
        assertEquals(new UserReference(1L, "admin"), users.get(0));
        mockServer.verify();
    }

    @Test
    @DisplayName("getById повертає користувача при статусі 200")
    void getById_ok_returnsUser() {
        mockServer.expect(requestTo("http://localhost:8082/internal/users/5"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("X-Internal-Token", "secret-token"))
                .andRespond(withSuccess("{\"id\":5,\"username\":\"user1\"}", MediaType.APPLICATION_JSON));

        UserReference user = adapter.getById(5L);

        assertEquals(new UserReference(5L, "user1"), user);
        mockServer.verify();
    }

    @Test
    @DisplayName("getByUsername повертає користувача при статусі 200")
    void getByUsername_ok_returnsUser() {
        mockServer.expect(requestTo("http://localhost:8082/internal/users/by-username/agent1"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("X-Internal-Token", "secret-token"))
                .andRespond(withSuccess("{\"id\":2,\"username\":\"agent1\"}", MediaType.APPLICATION_JSON));

        UserReference user = adapter.getByUsername("agent1");

        assertEquals(new UserReference(2L, "agent1"), user);
        mockServer.verify();
    }

    @Test
    @DisplayName("HTTP 404 перетворюється на ResourceNotFoundException")
    void getById_notFound_throwsResourceNotFoundException() {
        mockServer.expect(requestTo("http://localhost:8082/internal/users/99"))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThrows(ResourceNotFoundException.class, () -> adapter.getById(99L));
        mockServer.verify();
    }

    @Test
    @DisplayName("HTTP 5xx перетворюється на RemoteServiceUnavailableException")
    void getById_serverError_throwsRemoteServiceUnavailableException() {
        mockServer.expect(requestTo("http://localhost:8082/internal/users/5"))
                .andRespond(withServerError());

        assertThrows(RemoteServiceUnavailableException.class, () -> adapter.getById(5L));
        mockServer.verify();
    }

    @Test
    @DisplayName("HTTP 401 перетворюється на RemoteServiceUnavailableException")
    void getByUsername_unauthorized_throwsRemoteServiceUnavailableException() {
        mockServer.expect(requestTo("http://localhost:8082/internal/users/by-username/admin"))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        assertThrows(RemoteServiceUnavailableException.class, () -> adapter.getByUsername("admin"));
        mockServer.verify();
    }

    @Test
    @DisplayName("Тайм-аут читання перетворюється на RemoteServiceUnavailableException")
    void getAll_timeout_throwsRemoteServiceUnavailableException() {
        mockServer.expect(requestTo("http://localhost:8082/internal/users"))
                .andRespond(request -> {
                    throw new SocketTimeoutException("Read timed out");
                });

        assertThrows(RemoteServiceUnavailableException.class, () -> adapter.getAll());
        mockServer.verify();
    }
}