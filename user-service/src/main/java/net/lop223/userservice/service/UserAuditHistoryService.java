package net.lop223.userservice.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import net.lop223.userservice.audit.AuditRevisionEntity;
import net.lop223.userservice.dto.response.UserRevisionHistoryEntry;
import net.lop223.userservice.entity.AppUser;
import org.hibernate.envers.AuditReaderFactory;
import org.hibernate.envers.RevisionType;
import org.hibernate.envers.query.AuditEntity;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class UserAuditHistoryService {

    @PersistenceContext
    private EntityManager entityManager;

    @SuppressWarnings("unchecked")
    public List<UserRevisionHistoryEntry> getUserHistory(Long userId) {
        List<Object[]> revisions = AuditReaderFactory.get(entityManager)
                .createQuery()
                .forRevisionsOfEntity(AppUser.class, false, true)
                .add(AuditEntity.id().eq(userId))
                .addOrder(AuditEntity.revisionNumber().asc())
                .getResultList();

        if (revisions.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "No audit history found for user: " + userId
            );
        }

        return revisions.stream()
                .map(row -> {
                    AppUser user = (AppUser) row[0];
                    AuditRevisionEntity rev = (AuditRevisionEntity) row[1];
                    RevisionType revType = (RevisionType) row[2];
                    return new UserRevisionHistoryEntry(
                            rev.getId(),
                            Instant.ofEpochMilli(rev.getTimestamp()),
                            rev.getUsername(),
                            revType.name(),
                            user.getId(),
                            user.getUsername(),
                            user.getEmail(),
                            user.getFullName(),
                            user.getRole(),
                            user.getCreatedAt(),
                            user.getCreatedBy(),
                            user.getUpdatedBy()
                    );
                })
                .toList();
    }
}