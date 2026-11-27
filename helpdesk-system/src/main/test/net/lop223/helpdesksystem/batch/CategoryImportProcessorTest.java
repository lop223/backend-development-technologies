package net.lop223.helpdesksystem.batch;

import net.lop223.helpdesksystem.entity.Category;
import net.lop223.helpdesksystem.repository.CategoryRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CategoryImportProcessorTest {

    @Mock
    private CategoryRepository categoryRepository;

    @InjectMocks
    private CategoryImportProcessor processor;

    @Test
    @DisplayName("Створює нову категорію, якщо її ще немає в БД")
    void process_newCategory_returnsNewEntity() {
        when(categoryRepository.findByName("Cloud")).thenReturn(Optional.empty());

        Category result = processor.process(new CategoryCsvRow(2, "  Cloud  ", "  Cloud infra  "));

        assertNotNull(result);
        assertEquals(0L, result.getId());
        assertEquals("Cloud", result.getName());
        assertEquals("Cloud infra", result.getDescription());
    }

    @Test
    @DisplayName("Оновлює наявну категорію, якщо опис змінився")
    void process_existingCategoryWithChangedDescription_updatesAndReturnsEntity() {
        Category existing = Category.builder().id(10L).name("Мережа").description("Старий опис").build();
        when(categoryRepository.findByName("Мережа")).thenReturn(Optional.of(existing));

        Category result = processor.process(new CategoryCsvRow(3, "Мережа", "Новий опис"));

        assertSame(existing, result);
        assertEquals("Новий опис", result.getDescription());
    }

    @Test
    @DisplayName("Відфільтровує (повертає null) незмінений запис")
    void process_unchangedCategory_returnsNull() {
        Category existing = Category.builder().id(10L).name("Мережа").description("Wi-Fi та VPN").build();
        when(categoryRepository.findByName("Мережа")).thenReturn(Optional.of(existing));

        Category result = processor.process(new CategoryCsvRow(4, "Мережа", "  Wi-Fi та VPN "));

        assertNull(result);
    }

    @Test
    @DisplayName("Кидає InvalidCsvRowException з номером рядка при порожній назві")
    void process_blankName_throwsInvalidCsvRowException() {
        InvalidCsvRowException ex = assertThrows(
                InvalidCsvRowException.class,
                () -> processor.process(new CategoryCsvRow(7, "   ", "Опис"))
        );

        assertEquals(7, ex.getLineNumber());
        assertTrue(ex.getMessage().contains("blank"));
    }

    @Test
    @DisplayName("Кидає InvalidCsvRowException, якщо назва перевищує 100 символів")
    void process_nameTooLong_throwsInvalidCsvRowException() {
        String longName = "A".repeat(101);

        InvalidCsvRowException ex = assertThrows(
                InvalidCsvRowException.class,
                () -> processor.process(new CategoryCsvRow(8, longName, "Опис"))
        );

        assertEquals(8, ex.getLineNumber());
    }

    @Test
    @DisplayName("Кидає InvalidCsvRowException, якщо опис перевищує 500 символів")
    void process_descriptionTooLong_throwsInvalidCsvRowException() {
        String longDesc = "B".repeat(501);

        InvalidCsvRowException ex = assertThrows(
                InvalidCsvRowException.class,
                () -> processor.process(new CategoryCsvRow(9, "Security", longDesc))
        );

        assertEquals(9, ex.getLineNumber());
    }
}