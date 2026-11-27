package net.lop223.helpdesksystem.reporting;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.DefaultResourceLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReportFontValidatorTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Проходить перевірку при старті з вбудованими шрифтами Noto Sans (Regular і Bold)")
    void afterPropertiesSet_bundledUkrainianFonts_succeeds() {
        ReportingProperties properties = new ReportingProperties(
                ZoneId.of("Europe/Kyiv"),
                "classpath:fonts/NotoSans-Regular.ttf",
                "classpath:fonts/NotoSans-Bold.ttf",
                100,
                500,
                tempDir.toString()
        );
        ReportFontValidator validator = new ReportFontValidator(properties, new DefaultResourceLoader());

        assertDoesNotThrow(validator::afterPropertiesSet);
    }

    @Test
    @DisplayName("Зупиняє запуск (fail-fast), якщо файл шрифту не знайдено")
    void afterPropertiesSet_missingFont_throwsIllegalStateException() {
        ReportingProperties properties = new ReportingProperties(
                ZoneId.of("Europe/Kyiv"),
                "classpath:fonts/MissingFont.ttf",
                "classpath:fonts/NotoSans-Bold.ttf",
                100,
                500,
                tempDir.toString()
        );
        ReportFontValidator validator = new ReportFontValidator(properties, new DefaultResourceLoader());

        IllegalStateException ex = assertThrows(IllegalStateException.class, validator::afterPropertiesSet);
        assertTrue(ex.getMessage().contains("does not exist"));
    }

    @Test
    @DisplayName("Зупиняє запуск, якщо файл шрифту порожній або пошкоджений")
    void afterPropertiesSet_corruptedFont_throwsIllegalStateException() throws Exception {
        Path brokenFont = tempDir.resolve("broken.ttf");
        Files.writeString(brokenFont, "not-a-ttf-font");

        ReportingProperties properties = new ReportingProperties(
                ZoneId.of("Europe/Kyiv"),
                brokenFont.toUri().toString(),
                "classpath:fonts/NotoSans-Bold.ttf",
                100,
                500,
                tempDir.toString()
        );
        ReportFontValidator validator = new ReportFontValidator(properties, new DefaultResourceLoader());

        assertThrows(IllegalStateException.class, validator::afterPropertiesSet);
    }
}