package net.lop223.helpdesksystem.service.impl;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import net.lop223.helpdesksystem.audit.AuditRevisionEntity;
import net.lop223.helpdesksystem.dto.response.CategoryAuditSnapshot;
import net.lop223.helpdesksystem.dto.response.RevisionHistoryEntry;
import net.lop223.helpdesksystem.dto.response.TicketAuditSnapshot;
import net.lop223.helpdesksystem.entity.Category;
import net.lop223.helpdesksystem.entity.Ticket;
import net.lop223.helpdesksystem.service.AuditHistoryService;
import net.lop223.helpdesksystem.utils.exception.ResourceNotFoundException;
import org.hibernate.envers.AuditReader;
import org.hibernate.envers.AuditReaderFactory;
import org.hibernate.envers.RevisionType;
import org.hibernate.envers.query.AuditEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class AuditHistoryServiceImpl implements AuditHistoryService {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    @PreAuthorize("hasRole('ADMIN')")
    public List<RevisionHistoryEntry<TicketAuditSnapshot>> getTicketHistory(Long ticketId) {
        List<Object[]> revisions = fetchRevisions(Ticket.class, ticketId);
        if (revisions.isEmpty()) {
            throw new ResourceNotFoundException("No audit history found for ticket with id: " + ticketId);
        }

        return revisions.stream()
                .map(row -> {
                    Ticket entity = (Ticket) row[0];
                    AuditRevisionEntity rev = (AuditRevisionEntity) row[1];
                    RevisionType revType = (RevisionType) row[2];
                    Category category = entity.getCategory();
                    TicketAuditSnapshot snapshot = new TicketAuditSnapshot(
                            entity.getId(),
                            entity.getTitle(),
                            entity.getDescription(),
                            entity.getStatus(),
                            entity.getPriority(),
                            category != null ? category.getId() : null,
                            category != null ? category.getName() : null,
                            entity.getCreatedById(),
                            entity.getAssignedToId(),
                            entity.getCreatedAt(),
                            entity.getCreatedBy(),
                            entity.getUpdatedBy()
                    );
                    return toEntry(rev, revType, snapshot);
                })
                .toList();
    }

    @Override
    @PreAuthorize("hasRole('ADMIN')")
    public List<RevisionHistoryEntry<CategoryAuditSnapshot>> getCategoryHistory(Long categoryId) {
        List<Object[]> revisions = fetchRevisions(Category.class, categoryId);
        if (revisions.isEmpty()) {
            throw new ResourceNotFoundException("No audit history found for category with id: " + categoryId);
        }

        return revisions.stream()
                .map(row -> {
                    Category entity = (Category) row[0];
                    AuditRevisionEntity rev = (AuditRevisionEntity) row[1];
                    RevisionType revType = (RevisionType) row[2];
                    CategoryAuditSnapshot snapshot = new CategoryAuditSnapshot(
                            entity.getId(),
                            entity.getName(),
                            entity.getDescription(),
                            entity.getCreatedAt(),
                            entity.getCreatedBy(),
                            entity.getUpdatedBy()
                    );
                    return toEntry(rev, revType, snapshot);
                })
                .toList();
    }

    @SuppressWarnings("unchecked")
    private List<Object[]> fetchRevisions(Class<?> entityClass, Long id) {
        AuditReader reader = AuditReaderFactory.get(entityManager);
        return reader.createQuery()
                .forRevisionsOfEntity(entityClass, false, true)
                .add(AuditEntity.id().eq(id))
                .addOrder(AuditEntity.revisionNumber().asc())
                .getResultList();
    }

    private <T> RevisionHistoryEntry<T> toEntry(
            AuditRevisionEntity rev,
            RevisionType revType,
            T snapshot
    ) {
        return new RevisionHistoryEntry<>(
                rev.getId(),
                Instant.ofEpochMilli(rev.getTimestamp()),
                rev.getUsername(),
                revType.name(),
                snapshot
        );
    }
}