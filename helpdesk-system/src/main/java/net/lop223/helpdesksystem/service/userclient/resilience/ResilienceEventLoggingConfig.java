package net.lop223.helpdesksystem.service.userclient.resilience;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryRegistry;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Configuration;

@Slf4j
@Configuration
@RequiredArgsConstructor
public class ResilienceEventLoggingConfig {

    private final CircuitBreakerRegistry circuitBreakerRegistry;
    private final RetryRegistry retryRegistry;

    @PostConstruct
    public void registerEventListeners() {
        circuitBreakerRegistry.getAllCircuitBreakers().forEach(this::attachCircuitBreakerListeners);
        circuitBreakerRegistry.getEventPublisher()
                .onEntryAdded(event -> attachCircuitBreakerListeners(event.getAddedEntry()));

        retryRegistry.getAllRetries().forEach(this::attachRetryListeners);
        retryRegistry.getEventPublisher()
                .onEntryAdded(event -> attachRetryListeners(event.getAddedEntry()));
    }

    private void attachCircuitBreakerListeners(CircuitBreaker circuitBreaker) {
        circuitBreaker.getEventPublisher()
                .onStateTransition(event -> log.warn(
                        "[Resilience4j CircuitBreaker] '{}' state transition: {} -> {}",
                        event.getCircuitBreakerName(),
                        event.getStateTransition().getFromState(),
                        event.getStateTransition().getToState()
                ))
                .onCallNotPermitted(event -> log.warn(
                        "[Resilience4j CircuitBreaker] '{}' call rejected (state={})",
                        event.getCircuitBreakerName(),
                        circuitBreaker.getState()
                ));
    }

    private void attachRetryListeners(Retry retry) {
        retry.getEventPublisher()
                .onRetry(event -> log.warn(
                        "[Resilience4j Retry] '{}' retry attempt #{} due to: {}",
                        event.getName(),
                        event.getNumberOfRetryAttempts(),
                        event.getLastThrowable() != null
                                ? event.getLastThrowable().toString()
                                : "unknown error"
                ))
                .onError(event -> log.error(
                        "[Resilience4j Retry] '{}' failed after {} retry attempt(s): {}",
                        event.getName(),
                        event.getNumberOfRetryAttempts(),
                        event.getLastThrowable() != null
                                ? event.getLastThrowable().toString()
                                : "unknown error"
                ))
                .onSuccess(event -> log.info(
                        "[Resilience4j Retry] '{}' succeeded after {} retry attempt(s)",
                        event.getName(),
                        event.getNumberOfRetryAttempts()
                ));
    }
}