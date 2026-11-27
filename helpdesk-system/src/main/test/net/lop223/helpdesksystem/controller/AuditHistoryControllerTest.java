package net.lop223.helpdesksystem.controller;

import net.lop223.helpdesksystem.dto.response.CategoryAuditSnapshot;
import net.lop223.helpdesksystem.dto.response.RevisionHistoryEntry;
import net.lop223.helpdesksystem.dto.response.TicketAuditSnapshot;
import net.lop223.helpdesksystem.entity.AuditableEntity;
import net.lop223.helpdesksystem.service.AuditHistoryService;
import net.lop223.helpdesksystem.utils.enums.TicketPriority;
import net.lop223.helpdesksystem.utils.enums.TicketStatus;
import net.lop223.helpdesksystem.utils.exception.GlobalExceptionHandler;
import net.lop223.helpdesksystem.utils.exception.ResourceNotFoundException;
import org.hibernate.envers.NotAudited;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.lang.reflect.Field;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class AuditHistoryControllerTest {

    @Mock
    private AuditHistoryService auditHistoryService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new AuditHistoryController(auditHistoryService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("Контролер історії вимагає роль ADMIN")
    void controller_requiresAdminRole() {
        PreAuthorize annotation = AuditHistoryController.class.getAnnotation(PreAuthorize.class);
        assertNotNull(annotation);
        assertEquals("hasRole('ADMIN')", annotation.value());
    }

    @Test
    @DisplayName("Поле updatedAt виключене з Envers через @NotAudited")
    void auditableEntity_updatedAtHasNotAuditedAnnotation() throws NoSuchFieldException {
        Field updatedAt = AuditableEntity.class.getDeclaredField("updatedAt");
        assertTrue(updatedAt.isAnnotationPresent(NotAudited.class));
    }

    @Test
    @DisplayName("GET /api/tickets/{id}/history повертає список ревізій")
    void getTicketHistory_returnsRevisions() throws Exception {
        TicketAuditSnapshot snapshot = new TicketAuditSnapshot(
                10L, "VPN down", "Cannot connect", TicketStatus.NEW, TicketPriority.HIGH,
                2L, "Мережа", 3L, null, LocalDateTime.now(), "user1", "user1"
        );
        when(auditHistoryService.getTicketHistory(10L)).thenReturn(List.of(
                new RevisionHistoryEntry<>(1, Instant.parse("2026-11-27T10:00:00Z"), "user1", "ADD", snapshot)
        ));

        mockMvc.perform(get("/api/tickets/10/history"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].revisionNumber").value(1))
                .andExpect(jsonPath("$[0].revisionAuthor").value("user1"))
                .andExpect(jsonPath("$[0].revisionType").value("ADD"))
                .andExpect(jsonPath("$[0].snapshot.title").value("VPN down"));
    }

    @Test
    @DisplayName("GET /api/categories/{id}/history повертає 404, коли ревізій немає")
    void getCategoryHistory_missing_returns404() throws Exception {
        when(auditHistoryService.getCategoryHistory(999L))
                .thenThrow(new ResourceNotFoundException("No audit history found for category with id: 999"));

        mockMvc.perform(get("/api/categories/999/history"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    @DisplayName("GET /api/categories/{id}/history показує ревізії від batch-import")
    void getCategoryHistory_batchRevision_returnsBatchAuthor() throws Exception {
        CategoryAuditSnapshot snapshot = new CategoryAuditSnapshot(
                5L, "Cloud", "Cloud infra", LocalDateTime.now(), "batch-import", "batch-import"
        );
        when(auditHistoryService.getCategoryHistory(5L)).thenReturn(List.of(
                new RevisionHistoryEntry<>(4, Instant.parse("2026-11-27T11:00:00Z"), "batch-import", "ADD", snapshot)
        ));

        mockMvc.perform(get("/api/categories/5/history"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].revisionAuthor").value("batch-import"))
                .andExpect(jsonPath("$[0].snapshot.createdBy").value("batch-import"));
    }
}