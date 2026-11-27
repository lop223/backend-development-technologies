package net.lop223.helpdesksystem.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(
        name = "generated_pdf_report",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_generated_pdf_report_key",
                columnNames = "report_key"
        )
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GeneratedPdfReport {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "report_key", nullable = false, length = 255)
    private String reportKey;

    @Column(name = "report_type", nullable = false, length = 64)
    private String reportType;

    @Column(name = "entity_id", nullable = false)
    private Long entityId;

    @Column(name = "generation_id", nullable = false, length = 64)
    private String generationId;

    @Column(name = "file_name", nullable = false, length = 200)
    private String fileName;

    @Column(name = "file_path", nullable = false, length = 500)
    private String filePath;

    @Column(name = "sha256", nullable = false, length = 64)
    private String sha256;

    @Column(name = "file_size", nullable = false)
    private Long fileSize;

    @Column(name = "created_by", nullable = false, length = 100)
    private String createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = LocalDateTime.now();
        }
    }
}