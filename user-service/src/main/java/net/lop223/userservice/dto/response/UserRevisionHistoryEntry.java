package net.lop223.userservice.dto.response;

import net.lop223.userservice.utils.enums.Role;

import java.time.Instant;
import java.time.LocalDateTime;

public record UserRevisionHistoryEntry(
        int revisionNumber,
        Instant revisionTimestamp,
        String revisionAuthor,
        String revisionType,
        Long id,
        String username,
        String email,
        String fullName,
        Role role,
        LocalDateTime createdAt,
        String createdBy,
        String updatedBy
) {
}