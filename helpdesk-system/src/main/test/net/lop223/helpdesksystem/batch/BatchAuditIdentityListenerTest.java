package net.lop223.helpdesksystem.batch;

import net.lop223.helpdesksystem.config.SpringSecurityAuditorAware;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.StepExecution;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class BatchAuditIdentityListenerTest {

    private final BatchAuditIdentityListener listener = new BatchAuditIdentityListener();
    private final SpringSecurityAuditorAware auditorAware = new SpringSecurityAuditorAware();

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("beforeStep встановлює identity 'batch-import', а afterStep відновлює попередній контекст")
    void beforeAndAfterStep_switchesAndRestoresSecurityContext() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("admin", null, List.of())
        );
        StepExecution stepExecution = new StepExecution("categoryImportStep", new JobExecution(1L));

        listener.beforeStep(stepExecution);
        assertEquals(Optional.of("batch-import"), auditorAware.getCurrentAuditor());

        listener.afterStep(stepExecution);
        assertEquals(Optional.of("admin"), auditorAware.getCurrentAuditor());
    }

    @Test
    @DisplayName("afterStep очищує SecurityContext, якщо до кроку він був порожній")
    void afterStep_clearsContextWhenInitiallyEmpty() {
        SecurityContextHolder.clearContext();
        StepExecution stepExecution = new StepExecution("categoryImportStep", new JobExecution(1L));

        listener.beforeStep(stepExecution);
        assertEquals(Optional.of("batch-import"), auditorAware.getCurrentAuditor());

        listener.afterStep(stepExecution);
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }
}