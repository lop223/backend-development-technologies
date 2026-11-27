package net.lop223.helpdesksystem.controller;

import lombok.RequiredArgsConstructor;
import net.lop223.helpdesksystem.reporting.TicketReportService;
import net.lop223.helpdesksystem.reporting.TicketReportService.GeneratedReportFile;
import net.lop223.helpdesksystem.reporting.TicketReportService.IdempotentReportFile;
import net.lop223.helpdesksystem.utils.annotation.CurrentUsername;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/api/reports")
@RequiredArgsConstructor
public class ReportController {

    public static final String HEADER_REPORT_CACHED = "X-Report-Cached";
    public static final String HEADER_REPORT_GENERATION_ID = "X-Report-Generation-Id";
    public static final String HEADER_REPORT_SHA256 = "X-Report-Sha256";

    private final TicketReportService ticketReportService;

    /**
     * Клієнтський PDF-документ (квитанція-підтвердження заявки).
     */
    @GetMapping("/tickets/{id}/confirmation-pdf")
    public ResponseEntity<byte[]> downloadTicketConfirmationPdf(@PathVariable Long id) {
        GeneratedReportFile report = ticketReportService.generateTicketConfirmationPdf(id);
        return pdfResponse(report.fileName(), report.content()).build();
    }

    /**
     * Адміністративний багатосторінковий PDF-звіт зі списком заявок та перевіркою ліміту.
     */
    @GetMapping("/tickets/admin-pdf")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<byte[]> downloadAdminTicketsPdf() {
        GeneratedReportFile report = ticketReportService.generateAdminTicketListPdf();
        return pdfResponse(report.fileName(), report.content()).build();
    }

    /**
     * Другий PDF-документ (офіційний акт опрацювання) із персистентним збереженням для ідемпотентності.
     */
    @PostMapping("/tickets/{id}/act-pdf")
    public ResponseEntity<byte[]> exportOrGetTicketActPdf(
            @PathVariable Long id,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @CurrentUsername String username
    ) {
        IdempotentReportFile report = ticketReportService.exportOrGetTicketServiceActPdf(
                id,
                username,
                idempotencyKey
        );

        return pdfResponse(report.fileName(), report.content())
                .header(HEADER_REPORT_CACHED, Boolean.toString(report.cached()))
                .header(HEADER_REPORT_GENERATION_ID, report.generationId())
                .header(HEADER_REPORT_SHA256, report.sha256())
                .build();
    }

    /**
     * Потоковий CSV-експорт усіх заявок для адміністратора (не навантажує пам'ять).
     */
    @GetMapping("/tickets/csv")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<StreamingResponseBody> streamTicketsCsv() {
        StreamingResponseBody body = ticketReportService::streamTicketsCsv;

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(new MediaType("text", "csv", StandardCharsets.UTF_8));
        headers.setContentDisposition(
                ContentDisposition.attachment().filename("tickets-export.csv").build()
        );

        return ResponseEntity.ok()
                .headers(headers)
                .body(body);
    }

    private ResponseEntity.BodyBuilder pdfResponse(String fileName, byte[] content) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.setContentDisposition(
                ContentDisposition.attachment().filename(fileName).build()
        );
        headers.setContentLength(content.length);

        return ResponseEntity.ok().headers(headers);
    }
}