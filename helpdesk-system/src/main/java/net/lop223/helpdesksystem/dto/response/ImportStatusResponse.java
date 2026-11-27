package net.lop223.helpdesksystem.dto.response;

import java.time.LocalDateTime;

public record ImportStatusResponse(
        Long executionId,
        String jobName,
        String status,
        String exitCode,
        String fileName,
        String fileHash,
        long readCount,
        long writeCount,
        long filterCount,
        long skipCount,
        LocalDateTime startTime,
        LocalDateTime endTime
) {
}