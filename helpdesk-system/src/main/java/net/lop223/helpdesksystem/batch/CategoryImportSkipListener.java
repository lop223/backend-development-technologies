package net.lop223.helpdesksystem.batch;

import lombok.extern.slf4j.Slf4j;
import net.lop223.helpdesksystem.entity.Category;
import org.springframework.batch.core.SkipListener;
import org.springframework.batch.item.file.FlatFileParseException;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class CategoryImportSkipListener implements SkipListener<CategoryCsvRow, Category> {

    @Override
    public void onSkipInRead(Throwable t) {
        if (t instanceof FlatFileParseException parseEx) {
            String reason = parseEx.getCause() != null ? parseEx.getCause().getMessage() : parseEx.getMessage();
            log.warn("[CSV Import Skip][READ] line={}, input='{}', reason='{}'",
                    parseEx.getLineNumber(), parseEx.getInput(), reason);
        } else {
            log.warn("[CSV Import Skip][READ] reason='{}'", t.getMessage());
        }
    }

    @Override
    public void onSkipInProcess(CategoryCsvRow item, Throwable t) {
        int lineNumber = t instanceof InvalidCsvRowException invalidEx
                ? invalidEx.getLineNumber()
                : item.lineNumber();
        log.warn("[CSV Import Skip][PROCESS] line={}, name='{}', reason='{}'",
                lineNumber, item.name(), t.getMessage());
    }

    @Override
    public void onSkipInWrite(Category item, Throwable t) {
        log.warn("[CSV Import Skip][WRITE] name='{}', reason='{}'",
                item.getName(), t.getMessage());
    }
}