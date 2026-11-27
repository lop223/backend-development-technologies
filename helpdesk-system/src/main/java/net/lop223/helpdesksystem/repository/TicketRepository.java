package net.lop223.helpdesksystem.repository;

import net.lop223.helpdesksystem.entity.Ticket;
import net.lop223.helpdesksystem.utils.enums.TicketStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface TicketRepository extends JpaRepository<Ticket, Long> {
    List<Ticket> findByCreatedById(Long createdById);
    List<Ticket> findByAssignedToId(Long assignedToId);

    long countByStatus(TicketStatus status);

    long countByAssignedToIdIsNullAndStatusAndCreatedAtBefore(
            TicketStatus status,
            LocalDateTime createdAt
    );

    @EntityGraph(attributePaths = "category")
    List<Ticket> findAllBy(Sort sort);

    @EntityGraph(attributePaths = "category")
    Page<Ticket> findAllBy(Pageable pageable);
}