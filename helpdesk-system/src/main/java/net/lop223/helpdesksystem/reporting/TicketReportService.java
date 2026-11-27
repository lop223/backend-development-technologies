package net.lop223.helpdesksystem.reporting;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.lop223.helpdesksystem.entity.GeneratedPdfReport;
import net.lop223.helpdesksystem.entity.Ticket;
import net.lop223.helpdesksystem.reporting.dto.AdminTicketListReportDto;
import net.lop223.helpdesksystem.reporting.dto.TicketConfirmationReportDto;
import net.lop223.helpdesksystem.reporting.dto.TicketServiceActReportDto;
import net.lop223.helpdesksystem.repository.GeneratedPdfReportRepository;
import net.lop223.helpdesksystem.repository.TicketRepository;
import net.lop223.helpdesksystem.service.userclient.UserReference;
import net.lop223.helpdesksystem.service.userclient.port.UserByIdLookup;
import net.lop223.helpdesksystem.service.userclient.port.UsersDirectoryLookup;
import net.lop223.helpdesksystem.utils.exception.ReportGenerationException;
import net.lop223.helpdesksystem.utils.exception.ReportLimitExceededException;
import net.lop223.helpdesksystem.utils.exception.ResourceNotFoundException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class TicketReportService {

    public static final String TEMPLATE_TICKET_CONFIRMATION = "ticket-confirmation.ftlh";
    public static final String TEMPLATE_ADMIN_TICKETS = "admin-tickets-report.ftlh";
    public static final String TEMPLATE_TICKET_ACT = "ticket-act.ftlh";
    private static final String REPORT_TYPE_ACT = "TICKET_SERVICE_ACT";
    private static final DateTimeFormatter CSV_DT_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final TicketRepository ticketRepository;
    private final GeneratedPdfReportRepository generatedPdfReportRepository;
    private final UserByIdLookup userByIdLookup;
    private final UsersDirectoryLookup usersDirectoryLookup;
    private final ReportDataAssembler dataAssembler;
    private final PdfRenderingService pdfRenderingService;
    private final ReportingProperties properties;

    @Transactional(readOnly = true)
    public GeneratedReportFile generateTicketConfirmationPdf(Long ticketId) {
        Ticket ticket = findTicketOrThrow(ticketId);
        String creatorUsername = resolveUsernameSafe(ticket.getCreatedById());
        String assigneeUsername = ticket.getAssignedToId() != null
                ? resolveUsernameSafe(ticket.getAssignedToId())
                : null;

        TicketConfirmationReportDto dto = dataAssembler.toConfirmationReport(
                ticket,
                creatorUsername,
                assigneeUsername,
                Instant.now()
        );
        byte[] pdfBytes = pdfRenderingService.renderPdf(TEMPLATE_TICKET_CONFIRMATION, dto);
        return new GeneratedReportFile(
                "ticket-" + ticketId + "-confirmation.pdf",
                pdfBytes
        );
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly = true)
    public GeneratedReportFile generateAdminTicketListPdf() {
        long count = ticketRepository.count();
        int maxLimit = properties.adminPdfMaxRecords();
        if (count > maxLimit) {
            throw new ReportLimitExceededException(
                    "Admin PDF report supports at most %d records, but %d records exist. Please use the streaming CSV export (/api/reports/tickets/csv) instead."
                            .formatted(maxLimit, count)
            );
        }

        List<Ticket> tickets = ticketRepository.findAllBy(Sort.by(Sort.Direction.ASC, "id"));
        if (tickets.size() > maxLimit) {
            throw new ReportLimitExceededException(
                    "Admin PDF report supports at most %d records, but %d records exist. Please use the streaming CSV export (/api/reports/tickets/csv) instead."
                            .formatted(maxLimit, tickets.size())
            );
        }

        Map<Long, String> usernamesById = loadUsernamesMapSafe();
        AdminTicketListReportDto dto = dataAssembler.toAdminListReport(
                tickets,
                usernamesById,
                Instant.now()
        );
        byte[] pdfBytes = pdfRenderingService.renderPdf(TEMPLATE_ADMIN_TICKETS, dto);
        return new GeneratedReportFile("admin-tickets-report.pdf", pdfBytes);
    }

    public IdempotentReportFile exportOrGetTicketServiceActPdf(
            Long ticketId,
            String requestedBy,
            String idempotencyKey
    ) {
        String reportKey = buildActReportKey(ticketId, idempotencyKey);
        Optional<GeneratedPdfReport> existingOpt = generatedPdfReportRepository.findByReportKey(reportKey);
        if (existingOpt.isPresent()) {
            return loadPersistedReport(existingOpt.get());
        }

        Ticket ticket = findTicketOrThrow(ticketId);
        String creatorUsername = resolveUsernameSafe(ticket.getCreatedById());
        String assigneeUsername = ticket.getAssignedToId() != null
                ? resolveUsernameSafe(ticket.getAssignedToId())
                : null;

        String generationId = UUID.randomUUID().toString();
        TicketServiceActReportDto dto = dataAssembler.toServiceActReport(
                ticket,
                creatorUsername,
                assigneeUsername,
                generationId,
                Instant.now()
        );

        byte[] pdfBytes = pdfRenderingService.renderPdf(TEMPLATE_TICKET_ACT, dto);
        String sha256 = computeSha256(pdfBytes);
        String fileName = "ticket-" + ticketId + "-act.pdf";
        Path persistedPath = writeAtomicallyToStorage(reportKey, fileName, generationId, pdfBytes);

        GeneratedPdfReport record = GeneratedPdfReport.builder()
                .reportKey(reportKey)
                .reportType(REPORT_TYPE_ACT)
                .entityId(ticketId)
                .generationId(generationId)
                .fileName(fileName)
                .filePath(persistedPath.toString())
                .sha256(sha256)
                .fileSize((long) pdfBytes.length)
                .createdBy(requestedBy != null && !requestedBy.isBlank() ? requestedBy : "SYSTEM")
                .build();

        try {
            generatedPdfReportRepository.saveAndFlush(record);
            log.info("Generated and persisted idempotent PDF report: key='{}', generationId={}, path='{}'",
                    reportKey, generationId, persistedPath);
            return new IdempotentReportFile(fileName, pdfBytes, generationId, sha256, false);
        } catch (DataIntegrityViolationException concurrentEx) {
            deleteQuietly(persistedPath);
            GeneratedPdfReport winner = generatedPdfReportRepository.findByReportKey(reportKey)
                    .orElseThrow(() -> concurrentEx);
            return loadPersistedReport(winner);
        }
    }

    @PreAuthorize("hasRole('ADMIN')")
    public void streamTicketsCsv(OutputStream outputStream) {
        Map<Long, String> usernamesCache = loadUsernamesMapSafe();
        ZoneId targetZone = properties.timeZone();
        int batchSize = properties.csvBatchSize();

        try {
            // UTF-8 BOM для коректного відкриття кирилиці в Excel
            outputStream.write(new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF});
            BufferedWriter writer = new BufferedWriter(
                    new OutputStreamWriter(outputStream, StandardCharsets.UTF_8)
            );

            writer.write("ID,Заголовок,Опис,Категорія,Пріоритет,Статус,Автор,Виконавець,Створено,Часова зона");
            writer.newLine();

            int pageNumber = 0;
            Page<Ticket> page;
            do {
                page = ticketRepository.findAllBy(
                        PageRequest.of(pageNumber, batchSize, Sort.by(Sort.Direction.ASC, "id"))
                );
                for (Ticket ticket : page.getContent()) {
                    String creator = resolveFromCacheOrLookup(usernamesCache, ticket.getCreatedById());
                    String assignee = ticket.getAssignedToId() != null
                            ? resolveFromCacheOrLookup(usernamesCache, ticket.getAssignedToId())
                            : "";
                    String categoryName = ticket.getCategory() != null ? ticket.getCategory().getName() : "";
                    String createdFormatted = ticket.getCreatedAt() != null
                            ? CSV_DT_FORMATTER.format(
                            ticket.getCreatedAt().atZone(ZoneId.systemDefault()).withZoneSameInstant(targetZone)
                    )
                            : "";

                    writer.write(String.join(",",
                            csvCell(String.valueOf(ticket.getId())),
                            csvCell(ticket.getTitle()),
                            csvCell(ticket.getDescription()),
                            csvCell(categoryName),
                            csvCell(dataAssembler.translatePriority(ticket.getPriority())),
                            csvCell(dataAssembler.translateStatus(ticket.getStatus())),
                            csvCell(creator),
                            csvCell(assignee),
                            csvCell(createdFormatted),
                            csvCell(targetZone.getId())
                    ));
                    writer.newLine();
                }
                writer.flush();
                pageNumber++;
            } while (page.hasNext());

            writer.flush();
        } catch (IOException ex) {
            throw new ReportGenerationException("Failed while streaming CSV report: " + ex.getMessage(), ex);
        }
    }

    private IdempotentReportFile loadPersistedReport(GeneratedPdfReport record) {
        Path filePath = Path.of(record.getFilePath()).toAbsolutePath().normalize();
        if (!Files.exists(filePath) || !Files.isRegularFile(filePath)) {
            throw new ReportGenerationException(
                    "Persisted PDF report file is missing on disk for key '%s': %s"
                            .formatted(record.getReportKey(), filePath)
            );
        }

        try {
            byte[] bytes = Files.readAllBytes(filePath);
            String actualSha256 = computeSha256(bytes);
            if (!actualSha256.equals(record.getSha256())) {
                throw new ReportGenerationException(
                        "Integrity check failed for persisted PDF report '%s'".formatted(record.getReportKey())
                );
            }
            log.info("Returned cached persisted PDF report: key='{}', generationId={}",
                    record.getReportKey(), record.getGenerationId());
            return new IdempotentReportFile(
                    record.getFileName(),
                    bytes,
                    record.getGenerationId(),
                    record.getSha256(),
                    true
            );
        } catch (IOException ex) {
            throw new ReportGenerationException(
                    "Failed to read persisted PDF report from '%s'".formatted(filePath),
                    ex
            );
        }
    }

    private Path writeAtomicallyToStorage(
            String reportKey,
            String fileName,
            String generationId,
            byte[] pdfBytes
    ) {
        Path baseDir = Path.of(properties.storageDir()).toAbsolutePath().normalize();
        try {
            Files.createDirectories(baseDir);
            String safeBase = reportKey.replaceAll("[^A-Za-z0-9._-]", "_");
            String finalName = safeBase + "_" + generationId + "_" + fileName;
            Path targetPath = baseDir.resolve(finalName).normalize();
            if (!targetPath.startsWith(baseDir)) {
                throw new ReportGenerationException("Invalid report storage path");
            }
            Path tempPath = baseDir.resolve(finalName + ".tmp").normalize();
            Files.write(tempPath, pdfBytes);
            Files.move(tempPath, targetPath, StandardCopyOption.REPLACE_EXISTING);
            return targetPath;
        } catch (IOException ex) {
            throw new ReportGenerationException(
                    "Failed to persist generated PDF report to disk: " + ex.getMessage(),
                    ex
            );
        }
    }

    private Ticket findTicketOrThrow(Long ticketId) {
        return ticketRepository.findById(ticketId)
                .orElseThrow(() -> new ResourceNotFoundException("Ticket not found with id: " + ticketId));
    }

    private String resolveUsernameSafe(Long userId) {
        if (userId == null) {
            return null;
        }
        try {
            return userByIdLookup.getById(userId).username();
        } catch (RuntimeException ex) {
            log.warn("Could not resolve username for userId={}; using fallback", userId, ex);
            return "user#" + userId;
        }
    }

    private Map<Long, String> loadUsernamesMapSafe() {
        Map<Long, String> map = new HashMap<>();
        try {
            for (UserReference user : usersDirectoryLookup.getAll()) {
                map.put(user.id(), user.username());
            }
        } catch (RuntimeException ex) {
            log.warn("Could not preload users directory for report; falling back to user IDs", ex);
        }
        return map;
    }

    private String resolveFromCacheOrLookup(Map<Long, String> cache, Long userId) {
        if (userId == null) {
            return "";
        }
        return cache.computeIfAbsent(userId, this::resolveUsernameSafe);
    }

    private String buildActReportKey(Long ticketId, String idempotencyKey) {
        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            String sanitizedKey = idempotencyKey.trim();
            if (sanitizedKey.length() > 150) {
                throw new IllegalArgumentException("Idempotency-Key must not exceed 150 characters");
            }
            return "ticket-act:" + ticketId + ":" + sanitizedKey;
        }
        return "ticket-act:" + ticketId;
    }

    private String computeSha256(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(bytes));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", ex);
        }
    }

    private String csvCell(String raw) {
        if (raw == null) {
            return "\"\"";
        }
        String escaped = raw.replace("\"", "\"\"");
        return "\"" + escaped + "\"";
    }

    private void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException ignored) {
            log.debug("Could not delete temporary/duplicate report file {}", path);
        }
    }

    public record GeneratedReportFile(String fileName, byte[] content) {
    }

    public record IdempotentReportFile(
            String fileName,
            byte[] content,
            String generationId,
            String sha256,
            boolean cached
    ) {
    }
}