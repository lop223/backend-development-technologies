package net.lop223.helpdesksystem.scheduler;

import net.javacrumbs.shedlock.core.LockConfiguration;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.core.SimpleLock;
import net.javacrumbs.shedlock.provider.jdbctemplate.JdbcTemplateLockProvider;
import net.javacrumbs.shedlock.spring.annotation.EnableSchedulerLock;
import net.lop223.helpdesksystem.config.ShedLockConfig;
import net.lop223.helpdesksystem.repository.TicketRepository;
import net.lop223.helpdesksystem.utils.enums.TicketStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import javax.sql.DataSource;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringJUnitConfig(classes = {
        TicketPulseScheduledTaskLockTest.TestConfig.class,
        TicketPulseScheduledTask.class
})
class TicketPulseScheduledTaskLockTest {

    @Configuration
    @EnableSchedulerLock(defaultLockAtMostFor = "PT30S")
    static class TestConfig {

        @Bean
        TicketRepository ticketRepository() {
            return mock(TicketRepository.class);
        }

        @Bean
        InMemoryLockProvider lockProvider() {
            return new InMemoryLockProvider();
        }
    }

    static class InMemoryLockProvider implements LockProvider {
        private final Map<String, Instant> locks = new ConcurrentHashMap<>();

        @Override
        public Optional<SimpleLock> lock(LockConfiguration lockConfiguration) {
            Instant now = Instant.now();
            Instant lockedUntil = locks.get(lockConfiguration.getName());
            if (lockedUntil != null && lockedUntil.isAfter(now)) {
                return Optional.empty();
            }
            locks.put(lockConfiguration.getName(), lockConfiguration.getLockAtMostUntil());
            return Optional.of(() ->
                    locks.put(lockConfiguration.getName(), lockConfiguration.getLockAtLeastUntil())
            );
        }

        void clear() {
            locks.clear();
        }
    }

    @Autowired
    private TicketPulseScheduledTask task;

    @Autowired
    private TicketRepository ticketRepository;

    @Autowired
    private InMemoryLockProvider lockProvider;

    @BeforeEach
    void setUp() {
        reset(ticketRepository);
        lockProvider.clear();
    }

    @Test
    @DisplayName("Перший запуск захоплює ShedLock, а повторний у межах lockAtLeastFor пропускається")
    void scheduledTask_acquiresLockOnceAndSkipsSecondConcurrentRun() {
        when(ticketRepository.countByStatus(TicketStatus.NEW)).thenReturn(3L);
        when(ticketRepository.countByStatus(TicketStatus.IN_PROGRESS)).thenReturn(2L);

        // Перший інстанс захоплює lock і виконує метод (LockAssert.assertLocked() проходить успішно)
        assertDoesNotThrow(() -> task.logActiveTicketsPulse());
        // Другий інстанс у той самий часовий інтервал не отримує lock і пропускає виконання
        assertDoesNotThrow(() -> task.logActiveTicketsPulse());

        verify(ticketRepository, times(1)).countByStatus(TicketStatus.NEW);
        verify(ticketRepository, times(1)).countByStatus(TicketStatus.IN_PROGRESS);
    }

    @Test
    @DisplayName("ShedLockConfig створює JdbcTemplateLockProvider для DataSource")
    void shedLockConfig_createsJdbcTemplateLockProvider() {
        ShedLockConfig config = new ShedLockConfig();
        DataSource dataSource = mock(DataSource.class);

        LockProvider provider = config.lockProvider(dataSource);

        assertInstanceOf(JdbcTemplateLockProvider.class, provider);
    }
}