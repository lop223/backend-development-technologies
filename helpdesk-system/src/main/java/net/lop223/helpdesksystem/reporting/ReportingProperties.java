package net.lop223.helpdesksystem.reporting;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.ZoneId;

@ConfigurationProperties(prefix = "app.reporting")
public record ReportingProperties(
        ZoneId timeZone,
        String regularFontPath,
        String boldFontPath,
        int adminPdfMaxRecords,
        int csvBatchSize,
        String storageDir
) {
    public ReportingProperties {
        if (timeZone == null) {
            throw new IllegalArgumentException("app.reporting.time-zone must not be null");
        }
        if (regularFontPath == null || regularFontPath.isBlank()) {
            throw new IllegalArgumentException("app.reporting.regular-font-path must not be blank");
        }
        if (boldFontPath == null || boldFontPath.isBlank()) {
            throw new IllegalArgumentException("app.reporting.bold-font-path must not be blank");
        }
        if (adminPdfMaxRecords <= 0) {
            throw new IllegalArgumentException("app.reporting.admin-pdf-max-records must be > 0");
        }
        if (csvBatchSize <= 0) {
            throw new IllegalArgumentException("app.reporting.csv-batch-size must be > 0");
        }
        if (storageDir == null || storageDir.isBlank()) {
            throw new IllegalArgumentException("app.reporting.storage-dir must not be blank");
        }
    }
}