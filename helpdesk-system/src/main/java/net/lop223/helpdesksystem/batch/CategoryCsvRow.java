package net.lop223.helpdesksystem.batch;

public record CategoryCsvRow(
        int lineNumber,
        String name,
        String description
) {
}