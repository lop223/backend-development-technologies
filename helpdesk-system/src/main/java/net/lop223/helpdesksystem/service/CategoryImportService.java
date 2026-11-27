package net.lop223.helpdesksystem.batch;

import lombok.extern.slf4j.Slf4j;
import net.lop223.helpdesksystem.dto.response.ImportStartResponse;
import net.lop223.helpdesksystem.dto.response.ImportStatusResponse;
import net.lop223.helpdesksystem.utils.exception.DuplicateImportException;
import net.lop223.helpdesksystem.utils.exception.ResourceNotFoundException;
import org.springframework.batch.core.*;
import org.springframework.batch.core.explore.JobExplorer;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.batch.core.repository.JobExecutionAlreadyRunningException;
import org.springframework.batch.core.repository.JobInstanceAlreadyCompleteException;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.repository.JobRestartException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.util.UUID;

@Slf4j
@Service
public class CategoryImportService {

    private final Job categoryImportJob;
    private final JobLauncher asyncJobLauncher;
    private final JobRepository jobRepository;
    private final JobExplorer jobExplorer;
    private final ImportFileStorageService storageService;

    public CategoryImportService(
            Job categoryImportJob,
            @Qualifier("asyncJobLauncher") JobLauncher asyncJobLauncher,
            JobRepository jobRepository,
            JobExplorer jobExplorer,
            ImportFileStorageService storageService
    ) {
        this.categoryImportJob = categoryImportJob;
        this.asyncJobLauncher = asyncJobLauncher;
        this.jobRepository = jobRepository;
        this.jobExplorer = jobExplorer;
        this.storageService = storageService;
    }

    public ImportStartResponse startImport(MultipartFile file, boolean force) {
        ImportFileStorageService.StoredImportFile stored = storageService.storeAndHash(file);

        JobParametersBuilder paramsBuilder = new JobParametersBuilder()
                .addString("fileHash", stored.sha256(), true)
                .addString("filePath", stored.storedPath().toString(), false)
                .addString("originalFileName", stored.originalFilename(), false);

        if (force) {
            paramsBuilder.addString("reimportRunId", UUID.randomUUID().toString(), true);
        }

        JobParameters jobParameters = paramsBuilder.toJobParameters();

        if (!force) {
            JobExecution previous = jobRepository.getLastJobExecution(
                    CategoryImportJobConfig.JOB_NAME,
                    jobParameters
            );
            if (previous != null) {
                deleteQuietly(stored);
                throw new DuplicateImportException(
                        "File '%s' (sha256=%s) has already been imported (executionId=%d, status=%s). Use force=true to re-import."
                                .formatted(stored.originalFilename(), stored.sha256(), previous.getId(), previous.getStatus())
                );
            }
        }

        try {
            JobExecution execution = asyncJobLauncher.run(categoryImportJob, jobParameters);
            log.info("Started category CSV import: executionId={}, file='{}', sha256={}, force={}",
                    execution.getId(), stored.originalFilename(), stored.sha256(), force);

            return new ImportStartResponse(
                    execution.getId(),
                    execution.getStatus().name(),
                    stored.originalFilename(),
                    stored.sha256(),
                    force
            );
        } catch (JobExecutionAlreadyRunningException | JobInstanceAlreadyCompleteException | JobRestartException ex) {
            deleteQuietly(stored);
            throw new DuplicateImportException(
                    "Duplicate import rejected for file '%s' (sha256=%s). Use force=true to re-import."
                            .formatted(stored.originalFilename(), stored.sha256()),
                    ex
            );
        } catch (JobParametersInvalidException ex) {
            deleteQuietly(stored);
            throw new IllegalArgumentException("Invalid batch job parameters", ex);
        }
    }

    public ImportStatusResponse getStatus(Long executionId) {
        JobExecution execution = jobExplorer.getJobExecution(executionId);
        if (execution == null
                || !CategoryImportJobConfig.JOB_NAME.equals(execution.getJobInstance().getJobName())) {
            throw new ResourceNotFoundException("Import execution not found with id: " + executionId);
        }

        long readCount = execution.getStepExecutions().stream()
                .mapToLong(StepExecution::getReadCount)
                .sum();
        long writeCount = execution.getStepExecutions().stream()
                .mapToLong(StepExecution::getWriteCount)
                .sum();
        long filterCount = execution.getStepExecutions().stream()
                .mapToLong(StepExecution::getFilterCount)
                .sum();
        long skipCount = execution.getStepExecutions().stream()
                .mapToLong(StepExecution::getSkipCount)
                .sum();

        return new ImportStatusResponse(
                execution.getId(),
                execution.getJobInstance().getJobName(),
                execution.getStatus().name(),
                execution.getExitStatus().getExitCode(),
                execution.getJobParameters().getString("originalFileName"),
                execution.getJobParameters().getString("fileHash"),
                readCount,
                writeCount,
                filterCount,
                skipCount,
                execution.getStartTime(),
                execution.getEndTime()
        );
    }

    private void deleteQuietly(ImportFileStorageService.StoredImportFile stored) {
        try {
            Files.deleteIfExists(stored.storedPath());
        } catch (IOException ignored) {
            log.debug("Could not delete rejected duplicate staging file {}", stored.storedPath());
        }
    }
}