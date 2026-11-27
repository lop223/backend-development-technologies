package net.lop223.helpdesksystem.service;

import net.lop223.helpdesksystem.entity.IdempotencyRecord;

import java.util.Optional;

public interface IdempotencyService {
    Optional<IdempotencyRecord> findExisting(String username, String idempotencyKey);

    void saveIfEligible(
            String username,
            String idempotencyKey,
            int httpStatus,
            String contentType,
            String responseBody
    );
}