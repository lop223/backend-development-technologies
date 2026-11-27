package net.lop223.helpdesksystem.reporting;

import net.lop223.helpdesksystem.entity.Category;
import net.lop223.helpdesksystem.entity.GeneratedPdfReport;
import net.lop223.helpdesksystem.entity.Ticket;
import net.lop223.helpdesksystem.repository.GeneratedPdfReportRepository;
import net.lop223.helpdesksystem.repository.TicketRepository;
import net.lop223.helpdesksystem.service.userclient.UserReference;
import net.lop223.helpdesksystem.service.userclient.port.UserByIdLookup;
import net.lop223.helpdesksystem.service.userclient.port.UsersDirectoryLookup;
import net.lop223.helpdesksystem.utils.enums.TicketPriority;
import net.lop223.helpdesksystem.utils.enums.TicketStatus;
import net.lop223.helpdesksystem.utils.exception.ReportGenerationException;
import net.lop223.helpdesksystem.utils.exception.ReportLimitExceededException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TicketReportServiceTest {

    @TempDir
    Path tempDir;

    @Mock
    private TicketRepository ticketRepository;
    @Mock
    private GeneratedPdfReportRepository generatedPdfReportRepository;
    @Mock
    private UserByIdLookup userByIdLookup;
    @Mock
    private UsersDirectoryLookup usersDirectoryLookup;

    private ReportingProperties properties;
    private ReportDataAssembler dataAssembler;
    private PdfRenderingService pdfRenderingService;
    private TicketReportService service;

    @BeforeEach
    void setUp() {
        properties = new ReportingProperties(
                ZoneId.of("Europe/Kyiv"),
                "classpath:fonts/NotoSans-Regular.ttf",
                "classpath:fonts/NotoSans-Bold.ttf",
                2,
                2,
                tempDir.toString()
        );
        dataAssembler = new ReportDataAssembler(properties);
        pdfRenderingService = spy(new PdfRenderingService(
                new ReportingConfig().reportFreemarkerConfig(),
                properties,
                new DefaultResourceLoader()
        ));
        service = new TicketReportService(
                ticketRepository,
                generatedPdfReportRepository,
                userByIdLookup,
                usersDirectoryLookup,
                dataAssembler,
                pdfRenderingService,
                properties
        );
    }

    private Ticket sampleTicket(Long id, String title) {
        return Ticket.builder()
                .id(id)
                .title(title)
                .description("Опис \"проблеми\", рядок")
                .priority(TicketPriority.LOW)
                .status(TicketStatus.NEW)
                .category(Category.builder().id(1L).name("ПЗ").build())
                .createdById(10L)
                .assignedToId(20L)
                .createdAt(LocalDateTime.of(2026, 11, 25, 10, 0))
                .updatedAt(LocalDateTime.of(2026, 11, 25, 11, 0))
                .build();
    }

    @Test
    @DisplayName("Адміністративний PDF повертає ReportLimitExceededException, якщо записів більше за ліміт")
    void generateAdminTicketListPdf_exceedsLimit_throwsReportLimitExceededException() {
        when(ticketRepository.count()).thenReturn(3L);

        ReportLimitExceededException ex = assertThrows(
                ReportLimitExceededException.class,
                () -> service.generateAdminTicketListPdf()
        );

        assertTrue(ex.getMessage().contains("at most 2 records"));
        assertTrue(ex.getMessage().contains("/api/reports/tickets/csv"));
        verifyNoInteractions(pdfRenderingService);
    }

    @Test
    @DisplayName("Ідемпотентний PDF зберігається і після перезапуску сервісу повертається той самий файл без повторного рендерингу")
    void exportOrGetTicketServiceActPdf_afterRestart_returnsPersistedDocumentWithoutRegeneration() {
        Map<String, GeneratedPdfReport> dbStorage = new ConcurrentHashMap<>();
        when(generatedPdfReportRepository.findByReportKey(any()))
                .thenAnswer(inv -> Optional.ofNullable(dbStorage.get(inv.getArgument(0, String.class))));
        when(generatedPdfReportRepository.saveAndFlush(any()))
                .thenAnswer(inv -> {
                    GeneratedPdfReport record = inv.getArgument(0);
                    dbStorage.put(record.getReportKey(), record);
                    return record;
                });

        when(ticketRepository.findById(42L)).thenReturn(Optional.of(sampleTicket(42L, "Акт налагодження")));
        when(userByIdLookup.getById(10L)).thenReturn(new UserReference(10L, "user1"));
        when(userByIdLookup.getById(20L)).thenReturn(new UserReference(20L, "agent1"));

        // Перший експорт до "перезапуску"
        TicketReportService.IdempotentReportFile first =
                service.exportOrGetTicketServiceActPdf(42L, "user1", "export-key-1");

        assertFalse(first.cached());
        assertEquals(1, dbStorage.size());
        verify(pdfRenderingService, times(1)).renderPdf(eq(TicketReportService.TEMPLATE_TICKET_ACT), any());

        // Симуляція перезапуску програми: створюємо новий PdfRenderingService (spy) та новий TicketReportService
        PdfRenderingService restartedRenderer = spy(new PdfRenderingService(
                new ReportingConfig().reportFreemarkerConfig(),
                properties,
                new DefaultResourceLoader()
        ));
        TicketReportService restartedService = new TicketReportService(
                ticketRepository,
                generatedPdfReportRepository,
                userByIdLookup,
                usersDirectoryLookup,
                dataAssembler,
                restartedRenderer,
                properties
        );

        TicketReportService.IdempotentReportFile second =
                restartedService.exportOrGetTicketServiceActPdf(42L, "user1", "export-key-1");

        assertTrue(second.cached());
        assertEquals(first.generationId(), second.generationId());
        assertEquals(first.sha256(), second.sha256());
        assertArrayEquals(first.content(), second.content());
        verifyNoInteractions(restartedRenderer);
    }

    @Test
    @DisplayName("Кидає ReportGenerationException, якщо збережений на диску файл втрачено")
    void exportOrGetTicketServiceActPdf_missingDiskFile_throwsReportGenerationException() {
        GeneratedPdfReport brokenRecord = GeneratedPdfReport.builder()
                .reportKey("ticket-act:99")
                .fileName("ticket-99-act.pdf")
                .filePath(tempDir.resolve("missing.pdf").toString())
                .sha256("abc")
                .generationId("gen-1")
                .build();
        when(generatedPdfReportRepository.findByReportKey("ticket-act:99"))
                .thenReturn(Optional.of(brokenRecord));

        assertThrows(
                ReportGenerationException.class,
                () -> service.exportOrGetTicketServiceActPdf(99L, "admin", null)
        );
    }

    @Test
    @DisplayName("Потоковий CSV експортує дані батчами з UTF-8 BOM та екрануванням")
    void streamTicketsCsv_multipleBatches_writesAllRowsWithEscaping() {
        when(usersDirectoryLookup.getAll()).thenReturn(List.of(
                new UserReference(10L, "user1"),
                new UserReference(20L, "agent1")
        ));

        Ticket t1 = sampleTicket(1L, "Заявка 1");
        Ticket t2 = sampleTicket(2L, "Заявка 2");
        Ticket t3 = sampleTicket(3L, "Заявка 3");

        when(ticketRepository.findAllBy(any(Pageable.class))).thenAnswer(inv -> {
            Pageable pageable = inv.getArgument(0);
            if (pageable.getPageNumber() == 0) {
                return new PageImpl<>(List.of(t1, t2), PageRequest.of(0, 2), 3);
            }
            return new PageImpl<>(List.of(t3), PageRequest.of(1, 2), 3);
        });

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        service.streamTicketsCsv(out);

        String csv = out.toString(StandardCharsets.UTF_8);
        assertTrue(csv.startsWith("\uFEFFID,Заголовок"));
        assertTrue(csv.contains("\"Заявка 1\""));
        assertTrue(csv.contains("\"Опис \"\"проблеми\"\", рядок\""));
        assertTrue(csv.contains("\"Заявка 3\""));
        verify(ticketRepository, times(2)).findAllBy(any(Pageable.class));
    }
}