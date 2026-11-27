package net.lop223.helpdesksystem.audit;

import net.lop223.helpdesksystem.config.SpringSecurityAuditorAware;
import org.hibernate.envers.RevisionListener;

public class AuditRevisionListener implements RevisionListener {

    private final SpringSecurityAuditorAware auditorAware = new SpringSecurityAuditorAware();

    @Override
    public void newRevision(Object revisionEntity) {
        AuditRevisionEntity revision = (AuditRevisionEntity) revisionEntity;
        String username = auditorAware.getCurrentAuditor()
                .orElse(SpringSecurityAuditorAware.SYSTEM_AUDITOR);
        revision.setUsername(username);
    }
}