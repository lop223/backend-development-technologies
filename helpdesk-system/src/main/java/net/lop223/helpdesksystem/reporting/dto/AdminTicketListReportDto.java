package net.lop223.helpdesksystem.reporting.dto;

import java.util.List;

public record AdminTicketListReportDto(
        String reportTitle,
        String generatedAtFormatted,
        String timeZoneLabel,
        int totalCount,
        int maxLimit,
        long newCount,
        long inProgressCount,
        long resolvedCount,
        long closedCount,
        String grandTotalFormatted,
        List<AdminTicketRowDto> rows
) {
}