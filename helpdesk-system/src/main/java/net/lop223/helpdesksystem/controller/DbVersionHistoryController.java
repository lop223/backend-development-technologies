package net.lop223.helpdesksystem.controller;

import lombok.RequiredArgsConstructor;
import net.lop223.helpdesksystem.dto.response.DbVersionEntry;
import net.lop223.helpdesksystem.utils.exception.ResourceNotFoundException;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.sql.Timestamp;
import java.util.List;
import java.util.Set;

@RestController
@RequestMapping("/api/db-versions")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class DbVersionHistoryController {

    private static final Set<String> ALLOWED_TABLES = Set.of("ticket", "category");

    private final JdbcTemplate jdbcTemplate;

    @GetMapping("/{tableName}/{entityId}")
    public ResponseEntity<List<DbVersionEntry>> getDbVersions(
            @PathVariable String tableName,
            @PathVariable Long entityId
    ) {
        if (!ALLOWED_TABLES.contains(tableName)) {
            throw new IllegalArgumentException("Unsupported audited table: " + tableName);
        }

        List<DbVersionEntry> entries = jdbcTemplate.query(
                """
                SELECT version_id, table_name, entity_id, version_number, operation,
                       changed_at, changed_by, db_user, old_data::text, new_data::text
                FROM entity_db_version_history
                WHERE table_name = ? AND entity_id = ?
                ORDER BY version_number ASC
                """,
                (rs, rowNum) -> {
                    Timestamp ts = rs.getTimestamp("changed_at");
                    return new DbVersionEntry(
                            rs.getLong("version_id"),
                            rs.getString("table_name"),
                            rs.getLong("entity_id"),
                            rs.getInt("version_number"),
                            rs.getString("operation"),
                            ts != null ? ts.toLocalDateTime() : null,
                            rs.getString("changed_by"),
                            rs.getString("db_user"),
                            rs.getString("old_data"),
                            rs.getString("new_data")
                    );
                },
                tableName,
                entityId
        );

        if (entries.isEmpty()) {
            throw new ResourceNotFoundException(
                    "No database version history found for %s id=%d".formatted(tableName, entityId)
            );
        }

        return ResponseEntity.ok(entries);
    }
}