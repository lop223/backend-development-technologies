package net.lop223.helpdesksystem.controller;

import lombok.RequiredArgsConstructor;
import net.lop223.helpdesksystem.batch.CategoryImportService;
import net.lop223.helpdesksystem.dto.response.ImportStartResponse;
import net.lop223.helpdesksystem.dto.response.ImportStatusResponse;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/imports/categories")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class CategoryImportController {

    private final CategoryImportService importService;

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ImportStartResponse> startImport(
            @RequestPart("file") MultipartFile file,
            @RequestParam(name = "force", defaultValue = "false") boolean force
    ) {
        return ResponseEntity.accepted().body(importService.startImport(file, force));
    }

    @GetMapping("/{executionId}")
    public ResponseEntity<ImportStatusResponse> getStatus(@PathVariable Long executionId) {
        return ResponseEntity.ok(importService.getStatus(executionId));
    }
}