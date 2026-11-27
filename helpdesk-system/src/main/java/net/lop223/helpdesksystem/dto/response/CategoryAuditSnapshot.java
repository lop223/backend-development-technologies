package net.lop223.helpdesksystem.dto.response;

import java.time.LocalDateTime;

public record CategoryAuditSnapshot(
        Long id,
        String name,
        String description,
        LocalDateTime createdAt,
        String createdBy,
        String updatedBy
) {
}