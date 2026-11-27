package net.lop223.helpdesksystem.dto.response;

import java.time.LocalDateTime;

public record DbVersionEntry(
        Long versionId,
        String tableName,
        Long entityId,
        int versionNumber,
        String operation,
        LocalDateTime changedAt,
        String changedBy,
        String dbUser,
        String oldData,
        String newData
) {
}