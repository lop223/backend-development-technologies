package net.lop223.helpdesksystem.batch;

import net.lop223.helpdesksystem.repository.CategoryRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.batch.item.ExecutionContext;
import org.springframework.batch.item.file.FlatFileItemReader;
import org.springframework.batch.item.file.FlatFileParseException;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class CategoryCsvReaderTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("Читає CSV із номерами рядків, пропускає заголовок і кидає FlatFileParseException на некоректному рядку")
    void reader_parsesValidRowsAndFailsOnMalformedLine() throws Exception {
        Path csv = tempDir.resolve("categories.csv");
        Files.writeString(csv, """
                name,description
                Cloud,Cloud services
                MalformedLineWithoutComma
                Security,IAM and SSO
                """);

        CategoryImportJobConfig config = new CategoryImportJobConfig(
                new CategoryImportProperties(5, 10, tempDir.toString()),
                mock(CategoryRepository.class)
        );

        FlatFileItemReader<CategoryCsvRow> reader = config.categoryCsvItemReader(csv.toString());
        reader.open(new ExecutionContext());
        try {
            CategoryCsvRow row1 = reader.read();
            assertNotNull(row1);
            assertEquals(2, row1.lineNumber());
            assertEquals("Cloud", row1.name());
            assertEquals("Cloud services", row1.description());

            FlatFileParseException parseEx = assertThrows(FlatFileParseException.class, reader::read);
            assertEquals(3, parseEx.getLineNumber());

            CategoryCsvRow row3 = reader.read();
            assertNotNull(row3);
            assertEquals(4, row3.lineNumber());
            assertEquals("Security", row3.name());

            assertNull(reader.read());
        } finally {
            reader.close();
        }
    }
}