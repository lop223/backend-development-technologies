package net.lop223.helpdesksystem.controller;

import lombok.RequiredArgsConstructor;
import net.lop223.helpdesksystem.dto.response.CategoryAuditSnapshot;
import net.lop223.helpdesksystem.dto.response.RevisionHistoryEntry;
import net.lop223.helpdesksystem.dto.response.TicketAuditSnapshot;
import net.lop223.helpdesksystem.service.AuditHistoryService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class AuditHistoryController {

    private final AuditHistoryService auditHistoryService;

    @GetMapping("/tickets/{id}/history")
    public ResponseEntity<List<RevisionHistoryEntry<TicketAuditSnapshot>>> getTicketHistory(
            @PathVariable Long id
    ) {
        return ResponseEntity.ok(auditHistoryService.getTicketHistory(id));
    }

    @GetMapping("/categories/{id}/history")
    public ResponseEntity<List<RevisionHistoryEntry<CategoryAuditSnapshot>>> getCategoryHistory(
            @PathVariable Long id
    ) {
        return ResponseEntity.ok(auditHistoryService.getCategoryHistory(id));
    }
}