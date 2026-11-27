package net.lop223.helpdesksystem.batch;

import net.lop223.helpdesksystem.utils.exception.InvalidImportFileException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class ImportFileStorageServiceTest {

    @TempDir
    Path tempDir;

    private ImportFileStorageService service() {
        return new ImportFileStorageService(
                new CategoryImportProperties(5, 10, tempDir.toString())
        );
    }

    @Test
    @DisplayName("Безпечно зберігає валідний CSV-файл всередині storageDir і рахує SHA-256")
    void storeAndHash_validCsv_storesInsideBaseDirAndComputesHash() {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "categories-2026.csv",
                "text/csv",
                "name,description\nCloud,Infra\n".getBytes(StandardCharsets.UTF_8)
        );

        var stored = service().storeAndHash(file);

        assertEquals("categories-2026.csv", stored.originalFilename());
        assertTrue(stored.storedPath().normalize().startsWith(tempDir.toAbsolutePath().normalize()));
        assertTrue(Files.exists(stored.storedPath()));
        assertEquals(64, stored.sha256().length());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "../secret.csv",
            "..\\secret.csv",
            "../../etc/passwd.csv",
            "/etc/passwd.csv",
            "sub/categories.csv",
            "sub\\categories.csv",
            "C:categories.csv",
            "bad\0name.csv",
            "categories.txt",
            ".hidden.csv",
            "   "
    })
    @DisplayName("Відхиляє спроби path traversal та некоректні імена файлів")
    void validateAndSanitizeFilename_maliciousNames_throwsInvalidImportFileException(String filename) {
        ImportFileStorageService storageService = service();
        MockMultipartFile file = new MockMultipartFile(
                "file",
                filename,
                "text/csv",
                "name,description\nA,B\n".getBytes(StandardCharsets.UTF_8)
        );

        assertThrows(InvalidImportFileException.class, () -> storageService.storeAndHash(file));
    }

    @Test
    @DisplayName("Відхиляє порожній файл")
    void storeAndHash_emptyFile_throwsInvalidImportFileException() {
        MockMultipartFile file = new MockMultipartFile("file", "empty.csv", "text/csv", new byte[0]);

        assertThrows(InvalidImportFileException.class, () -> service().storeAndHash(file));
    }
}