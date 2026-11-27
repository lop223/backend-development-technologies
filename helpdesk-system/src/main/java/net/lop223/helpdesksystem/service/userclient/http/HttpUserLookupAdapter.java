package net.lop223.helpdesksystem.service.userclient.http;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.lop223.helpdesksystem.service.userclient.UserReference;
import net.lop223.helpdesksystem.service.userclient.port.UserByIdLookup;
import net.lop223.helpdesksystem.service.userclient.port.UserByUsernameLookup;
import net.lop223.helpdesksystem.service.userclient.port.UsersDirectoryLookup;
import net.lop223.helpdesksystem.utils.exception.RemoteServiceUnavailableException;
import net.lop223.helpdesksystem.utils.exception.ResourceNotFoundException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.util.List;
import java.util.function.Supplier;

@Slf4j
@RequiredArgsConstructor
public class HttpUserLookupAdapter implements UserByIdLookup, UserByUsernameLookup, UsersDirectoryLookup {

    private final UserHttpExchangeClient client;

    @Override
    public List<UserReference> getAll() {
        List<UserReference> users = execute("getAll", client::getAll);
        return users != null ? users : List.of();
    }

    @Override
    public UserReference getById(Long id) {
        UserReference user = execute("getById(" + id + ")", () -> client.getById(id));
        if (user == null) {
            throw new ResourceNotFoundException("User not found: " + id);
        }
        return user;
    }

    @Override
    public UserReference getByUsername(String username) {
        UserReference user = execute("getByUsername(" + username + ")", () -> client.getByUsername(username));
        if (user == null) {
            throw new ResourceNotFoundException("User not found: " + username);
        }
        return user;
    }

    private <T> T execute(String operation, Supplier<T> call) {
        try {
            return call.get();
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 404) {
                throw new ResourceNotFoundException("User not found during HTTP " + operation, ex);
            }
            log.warn("HTTP error from user-service during {}: status={}", operation, ex.getStatusCode(), ex);
            throw new RemoteServiceUnavailableException(
                    "User service returned error status " + ex.getStatusCode().value() + " during " + operation,
                    ex
            );
        } catch (RestClientException ex) {
            log.warn("HTTP transport failure calling user-service during {}", operation, ex);
            throw new RemoteServiceUnavailableException(
                    "User service is unavailable via HTTP during " + operation,
                    ex
            );
        }
    }
}