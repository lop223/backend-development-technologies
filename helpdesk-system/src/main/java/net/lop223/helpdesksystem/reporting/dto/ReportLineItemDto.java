package net.lop223.helpdesksystem.reporting.dto;

public record ReportLineItemDto(
        int lineNumber,
        String serviceName,
        String details,
        String quantityFormatted,
        String unitPriceFormatted,
        String lineTotalFormatted
) {
}