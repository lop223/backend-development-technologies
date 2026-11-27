package net.lop223.userservice.controller;

import net.lop223.userservice.dto.response.UserRevisionHistoryEntry;
import net.lop223.userservice.service.UserAuditHistoryService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/users")
public class UserAuditHistoryController {

    private final UserAuditHistoryService historyService;

    public UserAuditHistoryController(UserAuditHistoryService historyService) {
        this.historyService = historyService;
    }

    @GetMapping("/{id}/history")
    public List<UserRevisionHistoryEntry> getHistory(@PathVariable Long id) {
        return historyService.getUserHistory(id);
    }
}