package net.lop223.helpdesksystem.dto.response;

import net.lop223.helpdesksystem.utils.enums.TicketPriority;
import net.lop223.helpdesksystem.utils.enums.TicketStatus;

import java.time.LocalDateTime;

public record TicketAuditSnapshot(
        Long id,
        String title,
        String description,
        TicketStatus status,
        TicketPriority priority,
        Long categoryId,
        String categoryName,
        Long createdById,
        Long assignedToId,
        LocalDateTime createdAt,
        String createdBy,
        String updatedBy
) {
}