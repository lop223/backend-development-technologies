package net.lop223.helpdesksystem.reporting;

import net.lop223.helpdesksystem.entity.Category;
import net.lop223.helpdesksystem.entity.Ticket;
import net.lop223.helpdesksystem.reporting.dto.TicketConfirmationReportDto;
import net.lop223.helpdesksystem.reporting.dto.TicketServiceActReportDto;
import net.lop223.helpdesksystem.utils.enums.TicketPriority;
import net.lop223.helpdesksystem.utils.enums.TicketStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReportDataAssemblerTest {

    @TempDir
    Path tempDir;

    private ReportDataAssembler assembler() {
        return new ReportDataAssembler(new ReportingProperties(
                ZoneId.of("Europe/Kyiv"),
                "classpath:fonts/NotoSans-Regular.ttf",
                "classpath:fonts/NotoSans-Bold.ttf",
                100,
                500,
                tempDir.toString()
        ));
    }

    @Test
    @DisplayName("Обчислює часову зону, рядки послуг, комбіновану знижку 15% (LOW + RESOLVED) та підсумок")
    void toConfirmationReport_lowAndResolvedWithAssignee_computesAllTotalsAndZone() {
        Ticket ticket = Ticket.builder()
                .id(42L)
                .title("Налаштування принтера")
                .description("Потрібно встановити мережевий драйвер")
                .priority(TicketPriority.LOW)
                .status(TicketStatus.RESOLVED)
                .category(Category.builder().id(1L).name("Обладнання").build())
                .createdById(10L)
                .assignedToId(20L)
                .createdAt(LocalDateTime.of(2026, 11, 20, 10, 0))
                .updatedAt(LocalDateTime.of(2026, 11, 20, 12, 0))
                .build();

        Instant generatedAt = Instant.parse("2026-11-27T12:00:00Z");
        TicketConfirmationReportDto dto = assembler().toConfirmationReport(
                ticket,
                "user1",
                "agent1",
                generatedAt
        );

        assertEquals("KVT-2026-000042", dto.documentNumber());
        assertEquals("27.11.2026 14:00:00", dto.generatedAtFormatted());
        assertTrue(dto.timeZoneLabel().startsWith("Europe/Kyiv (UTC+02:00)"));
        assertEquals(3, dto.items().size());
        // 250.00 + 180.00 + 120.00 = 550.00; знижка 15% = 82.50; підсумок = 467.50
        assertEquals("550.00 грн", dto.subtotalFormatted());
        assertEquals("15%", dto.discountPercentFormatted());
        assertEquals("82.50 грн", dto.discountAmountFormatted());
        assertEquals("467.50 грн", dto.totalAmountFormatted());
    }

    @Test
    @DisplayName("Обчислює SLA-відповідність та зберігає generationId у акті опрацювання")
    void toServiceActReport_highPriorityClosedInTime_reportsSlaMet() {
        LocalDateTime created = LocalDateTime.now().minusHours(2);
        LocalDateTime updated = created.plusHours(1);
        Ticket ticket = Ticket.builder()
                .id(7L)
                .title("Падіння VPN")
                .priority(TicketPriority.HIGH)
                .status(TicketStatus.CLOSED)
                .category(Category.builder().id(2L).name("Мережа").build())
                .createdById(10L)
                .createdAt(created)
                .updatedAt(updated)
                .build();

        TicketServiceActReportDto act = assembler().toServiceActReport(
                ticket,
                "user1",
                null,
                "gen-uuid-123",
                Instant.now()
        );

        assertEquals("gen-uuid-123", act.generationId());
        assertEquals("Виконано в межах SLA", act.slaComplianceLabel());
        // 250.00 + 4 * 180.00 = 970.00; знижка 5% (CLOSED) = 48.50; підсумок = 921.50
        assertEquals("970.00 грн", act.subtotalFormatted());
        assertEquals("5%", act.discountPercentFormatted());
        assertEquals("48.50 грн", act.discountAmountFormatted());
        assertEquals("921.50 грн", act.totalAmountFormatted());
    }
}