package net.lop223.helpdesksystem.repository;

import net.lop223.helpdesksystem.entity.GeneratedPdfReport;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface GeneratedPdfReportRepository extends JpaRepository<GeneratedPdfReport, Long> {
    Optional<GeneratedPdfReport> findByReportKey(String reportKey);
}