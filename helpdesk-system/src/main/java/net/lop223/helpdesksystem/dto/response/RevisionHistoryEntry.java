package net.lop223.helpdesksystem.dto.response;

import java.time.Instant;

public record RevisionHistoryEntry<T>(
        int revisionNumber,
        Instant revisionTimestamp,
        String revisionAuthor,
        String revisionType,
        T snapshot
) {
}