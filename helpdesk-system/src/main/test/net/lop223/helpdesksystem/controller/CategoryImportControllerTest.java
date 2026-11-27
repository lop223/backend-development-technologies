package net.lop223.helpdesksystem.controller;

import net.lop223.helpdesksystem.batch.CategoryImportService;
import net.lop223.helpdesksystem.dto.response.ImportStartResponse;
import net.lop223.helpdesksystem.dto.response.ImportStatusResponse;
import net.lop223.helpdesksystem.utils.exception.DuplicateImportException;
import net.lop223.helpdesksystem.utils.exception.GlobalExceptionHandler;
import net.lop223.helpdesksystem.utils.exception.InvalidImportFileException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDateTime;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class CategoryImportControllerTest {

    @Mock
    private CategoryImportService importService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new CategoryImportController(importService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("POST /api/imports/categories повертає 202 Accepted та executionId")
    void startImport_validCsv_returns202() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file", "categories.csv", "text/csv", "name,description\nCloud,Infra\n".getBytes()
        );
        when(importService.startImport(any(), eq(false)))
                .thenReturn(new ImportStartResponse(15L, "STARTING", "categories.csv", "hash", false));

        mockMvc.perform(multipart("/api/imports/categories").file(file))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.executionId").value(15))
                .andExpect(jsonPath("$.status").value("STARTING"));
    }

    @Test
    @DisplayName("POST /api/imports/categories повертає 409 Conflict при повторному імпорті")
    void startImport_duplicate_returns409() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file", "categories.csv", "text/csv", "name,description\nCloud,Infra\n".getBytes()
        );
        when(importService.startImport(any(), eq(false)))
                .thenThrow(new DuplicateImportException("File already imported"));

        mockMvc.perform(multipart("/api/imports/categories").file(file))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    @DisplayName("POST /api/imports/categories повертає 400 Bad Request при path traversal")
    void startImport_pathTraversal_returns400() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file", "../../evil.csv", "text/csv", "name,description\nCloud,Infra\n".getBytes()
        );
        when(importService.startImport(any(), eq(false)))
                .thenThrow(new InvalidImportFileException("Path traversal detected"));

        mockMvc.perform(multipart("/api/imports/categories").file(file))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    @DisplayName("GET /api/imports/categories/{executionId} повертає лічильники read, write, filter, skip")
    void getStatus_returnsCounters() throws Exception {
        when(importService.getStatus(15L)).thenReturn(new ImportStatusResponse(
                15L, "categoryImportJob", "COMPLETED", "COMPLETED",
                "categories.csv", "hash", 10, 6, 2, 2,
                LocalDateTime.now(), LocalDateTime.now()
        ));

        mockMvc.perform(get("/api/imports/categories/15"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.executionId").value(15))
                .andExpect(jsonPath("$.readCount").value(10))
                .andExpect(jsonPath("$.writeCount").value(6))
                .andExpect(jsonPath("$.filterCount").value(2))
                .andExpect(jsonPath("$.skipCount").value(2));
    }
}