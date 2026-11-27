package net.lop223.helpdesksystem.service.userclient.resilience;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.RequiredArgsConstructor;
import net.lop223.helpdesksystem.service.userclient.UserReference;
import net.lop223.helpdesksystem.service.userclient.port.UserByIdLookup;
import net.lop223.helpdesksystem.service.userclient.port.UserByUsernameLookup;
import net.lop223.helpdesksystem.service.userclient.port.UsersDirectoryLookup;
import net.lop223.helpdesksystem.utils.exception.UserServiceCircuitOpenException;

import java.util.List;

@RequiredArgsConstructor
public class ResilientUserLookupDecorator
        implements UserByIdLookup, UserByUsernameLookup, UsersDirectoryLookup {

    private static final String CIRCUIT_BREAKER_NAME = "userService";
    private static final String RETRY_NAME = "userService";

    private final UserByIdLookup userByIdLookup;
    private final UserByUsernameLookup userByUsernameLookup;
    private final UsersDirectoryLookup usersDirectoryLookup;

    @Override
    @CircuitBreaker(name = CIRCUIT_BREAKER_NAME, fallbackMethod = "getAllFallback")
    @Retry(name = RETRY_NAME)
    public List<UserReference> getAll() {
        return usersDirectoryLookup.getAll();
    }

    @Override
    @CircuitBreaker(name = CIRCUIT_BREAKER_NAME, fallbackMethod = "getByIdFallback")
    @Retry(name = RETRY_NAME)
    public UserReference getById(Long id) {
        return userByIdLookup.getById(id);
    }

    @Override
    @CircuitBreaker(name = CIRCUIT_BREAKER_NAME, fallbackMethod = "getByUsernameFallback")
    @Retry(name = RETRY_NAME)
    public UserReference getByUsername(String username) {
        return userByUsernameLookup.getByUsername(username);
    }

    @SuppressWarnings("unused")
    private List<UserReference> getAllFallback(CallNotPermittedException ex) {
        throw circuitOpenException(ex);
    }

    @SuppressWarnings("unused")
    private List<UserReference> getAllFallback(RuntimeException ex) {
        throw ex;
    }

    @SuppressWarnings("unused")
    private UserReference getByIdFallback(Long id, CallNotPermittedException ex) {
        throw circuitOpenException(ex);
    }

    @SuppressWarnings("unused")
    private UserReference getByIdFallback(Long id, RuntimeException ex) {
        throw ex;
    }

    @SuppressWarnings("unused")
    private UserReference getByUsernameFallback(String username, CallNotPermittedException ex) {
        throw circuitOpenException(ex);
    }

    @SuppressWarnings("unused")
    private UserReference getByUsernameFallback(String username, RuntimeException ex) {
        throw ex;
    }

    private UserServiceCircuitOpenException circuitOpenException(CallNotPermittedException ex) {
        return new UserServiceCircuitOpenException(
                "User service circuit breaker is OPEN; call rejected without contacting user-service",
                ex
        );
    }
}