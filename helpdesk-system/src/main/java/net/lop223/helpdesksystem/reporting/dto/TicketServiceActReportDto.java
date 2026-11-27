package net.lop223.helpdesksystem.reporting.dto;

import java.util.List;

public record TicketServiceActReportDto(
        String generationId,
        String documentNumber,
        String generatedAtFormatted,
        String timeZoneLabel,
        Long ticketId,
        String title,
        String categoryName,
        String statusLabel,
        String priorityLabel,
        String createdByUsername,
        String assignedToUsername,
        String createdAtFormatted,
        String updatedAtFormatted,
        String slaDeadlineFormatted,
        String slaComplianceLabel,
        List<ReportLineItemDto> items,
        String subtotalFormatted,
        String discountReason,
        String discountPercentFormatted,
        String discountAmountFormatted,
        String totalAmountFormatted
) {
}