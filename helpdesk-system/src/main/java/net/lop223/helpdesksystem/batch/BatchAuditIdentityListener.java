package net.lop223.helpdesksystem.batch;

import org.springframework.batch.core.ExitStatus;
import org.springframework.batch.core.StepExecution;
import org.springframework.batch.core.StepExecutionListener;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class BatchAuditIdentityListener implements StepExecutionListener {

    public static final String BATCH_IMPORT_IDENTITY = "batch-import";

    private final ThreadLocal<SecurityContext> previousContext = new ThreadLocal<>();

    @Override
    public void beforeStep(StepExecution stepExecution) {
        previousContext.set(SecurityContextHolder.getContext());

        SecurityContext batchContext = SecurityContextHolder.createEmptyContext();
        batchContext.setAuthentication(new UsernamePasswordAuthenticationToken(
                BATCH_IMPORT_IDENTITY,
                null,
                List.of(new SimpleGrantedAuthority("ROLE_BATCH_IMPORT"))
        ));
        SecurityContextHolder.setContext(batchContext);
    }

    @Override
    public ExitStatus afterStep(StepExecution stepExecution) {
        SecurityContext prev = previousContext.get();
        previousContext.remove();
        if (prev != null && prev.getAuthentication() != null) {
            SecurityContextHolder.setContext(prev);
        } else {
            SecurityContextHolder.clearContext();
        }
        return stepExecution.getExitStatus();
    }
}