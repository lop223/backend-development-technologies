package net.lop223.helpdesksystem.service;

import net.lop223.helpdesksystem.dto.response.CategoryAuditSnapshot;
import net.lop223.helpdesksystem.dto.response.RevisionHistoryEntry;
import net.lop223.helpdesksystem.dto.response.TicketAuditSnapshot;

import java.util.List;

public interface AuditHistoryService {
    List<RevisionHistoryEntry<TicketAuditSnapshot>> getTicketHistory(Long ticketId);
    List<RevisionHistoryEntry<CategoryAuditSnapshot>> getCategoryHistory(Long categoryId);
}