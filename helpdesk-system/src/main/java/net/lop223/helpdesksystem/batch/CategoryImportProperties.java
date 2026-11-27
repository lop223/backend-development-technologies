package net.lop223.helpdesksystem.batch;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.batch.category-import")
public record CategoryImportProperties(
        int chunkSize,
        int skipLimit,
        String storageDir
) {
    public CategoryImportProperties {
        if (chunkSize <= 0) {
            throw new IllegalArgumentException("app.batch.category-import.chunk-size must be > 0");
        }
        if (skipLimit < 0) {
            throw new IllegalArgumentException("app.batch.category-import.skip-limit must be >= 0");
        }
        if (storageDir == null || storageDir.isBlank()) {
            throw new IllegalArgumentException("app.batch.category-import.storage-dir must not be blank");
        }
    }
}