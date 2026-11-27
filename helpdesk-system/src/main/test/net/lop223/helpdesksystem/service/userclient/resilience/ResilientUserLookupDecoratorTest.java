package net.lop223.helpdesksystem.service.userclient.resilience;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.springboot3.circuitbreaker.autoconfigure.CircuitBreakerAutoConfiguration;
import io.github.resilience4j.springboot3.retry.autoconfigure.RetryAutoConfiguration;
import net.lop223.helpdesksystem.service.userclient.UserReference;
import net.lop223.helpdesksystem.service.userclient.port.UserByIdLookup;
import net.lop223.helpdesksystem.service.userclient.port.UserByUsernameLookup;
import net.lop223.helpdesksystem.service.userclient.port.UsersDirectoryLookup;
import net.lop223.helpdesksystem.utils.exception.RemoteServiceUnavailableException;
import net.lop223.helpdesksystem.utils.exception.ResourceNotFoundException;
import net.lop223.helpdesksystem.utils.exception.UserServiceCircuitOpenException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.aop.AopAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest(
        classes = ResilientUserLookupDecoratorTest.TestConfig.class,
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {
                "resilience4j.circuitbreaker.circuit-breaker-aspect-order=1",
                "resilience4j.circuitbreaker.instances.userService.sliding-window-type=COUNT_BASED",
                "resilience4j.circuitbreaker.instances.userService.sliding-window-size=4",
                "resilience4j.circuitbreaker.instances.userService.minimum-number-of-calls=2",
                "resilience4j.circuitbreaker.instances.userService.failure-rate-threshold=50",
                "resilience4j.circuitbreaker.instances.userService.wait-duration-in-open-state=200ms",
                "resilience4j.circuitbreaker.instances.userService.permitted-number-of-calls-in-half-open-state=2",
                "resilience4j.circuitbreaker.instances.userService.automatic-transition-from-open-to-half-open-enabled=true",
                "resilience4j.circuitbreaker.instances.userService.record-exceptions=net.lop223.helpdesksystem.utils.exception.RemoteServiceUnavailableException",
                "resilience4j.circuitbreaker.instances.userService.ignore-exceptions=net.lop223.helpdesksystem.utils.exception.ResourceNotFoundException",
                "resilience4j.retry.retry-aspect-order=2",
                "resilience4j.retry.instances.userService.max-attempts=3",
                "resilience4j.retry.instances.userService.wait-duration=10ms",
                "resilience4j.retry.instances.userService.retry-exceptions=net.lop223.helpdesksystem.utils.exception.RemoteServiceUnavailableException",
                "resilience4j.retry.instances.userService.ignore-exceptions=net.lop223.helpdesksystem.utils.exception.ResourceNotFoundException"
        }
)
@ImportAutoConfiguration({
        AopAutoConfiguration.class,
        CircuitBreakerAutoConfiguration.class,
        RetryAutoConfiguration.class
})
class ResilientUserLookupDecoratorTest {

    interface TestUserLookupPort extends UserByIdLookup, UserByUsernameLookup, UsersDirectoryLookup {
    }

    @Configuration
    @Import(ResilienceEventLoggingConfig.class)
    static class TestConfig {

        @Bean
        TestUserLookupPort delegatePort() {
            return mock(TestUserLookupPort.class);
        }

        @Bean
        ResilientUserLookupDecorator resilientUserLookupDecorator(TestUserLookupPort delegatePort) {
            return new ResilientUserLookupDecorator(delegatePort, delegatePort, delegatePort);
        }
    }

    @Autowired
    private ResilientUserLookupDecorator decorator;

    @Autowired
    private TestUserLookupPort delegate;

    @Autowired
    private CircuitBreakerRegistry circuitBreakerRegistry;

    @BeforeEach
    void setUp() {
        reset(delegate);
        circuitBreakerRegistry.circuitBreaker("userService").reset();
    }

    @Test
    @DisplayName("Retry повторює виклик при тимчасовій помилці та повертає результат після успіху")
    void retry_transientFailuresThenSuccess_retriesAndReturnsUser() {
        when(delegate.getById(1L))
                .thenThrow(new RemoteServiceUnavailableException("Connection refused"))
                .thenThrow(new RemoteServiceUnavailableException("Timeout"))
                .thenReturn(new UserReference(1L, "admin"));

        UserReference result = decorator.getById(1L);

        assertEquals(new UserReference(1L, "admin"), result);
        verify(delegate, times(3)).getById(1L);
        assertEquals(
                CircuitBreaker.State.CLOSED,
                circuitBreakerRegistry.circuitBreaker("userService").getState()
        );
    }

    @Test
    @DisplayName("ResourceNotFoundException (404) не викликає Retry і не вважається збоєм CircuitBreaker")
    void notFound_isIgnoredByRetryAndCircuitBreaker() {
        when(delegate.getByUsername("ghost"))
                .thenThrow(new ResourceNotFoundException("User not found: ghost"));

        for (int i = 0; i < 4; i++) {
            assertThrows(ResourceNotFoundException.class, () -> decorator.getByUsername("ghost"));
        }

        verify(delegate, times(4)).getByUsername("ghost");
        assertEquals(
                CircuitBreaker.State.CLOSED,
                circuitBreakerRegistry.circuitBreaker("userService").getState()
        );
    }

    @Test
    @DisplayName("CircuitBreaker розмикається після порогу збоїв, відхиляє виклики власним винятком і відновлюється через HALF_OPEN")
    void circuitBreaker_opensRejectsAndRecoversViaHalfOpen() throws InterruptedException {
        when(delegate.getAll())
                .thenThrow(new RemoteServiceUnavailableException("Service B is down"));

        // 2 невдалі бізнес-виклики * 3 спроби Retry = 6 звернень до делегата
        assertThrows(RemoteServiceUnavailableException.class, () -> decorator.getAll());
        assertThrows(RemoteServiceUnavailableException.class, () -> decorator.getAll());

        CircuitBreaker cb = circuitBreakerRegistry.circuitBreaker("userService");
        assertEquals(CircuitBreaker.State.OPEN, cb.getState());
        verify(delegate, times(6)).getAll();

        // Поки вимикач OPEN, делегат не викликається взагалі, а fallback кидає UserServiceCircuitOpenException
        UserServiceCircuitOpenException openEx = assertThrows(
                UserServiceCircuitOpenException.class,
                () -> decorator.getAll()
        );
        assertTrue(openEx.getMessage().contains("OPEN"));
        verify(delegate, times(6)).getAll();

        // Чекаємо завершення wait-duration-in-open-state (200ms) та відновлюємо роботу сервісу
        Thread.sleep(300);
        reset(delegate);
        when(delegate.getAll()).thenReturn(List.of(new UserReference(1L, "admin")));

        // 2 пробні виклики у стані HALF_OPEN мають повернути вимикач у CLOSED
        assertEquals(1, decorator.getAll().size());
        assertEquals(1, decorator.getAll().size());
        assertEquals(CircuitBreaker.State.CLOSED, cb.getState());
    }
}