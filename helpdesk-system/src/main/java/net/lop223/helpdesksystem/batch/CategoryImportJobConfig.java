package net.lop223.helpdesksystem.batch;

import lombok.RequiredArgsConstructor;
import net.lop223.helpdesksystem.entity.Category;
import net.lop223.helpdesksystem.repository.CategoryRepository;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.SkipListener;
import org.springframework.batch.core.Step;
import org.springframework.batch.core.StepExecutionListener;
import org.springframework.batch.core.configuration.annotation.StepScope;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.item.ItemWriter;
import org.springframework.batch.item.file.FlatFileItemReader;
import org.springframework.batch.item.file.FlatFileParseException;
import org.springframework.batch.item.file.LineMapper;
import org.springframework.batch.item.file.transform.DelimitedLineTokenizer;
import org.springframework.batch.item.file.transform.FieldSet;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.FileSystemResource;
import org.springframework.transaction.PlatformTransactionManager;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

@Configuration
@RequiredArgsConstructor
public class CategoryImportJobConfig {

    public static final String JOB_NAME = "categoryImportJob";
    public static final String STEP_NAME = "categoryImportStep";

    private final CategoryImportProperties properties;
    private final CategoryRepository categoryRepository;

    @Bean
    public Job categoryImportJob(
            JobRepository jobRepository,
            Step categoryImportStep
    ) {
        return new JobBuilder(JOB_NAME, jobRepository)
                .start(categoryImportStep)
                .build();
    }

    @Bean
    public Step categoryImportStep(
            JobRepository jobRepository,
            PlatformTransactionManager transactionManager,
            FlatFileItemReader<CategoryCsvRow> categoryCsvItemReader,
            CategoryImportProcessor categoryImportProcessor,
            ItemWriter<Category> categoryItemWriter,
            BatchAuditIdentityListener batchAuditIdentityListener,
            CategoryImportSkipListener categoryImportSkipListener
    ) {
        return new StepBuilder(STEP_NAME, jobRepository)
                .<CategoryCsvRow, Category>chunk(properties.chunkSize(), transactionManager)
                .reader(categoryCsvItemReader)
                .processor(categoryImportProcessor)
                .writer(categoryItemWriter)
                .faultTolerant()
                .skip(FlatFileParseException.class)
                .skip(InvalidCsvRowException.class)
                .skipLimit(properties.skipLimit())
                .listener((StepExecutionListener) batchAuditIdentityListener)
                .listener((SkipListener<CategoryCsvRow, Category>) categoryImportSkipListener)
                .build();
    }

    @Bean
    @StepScope
    public FlatFileItemReader<CategoryCsvRow> categoryCsvItemReader(
            @Value("#{jobParameters['filePath']}") String filePath
    ) {
        DelimitedLineTokenizer tokenizer = new DelimitedLineTokenizer(",");
        tokenizer.setNames("name", "description");
        tokenizer.setStrict(true);

        LineMapper<CategoryCsvRow> lineMapper = (line, lineNumber) -> {
            FieldSet fs = tokenizer.tokenize(line);
            return new CategoryCsvRow(
                    lineNumber,
                    fs.readString("name"),
                    fs.readString("description")
            );
        };

        FlatFileItemReader<CategoryCsvRow> reader = new FlatFileItemReader<>();
        reader.setName("categoryCsvItemReader");
        reader.setResource(new FileSystemResource(filePath));
        reader.setEncoding(StandardCharsets.UTF_8.name());
        reader.setLinesToSkip(1); // Пропускаємо заголовок CSV
        reader.setLineMapper(lineMapper);
        return reader;
    }

    @Bean
    public ItemWriter<Category> categoryItemWriter() {
        return chunk -> {
            // Захист від дублікатів із однаковою назвою в межах одного чанку
            Map<String, Category> deduplicated = new LinkedHashMap<>();
            for (Category category : chunk.getItems()) {
                deduplicated.put(category.getName(), category);
            }
            categoryRepository.saveAll(deduplicated.values());
        };
    }
}