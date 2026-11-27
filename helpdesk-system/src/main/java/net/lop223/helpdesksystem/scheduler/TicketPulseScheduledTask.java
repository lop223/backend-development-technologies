package net.lop223.helpdesksystem.scheduler;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.core.LockAssert;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import net.lop223.helpdesksystem.repository.TicketRepository;
import net.lop223.helpdesksystem.utils.enums.TicketStatus;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class TicketPulseScheduledTask {

    private final TicketRepository ticketRepository;

    @Value("${app.instance-id:${HOSTNAME:local}:${server.port:8081}}")
    private String instanceId;

    @Scheduled(fixedRateString = "${app.scheduling.heartbeat-fixed-delay:PT15S}")
    @SchedulerLock(
            name = "ticketPulseScheduledTask",
            lockAtMostFor = "${app.scheduling.lock-at-most-for:PT30S}",
            lockAtLeastFor = "${app.scheduling.lock-at-least-for:PT10S}"
    )
    public void logActiveTicketsPulse() {
        LockAssert.assertLocked();
        long newTickets = ticketRepository.countByStatus(TicketStatus.NEW);
        long inProgressTickets = ticketRepository.countByStatus(TicketStatus.IN_PROGRESS);
        log.info(
                "[ShedLock] Instance '{}' checked active tickets: NEW={}, IN_PROGRESS={}",
                instanceId,
                newTickets,
                inProgressTickets
        );
    }
}