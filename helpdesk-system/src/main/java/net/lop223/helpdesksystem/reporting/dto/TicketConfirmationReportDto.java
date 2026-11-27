package net.lop223.helpdesksystem.reporting.dto;

import java.util.List;

public record TicketConfirmationReportDto(
        String documentNumber,
        String generatedAtFormatted,
        String timeZoneLabel,
        Long ticketId,
        String title,
        String description,
        String categoryName,
        String statusLabel,
        String priorityLabel,
        String createdByUsername,
        String assignedToUsername,
        String createdAtFormatted,
        String slaDeadlineFormatted,
        List<ReportLineItemDto> items,
        String subtotalFormatted,
        String discountReason,
        String discountPercentFormatted,
        String discountAmountFormatted,
        String totalAmountFormatted
) {
}