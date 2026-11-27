package net.lop223.helpdesksystem.batch;

import lombok.RequiredArgsConstructor;
import net.lop223.helpdesksystem.entity.Category;
import net.lop223.helpdesksystem.repository.CategoryRepository;
import org.springframework.batch.item.ItemProcessor;
import org.springframework.stereotype.Component;

import java.util.Objects;
import java.util.Optional;

@Component
@RequiredArgsConstructor
public class CategoryImportProcessor implements ItemProcessor<CategoryCsvRow, Category> {

    private static final int MAX_NAME_LENGTH = 100;
    private static final int MAX_DESCRIPTION_LENGTH = 500;

    private final CategoryRepository categoryRepository;

    @Override
    public Category process(CategoryCsvRow row) {
        String name = row.name() == null ? "" : row.name().trim();
        if (name.isEmpty()) {
            throw new InvalidCsvRowException(row.lineNumber(), "Category name must not be blank");
        }
        if (name.length() > MAX_NAME_LENGTH) {
            throw new InvalidCsvRowException(
                    row.lineNumber(),
                    "Category name exceeds %d characters".formatted(MAX_NAME_LENGTH)
            );
        }

        String description = normalizeDescription(row.description());
        if (description != null && description.length() > MAX_DESCRIPTION_LENGTH) {
            throw new InvalidCsvRowException(
                    row.lineNumber(),
                    "Category description exceeds %d characters".formatted(MAX_DESCRIPTION_LENGTH)
            );
        }

        Optional<Category> existingOpt = categoryRepository.findByName(name);
        if (existingOpt.isPresent()) {
            Category existing = existingOpt.get();
            if (Objects.equals(existing.getDescription(), description)) {
                // Незмінений запис відфільтровується (Spring Batch збільшить filterCount)
                return null;
            }
            existing.setDescription(description);
            return existing;
        }

        return Category.builder()
                .name(name)
                .description(description)
                .build();
    }

    private String normalizeDescription(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return raw.trim();
    }
}