package net.lop223.helpdesksystem.controller;

import net.lop223.helpdesksystem.reporting.TicketReportService;
import net.lop223.helpdesksystem.reporting.TicketReportService.GeneratedReportFile;
import net.lop223.helpdesksystem.reporting.TicketReportService.IdempotentReportFile;
import net.lop223.helpdesksystem.utils.exception.GlobalExceptionHandler;
import net.lop223.helpdesksystem.utils.exception.ReportGenerationException;
import net.lop223.helpdesksystem.utils.exception.ReportLimitExceededException;
import net.lop223.helpdesksystem.utils.resolver.CurrentUsernameArgumentResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
class ReportControllerTest {

    @Mock
    private TicketReportService ticketReportService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new ReportController(ticketReportService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setCustomArgumentResolvers(new CurrentUsernameArgumentResolver())
                .build();
    }

    /*@Test
    @DisplayName("GET /api/reports/tickets/{id}/confirmation-pdf повертає валідний PDF")
    void downloadConfirmationPdf_returnsPdf() throws Exception {
        byte[] fakePdf = "%PDF-1.4 sample".getBytes(StandardCharsets.UTF_8);
        when(ticketReportService.generateTicketConfirmationPdf(1L))
                .thenReturn(new GeneratedReportFile("ticket-1-confirmation.pdf", fakePdf));

        mockMvc.perform(get("/api/reports/tickets/1/confirmation-pdf"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(header().string("Content-Disposition", containsString("ticket-1-confirmation.pdf")))
                .andExpect(content().bytes(fakePdf));
    }
*/
    @Test
    @DisplayName("Помилка шаблону/рендерингу повертає 500 JSON, а не напівпорожній PDF")
    void downloadConfirmationPdf_renderFailure_returnsJsonErrorWithoutPdfFile() throws Exception {
        when(ticketReportService.generateTicketConfirmationPdf(1L))
                .thenThrow(new ReportGenerationException("Template error in ticket-confirmation.ftlh"));

        mockMvc.perform(get("/api/reports/tickets/1/confirmation-pdf")
                        .accept(MediaType.APPLICATION_PDF, MediaType.APPLICATION_JSON))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.message").value(containsString("Template error")));
    }

    @Test
    @DisplayName("GET /api/reports/tickets/admin-pdf повертає 422 JSON при перевищенні ліміту")
    void downloadAdminPdf_limitExceeded_returns422Json() throws Exception {
        when(ticketReportService.generateAdminTicketListPdf())
                .thenThrow(new ReportLimitExceededException("Admin PDF report supports at most 100 records"));

        mockMvc.perform(get("/api/reports/tickets/admin-pdf"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value(422))
                .andExpect(jsonPath("$.message").value(containsString("100 records")));
    }

    @Test
    @DisplayName("POST /api/reports/tickets/{id}/act-pdf повертає заголовки ідемпотентності та PDF")
    void exportActPdf_returnsIdempotencyHeadersAndPdf() throws Exception {
        byte[] fakePdf = "%PDF-1.4 act".getBytes(StandardCharsets.UTF_8);
        when(ticketReportService.exportOrGetTicketServiceActPdf(5L, "user1", "k-1"))
                .thenReturn(new IdempotentReportFile(
                        "ticket-5-act.pdf", fakePdf, "gen-uuid-5", "sha256hex", true
                ));

        mockMvc.perform(post("/api/reports/tickets/5/act-pdf")
                        .principal(new TestingAuthenticationToken("user1", null))
                        .header("Idempotency-Key", "k-1"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(header().string(ReportController.HEADER_REPORT_CACHED, "true"))
                .andExpect(header().string(ReportController.HEADER_REPORT_GENERATION_ID, "gen-uuid-5"))
                .andExpect(header().string(ReportController.HEADER_REPORT_SHA256, "sha256hex"));
    }

    @Test
    @DisplayName("GET /api/reports/tickets/csv повертає потоковий CSV")
    void streamTicketsCsv_streamsResponseBody() throws Exception {
        doAnswer(inv -> {
            var out = inv.getArgument(0, java.io.OutputStream.class);
            out.write("ID,Заголовок\n1,Помилка принтера\n".getBytes(StandardCharsets.UTF_8));
            return null;
        }).when(ticketReportService).streamTicketsCsv(any());

        MvcResult mvcResult = mockMvc.perform(get("/api/reports/tickets/csv"))
                .andExpect(request().asyncStarted())
                .andReturn();

        mockMvc.perform(asyncDispatch(mvcResult))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(header().string("Content-Disposition", containsString("tickets-export.csv")))
                .andExpect(content().string(containsString("Помилка принтера")));
    }

    @Test
    @DisplayName("Адміністративні ендпоінти вимагають роль ADMIN")
    void adminEndpoints_requireAdminRole() throws NoSuchMethodException {
        Method adminPdf = ReportController.class.getMethod("downloadAdminTicketsPdf");
        Method csv = ReportController.class.getMethod("streamTicketsCsv");

        assertNotNull(adminPdf.getAnnotation(PreAuthorize.class));
        assertEquals("hasRole('ADMIN')", adminPdf.getAnnotation(PreAuthorize.class).value());
        assertNotNull(csv.getAnnotation(PreAuthorize.class));
        assertEquals("hasRole('ADMIN')", csv.getAnnotation(PreAuthorize.class).value());
    }
}