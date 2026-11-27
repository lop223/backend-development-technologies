package net.lop223.helpdesksystem.dto.response;

public record ImportStartResponse(
        Long executionId,
        String status,
        String fileName,
        String fileHash,
        boolean forced
) {
}