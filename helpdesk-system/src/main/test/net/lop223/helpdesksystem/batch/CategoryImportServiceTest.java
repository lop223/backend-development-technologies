package net.lop223.helpdesksystem.batch;

import net.lop223.helpdesksystem.dto.response.ImportStartResponse;
import net.lop223.helpdesksystem.dto.response.ImportStatusResponse;
import net.lop223.helpdesksystem.utils.exception.DuplicateImportException;
import net.lop223.helpdesksystem.utils.exception.ResourceNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.batch.core.*;
import org.springframework.batch.core.explore.JobExplorer;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CategoryImportServiceTest {

    @TempDir
    Path tempDir;

    @Mock
    private Job categoryImportJob;
    @Mock
    private JobLauncher asyncJobLauncher;
    @Mock
    private JobRepository jobRepository;
    @Mock
    private JobExplorer jobExplorer;

    private ImportFileStorageService storageService;
    private CategoryImportService service;

    @BeforeEach
    void setUp() {
        storageService = new ImportFileStorageService(
                new CategoryImportProperties(5, 10, tempDir.toString())
        );
        service = new CategoryImportService(
                categoryImportJob, asyncJobLauncher, jobRepository, jobExplorer, storageService
        );
    }

    private MockMultipartFile sampleCsv() {
        return new MockMultipartFile(
                "file",
                "categories.csv",
                "text/csv",
                "name,description\nCloud,Infra\n".getBytes(StandardCharsets.UTF_8)
        );
    }

    @Test
    @DisplayName("Перший запуск імпорту стартує job і повертає executionId")
    void startImport_newFile_launchesJob() throws Exception {
        JobExecution execution = new JobExecution(42L);
        execution.setStatus(BatchStatus.STARTING);
        when(jobRepository.getLastJobExecution(eq(CategoryImportJobConfig.JOB_NAME), any())).thenReturn(null);
        when(asyncJobLauncher.run(eq(categoryImportJob), any())).thenReturn(execution);

        ImportStartResponse response = service.startImport(sampleCsv(), false);

        assertEquals(42L, response.executionId());
        assertEquals("STARTING", response.status());
        assertEquals("categories.csv", response.fileName());
        assertFalse(response.forced());
    }

    @Test
    @DisplayName("Повторний імпорт без force відхиляється з DuplicateImportException (409)")
    void startImport_duplicateWithoutForce_throwsDuplicateImportException() throws Exception {
        JobExecution previous = new JobExecution(11L);
        previous.setStatus(BatchStatus.COMPLETED);
        when(jobRepository.getLastJobExecution(eq(CategoryImportJobConfig.JOB_NAME), any())).thenReturn(previous);

        assertThrows(DuplicateImportException.class, () -> service.startImport(sampleCsv(), false));
        verifyNoInteractions(asyncJobLauncher);
        // Тимчасовий дублікат має бути видалений
        assertEquals(0L, Files.list(tempDir).count());
    }

    @Test
    @DisplayName("Параметр force=true дозволяє свідомий повторний запуск")
    void startImport_withForceTrue_addsUniqueRunIdAndLaunchesJob() throws Exception {
        JobExecution execution = new JobExecution(77L);
        execution.setStatus(BatchStatus.STARTED);
        when(asyncJobLauncher.run(eq(categoryImportJob), any())).thenReturn(execution);

        ImportStartResponse response = service.startImport(sampleCsv(), true);

        assertEquals(77L, response.executionId());
        assertTrue(response.forced());

        ArgumentCaptor<JobParameters> paramsCaptor = ArgumentCaptor.forClass(JobParameters.class);
        verify(asyncJobLauncher).run(eq(categoryImportJob), paramsCaptor.capture());
        assertNotNull(paramsCaptor.getValue().getString("reimportRunId"));
    }

    @Test
    @DisplayName("getStatus агрегує лічильники read, write, filter, skip")
    void getStatus_existingExecution_aggregatesCounters() {
        JobInstance instance = new JobInstance(1L, CategoryImportJobConfig.JOB_NAME);
        JobParameters params = new JobParametersBuilder()
                .addString("originalFileName", "categories.csv")
                .addString("fileHash", "abc123")
                .toJobParameters();
        JobExecution execution = new JobExecution(instance, 55L, params);
        execution.setStatus(BatchStatus.COMPLETED);
        execution.setExitStatus(ExitStatus.COMPLETED);

        StepExecution step = execution.createStepExecution(CategoryImportJobConfig.STEP_NAME);
        step.setReadCount(10);
        step.setWriteCount(6);
        step.setFilterCount(2);
        step.setReadSkipCount(1);
        step.setProcessSkipCount(1);

        when(jobExplorer.getJobExecution(55L)).thenReturn(execution);

        ImportStatusResponse status = service.getStatus(55L);

        assertEquals(55L, status.executionId());
        assertEquals("COMPLETED", status.status());
        assertEquals(10, status.readCount());
        assertEquals(6, status.writeCount());
        assertEquals(2, status.filterCount());
        assertEquals(2, status.skipCount());
    }

    @Test
    @DisplayName("getStatus кидає ResourceNotFoundException для неіснуючого executionId")
    void getStatus_missingExecution_throwsResourceNotFoundException() {
        when(jobExplorer.getJobExecution(404L)).thenReturn(null);

        assertThrows(ResourceNotFoundException.class, () -> service.getStatus(404L));
    }
}