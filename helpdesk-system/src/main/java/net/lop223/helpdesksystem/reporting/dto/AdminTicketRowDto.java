package net.lop223.helpdesksystem.reporting.dto;

public record AdminTicketRowDto(
        int rowNumber,
        Long id,
        String title,
        String categoryName,
        String priorityLabel,
        String statusLabel,
        String createdByUsername,
        String assignedToUsername,
        String createdAtFormatted,
        String totalAmountFormatted
) {
}