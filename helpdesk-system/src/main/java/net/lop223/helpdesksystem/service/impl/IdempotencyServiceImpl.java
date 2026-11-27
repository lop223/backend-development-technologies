package net.lop223.helpdesksystem.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.lop223.helpdesksystem.entity.IdempotencyRecord;
import net.lop223.helpdesksystem.repository.IdempotencyRecordRepository;
import net.lop223.helpdesksystem.service.IdempotencyService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class IdempotencyServiceImpl implements IdempotencyService {

    private final IdempotencyRecordRepository repository;

    @Override
    @Transactional(readOnly = true)
    public Optional<IdempotencyRecord> findExisting(String username, String idempotencyKey) {
        return repository.findByUsernameAndIdempotencyKey(username, idempotencyKey);
    }

    @Override
    @Transactional
    public void saveIfEligible(
            String username,
            String idempotencyKey,
            int httpStatus,
            String contentType,
            String responseBody
    ) {
        if (httpStatus >= 500) {
            log.info("Skipping idempotency persistence for 5xx response (status={}, user={})",
                    httpStatus, username);
            return;
        }

        IdempotencyRecord record = IdempotencyRecord.builder()
                .username(username)
                .idempotencyKey(idempotencyKey)
                .httpStatus(httpStatus)
                .contentType(contentType)
                .responseBody(responseBody != null ? responseBody : "")
                .build();

        try {
            repository.saveAndFlush(record);
        } catch (DataIntegrityViolationException ex) {
            log.warn("Idempotency record already persisted concurrently for user='{}', key='{}'",
                    username, idempotencyKey);
        }
    }
}