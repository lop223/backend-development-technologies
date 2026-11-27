package net.lop223.helpdesksystem.reporting;

import lombok.RequiredArgsConstructor;
import net.lop223.helpdesksystem.entity.Ticket;
import net.lop223.helpdesksystem.reporting.dto.*;
import net.lop223.helpdesksystem.utils.enums.TicketPriority;
import net.lop223.helpdesksystem.utils.enums.TicketStatus;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class ReportDataAssembler {

    private static final DateTimeFormatter DATE_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss");
    private static final Locale UK_LOCALE = Locale.forLanguageTag("uk-UA");

    private static final BigDecimal TRIAGE_FEE = new BigDecimal("250.00");
    private static final BigDecimal HOURLY_RATE = new BigDecimal("180.00");
    private static final BigDecimal ASSIGNMENT_FEE = new BigDecimal("120.00");
    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private final ReportingProperties properties;

    public TicketConfirmationReportDto toConfirmationReport(
            Ticket ticket,
            String createdByUsername,
            String assignedToUsername,
            Instant generatedAt
    ) {
        ZoneId targetZone = properties.timeZone();
        ZonedDateTime generatedZdt = generatedAt.atZone(targetZone);
        ZonedDateTime createdZdt = toTargetZone(ticket.getCreatedAt(), targetZone);
        ZonedDateTime slaDeadline = createdZdt.plusHours(slaHours(ticket.getPriority()));

        PricingCalculation pricing = calculatePricing(ticket);
        String documentNumber = "KVT-%d-%06d".formatted(generatedZdt.getYear(), ticket.getId());

        return new TicketConfirmationReportDto(
                documentNumber,
                DATE_TIME_FORMATTER.format(generatedZdt),
                formatTimeZoneLabel(generatedZdt),
                ticket.getId(),
                safeText(ticket.getTitle()),
                normalizeDescription(ticket.getDescription()),
                ticket.getCategory() != null ? safeText(ticket.getCategory().getName()) : "Без категорії",
                translateStatus(ticket.getStatus()),
                translatePriority(ticket.getPriority()),
                safeUsername(createdByUsername),
                assignedToUsername != null ? assignedToUsername : "Не призначено",
                DATE_TIME_FORMATTER.format(createdZdt),
                DATE_TIME_FORMATTER.format(slaDeadline),
                pricing.items(),
                formatMoney(pricing.subtotal()),
                pricing.discountReason(),
                pricing.discountPercent() + "%",
                formatMoney(pricing.discountAmount()),
                formatMoney(pricing.total())
        );
    }

    public AdminTicketListReportDto toAdminListReport(
            List<Ticket> tickets,
            Map<Long, String> usernamesById,
            Instant generatedAt
    ) {
        ZoneId targetZone = properties.timeZone();
        ZonedDateTime generatedZdt = generatedAt.atZone(targetZone);

        List<AdminTicketRowDto> rows = new ArrayList<>(tickets.size());
        BigDecimal grandTotal = BigDecimal.ZERO;
        long newCount = 0;
        long inProgressCount = 0;
        long resolvedCount = 0;
        long closedCount = 0;

        for (int i = 0; i < tickets.size(); i++) {
            Ticket ticket = tickets.get(i);
            PricingCalculation pricing = calculatePricing(ticket);
            grandTotal = grandTotal.add(pricing.total());

            switch (ticket.getStatus()) {
                case NEW -> newCount++;
                case IN_PROGRESS -> inProgressCount++;
                case RESOLVED -> resolvedCount++;
                case CLOSED -> closedCount++;
            }

            String creator = usernamesById.getOrDefault(
                    ticket.getCreatedById(),
                    "user#" + ticket.getCreatedById()
            );
            String assignee = ticket.getAssignedToId() != null
                    ? usernamesById.getOrDefault(ticket.getAssignedToId(), "user#" + ticket.getAssignedToId())
                    : "Не призначено";

            rows.add(new AdminTicketRowDto(
                    i + 1,
                    ticket.getId(),
                    safeText(ticket.getTitle()),
                    ticket.getCategory() != null ? safeText(ticket.getCategory().getName()) : "—",
                    translatePriority(ticket.getPriority()),
                    translateStatus(ticket.getStatus()),
                    creator,
                    assignee,
                    DATE_TIME_FORMATTER.format(toTargetZone(ticket.getCreatedAt(), targetZone)),
                    formatMoney(pricing.total())
            ));
        }

        return new AdminTicketListReportDto(
                "Адміністративний звіт по заявках Helpdesk",
                DATE_TIME_FORMATTER.format(generatedZdt),
                formatTimeZoneLabel(generatedZdt),
                tickets.size(),
                properties.adminPdfMaxRecords(),
                newCount,
                inProgressCount,
                resolvedCount,
                closedCount,
                formatMoney(grandTotal),
                rows
        );
    }

    public TicketServiceActReportDto toServiceActReport(
            Ticket ticket,
            String createdByUsername,
            String assignedToUsername,
            String generationId,
            Instant generatedAt
    ) {
        ZoneId targetZone = properties.timeZone();
        ZonedDateTime generatedZdt = generatedAt.atZone(targetZone);
        ZonedDateTime createdZdt = toTargetZone(ticket.getCreatedAt(), targetZone);
        ZonedDateTime updatedZdt = toTargetZone(ticket.getUpdatedAt(), targetZone);
        ZonedDateTime slaDeadline = createdZdt.plusHours(slaHours(ticket.getPriority()));

        PricingCalculation pricing = calculatePricing(ticket);
        String documentNumber = "ACT-%d-%06d".formatted(generatedZdt.getYear(), ticket.getId());
        String slaCompliance = evaluateSlaCompliance(ticket.getStatus(), generatedZdt, updatedZdt, slaDeadline);

        return new TicketServiceActReportDto(
                generationId,
                documentNumber,
                DATE_TIME_FORMATTER.format(generatedZdt),
                formatTimeZoneLabel(generatedZdt),
                ticket.getId(),
                safeText(ticket.getTitle()),
                ticket.getCategory() != null ? safeText(ticket.getCategory().getName()) : "Без категорії",
                translateStatus(ticket.getStatus()),
                translatePriority(ticket.getPriority()),
                safeUsername(createdByUsername),
                assignedToUsername != null ? assignedToUsername : "Не призначено",
                DATE_TIME_FORMATTER.format(createdZdt),
                DATE_TIME_FORMATTER.format(updatedZdt),
                DATE_TIME_FORMATTER.format(slaDeadline),
                slaCompliance,
                pricing.items(),
                formatMoney(pricing.subtotal()),
                pricing.discountReason(),
                pricing.discountPercent() + "%",
                formatMoney(pricing.discountAmount()),
                formatMoney(pricing.total())
        );
    }

    private PricingCalculation calculatePricing(Ticket ticket) {
        List<ReportLineItemDto> items = new ArrayList<>();

        BigDecimal line1Total = TRIAGE_FEE;
        items.add(new ReportLineItemDto(
                1,
                "Реєстрація та первинний тріаж заявки",
                "Категорія: " + (ticket.getCategory() != null ? ticket.getCategory().getName() : "Загальна"),
                "1 послуга",
                formatMoney(TRIAGE_FEE),
                formatMoney(line1Total)
        ));

        BigDecimal complexityUnits = switch (ticket.getPriority()) {
            case LOW -> new BigDecimal("1.0");
            case MEDIUM -> new BigDecimal("2.0");
            case HIGH -> new BigDecimal("4.0");
        };
        BigDecimal line2Total = HOURLY_RATE.multiply(complexityUnits).setScale(2, RoundingMode.HALF_UP);
        items.add(new ReportLineItemDto(
                2,
                "Інженерне опрацювання за SLA (" + translatePriority(ticket.getPriority()) + ")",
                "Нормо-години підтримки: " + slaHours(ticket.getPriority()) + " год ліміту SLA",
                complexityUnits.stripTrailingZeros().toPlainString() + " год",
                formatMoney(HOURLY_RATE),
                formatMoney(line2Total)
        ));

        BigDecimal subtotal = line1Total.add(line2Total);

        if (ticket.getAssignedToId() != null) {
            subtotal = subtotal.add(ASSIGNMENT_FEE);
            items.add(new ReportLineItemDto(
                    3,
                    "Виділений супровід призначеного спеціаліста",
                    "Персональний контроль виконання заявки",
                    "1 послуга",
                    formatMoney(ASSIGNMENT_FEE),
                    formatMoney(ASSIGNMENT_FEE)
            ));
        }

        int discountPercent = 0;
        List<String> reasons = new ArrayList<>();
        if (ticket.getPriority() == TicketPriority.LOW) {
            discountPercent += 10;
            reasons.add("плановий тариф LOW (-10%)");
        }
        if (ticket.getStatus() == TicketStatus.RESOLVED || ticket.getStatus() == TicketStatus.CLOSED) {
            discountPercent += 5;
            reasons.add("завершення заявки (-5%)");
        }

        String discountReason = reasons.isEmpty()
                ? "Знижка не застосовується"
                : String.join(" + ", reasons);

        BigDecimal discountAmount = subtotal
                .multiply(BigDecimal.valueOf(discountPercent))
                .divide(HUNDRED, 2, RoundingMode.HALF_UP);
        BigDecimal total = subtotal.subtract(discountAmount).setScale(2, RoundingMode.HALF_UP);

        return new PricingCalculation(items, subtotal, discountPercent, discountReason, discountAmount, total);
    }

    private int slaHours(TicketPriority priority) {
        return switch (priority) {
            case HIGH -> 4;
            case MEDIUM -> 24;
            case LOW -> 72;
        };
    }

    private String evaluateSlaCompliance(
            TicketStatus status,
            ZonedDateTime now,
            ZonedDateTime updatedAt,
            ZonedDateTime slaDeadline
    ) {
        if (status == TicketStatus.RESOLVED || status == TicketStatus.CLOSED) {
            return updatedAt.isAfter(slaDeadline)
                    ? "Виконано з перевищенням SLA"
                    : "Виконано в межах SLA";
        }
        return now.isAfter(slaDeadline)
                ? "SLA прострочено (заявка відкрита)"
                : "У межах активного SLA";
    }

    private ZonedDateTime toTargetZone(LocalDateTime localDateTime, ZoneId targetZone) {
        if (localDateTime == null) {
            return ZonedDateTime.now(targetZone);
        }
        return localDateTime.atZone(ZoneId.systemDefault()).withZoneSameInstant(targetZone);
    }

    private String formatTimeZoneLabel(ZonedDateTime zdt) {
        return "%s (UTC%s)".formatted(zdt.getZone().getId(), zdt.getOffset().getId());
    }

    private String formatMoney(BigDecimal amount) {
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(UK_LOCALE);
        symbols.setGroupingSeparator(' ');
        symbols.setDecimalSeparator('.');
        DecimalFormat df = new DecimalFormat("#,##0.00", symbols);
        return df.format(amount) + " грн";
    }

    public String translateStatus(TicketStatus status) {
        if (status == null) {
            return "Невідомо";
        }
        return switch (status) {
            case NEW -> "Нова";
            case IN_PROGRESS -> "В роботі";
            case RESOLVED -> "Вирішено";
            case CLOSED -> "Закрито";
        };
    }

    public String translatePriority(TicketPriority priority) {
        if (priority == null) {
            return "Невідомо";
        }
        return switch (priority) {
            case LOW -> "Низький";
            case MEDIUM -> "Середній";
            case HIGH -> "Високий";
        };
    }

    private String normalizeDescription(String description) {
        if (description == null || description.isBlank()) {
            return "Опис не вказано";
        }
        return description.trim();
    }

    private String safeText(String value) {
        return value != null && !value.isBlank() ? value : "—";
    }

    private String safeUsername(String username) {
        return username != null && !username.isBlank() ? username : "Система";
    }

    private record PricingCalculation(
            List<ReportLineItemDto> items,
            BigDecimal subtotal,
            int discountPercent,
            String discountReason,
            BigDecimal discountAmount,
            BigDecimal total
    ) {
    }
}