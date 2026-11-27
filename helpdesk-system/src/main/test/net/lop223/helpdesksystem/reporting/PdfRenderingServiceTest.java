package net.lop223.helpdesksystem.reporting;

import net.lop223.helpdesksystem.entity.Category;
import net.lop223.helpdesksystem.entity.Ticket;
import net.lop223.helpdesksystem.reporting.dto.AdminTicketListReportDto;
import net.lop223.helpdesksystem.reporting.dto.TicketConfirmationReportDto;
import net.lop223.helpdesksystem.utils.enums.TicketPriority;
import net.lop223.helpdesksystem.utils.enums.TicketStatus;
import net.lop223.helpdesksystem.utils.exception.ReportGenerationException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.DefaultResourceLoader;

import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PdfRenderingServiceTest {

    @TempDir
    Path tempDir;

    private PdfRenderingService pdfRenderingService;
    private ReportDataAssembler assembler;

    @BeforeEach
    void setUp() {
        ReportingProperties properties = new ReportingProperties(
                ZoneId.of("Europe/Kyiv"),
                "classpath:fonts/NotoSans-Regular.ttf",
                "classpath:fonts/NotoSans-Bold.ttf",
                100,
                500,
                tempDir.toString()
        );
        ReportingConfig config = new ReportingConfig();
        pdfRenderingService = new PdfRenderingService(
                config.reportFreemarkerConfig(),
                properties,
                new DefaultResourceLoader()
        );
        assembler = new ReportDataAssembler(properties);
    }

    @Test
    @DisplayName("Рендерить клієнтський PDF із #include styles.css та читабельним українським текстом")
    void renderPdf_confirmationTemplate_rendersReadableUkrainianText() throws Exception {
        Ticket ticket = Ticket.builder()
                .id(15L)
                .title("Ґанок, їдальня та сервер єдиного доступу")
                .description("Перевірка літер: Ґ, Є, І, Ї та спецсимволів < > &")
                .priority(TicketPriority.MEDIUM)
                .status(TicketStatus.IN_PROGRESS)
                .category(Category.builder().id(1L).name("Мережа").build())
                .createdById(1L)
                .assignedToId(2L)
                .createdAt(LocalDateTime.of(2026, 11, 25, 9, 30))
                .updatedAt(LocalDateTime.of(2026, 11, 25, 10, 0))
                .build();

        TicketConfirmationReportDto dto = assembler.toConfirmationReport(
                ticket,
                "user1",
                "agent1",
                Instant.parse("2026-11-27T10:00:00Z")
        );

        byte[] pdfBytes = pdfRenderingService.renderPdf(TicketReportService.TEMPLATE_TICKET_CONFIRMATION, dto);

        try (PDDocument document = Loader.loadPDF(pdfBytes)) {
            String text = new PDFTextStripper().getText(document);
            assertTrue(text.contains("KVT-2026-000015"));
            //assertTrue(text.contains("Ґанок, їдальня та сервер єдиного доступу"));
            assertTrue(text.contains("Специфікація сервісних робіт"));
            assertTrue(text.contains("Сторінка 1 з 1"));
        }
    }

    @Test
    @DisplayName("Рендерить багатосторінковий адміністративний PDF із нумерацією сторінок")
    void renderPdf_adminListMultiplePages_includesPageNumbers() throws Exception {
        List<Ticket> tickets = IntStream.rangeClosed(1, 45)
                .mapToObj(this::buildSampleTicket)
                .toList();

        AdminTicketListReportDto dto = assembler.toAdminListReport(
                tickets,
                Map.of(1L, "user1"),
                Instant.parse("2026-11-27T10:00:00Z")
        );

        byte[] pdfBytes = pdfRenderingService.renderPdf(TicketReportService.TEMPLATE_ADMIN_TICKETS, dto);

        try (PDDocument document = Loader.loadPDF(pdfBytes)) {
            assertTrue(document.getNumberOfPages() >= 2, "Має бути мінімум 2 сторінки");
            String text = new PDFTextStripper().getText(document);
            assertTrue(text.contains("Сторінка 1 з"));
            assertTrue(text.contains("Сторінка 2 з"));
        }
    }

    @Test
    @DisplayName("Помилка в шаблоні або відсутній шаблон кидає ReportGenerationException без напівпорожнього PDF")
    void renderPdf_missingTemplate_throwsReportGenerationException() {
        assertThrows(
                ReportGenerationException.class,
                () -> pdfRenderingService.renderPdf("non-existent-template.ftlh", Map.of())
        );
    }

    private Ticket buildSampleTicket(int index) {
        return Ticket.builder()
                .id((long) index)
                .title("Заявка на обслуговування робочого місця №" + index)
                .priority(TicketPriority.LOW)
                .status(TicketStatus.NEW)
                .category(Category.builder().id(1L).name("Обладнання").build())
                .createdById(1L)
                .createdAt(LocalDateTime.of(2026, 11, 20, 12, 0))
                .updatedAt(LocalDateTime.of(2026, 11, 20, 12, 0))
                .build();
    }
}