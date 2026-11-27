package net.lop223.helpdesksystem.controller;

import net.lop223.helpdesksystem.dto.response.DbVersionEntry;
import net.lop223.helpdesksystem.utils.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class DbVersionHistoryControllerTest {

    @Mock
    private JdbcTemplate jdbcTemplate;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new DbVersionHistoryController(jdbcTemplate))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("Повертає версії сутності з тригерної таблиці БД")
    @SuppressWarnings("unchecked")
    void getDbVersions_validTable_returnsEntries() throws Exception {
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), eq("ticket"), eq(1L)))
                .thenReturn(List.of(
                        new DbVersionEntry(1L, "ticket", 1L, 1, "INSERT",
                                LocalDateTime.now(), "user1", "helpdesk_user", null, "{\"id\":1}")
                ));

        mockMvc.perform(get("/api/db-versions/ticket/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].versionNumber").value(1))
                .andExpect(jsonPath("$[0].operation").value("INSERT"));
    }

    @Test
    @DisplayName("Відхиляє непідтримувану назву таблиці зі статусом 400")
    void getDbVersions_unsupportedTable_returns400() throws Exception {
        mockMvc.perform(get("/api/db-versions/users_evil/1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }
}