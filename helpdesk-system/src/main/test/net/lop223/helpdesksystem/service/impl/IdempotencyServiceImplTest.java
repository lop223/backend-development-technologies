package net.lop223.helpdesksystem.service.impl;

import net.lop223.helpdesksystem.entity.IdempotencyRecord;
import net.lop223.helpdesksystem.repository.IdempotencyRecordRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class IdempotencyServiceImplTest {

    @Mock
    private IdempotencyRecordRepository repository;

    @InjectMocks
    private IdempotencyServiceImpl service;

    @Test
    @DisplayName("findExisting: делегує пошук за username та idempotencyKey")
    void findExisting_delegatesToRepository() {
        IdempotencyRecord record = IdempotencyRecord.builder()
                .username("user1")
                .idempotencyKey("key-1")
                .httpStatus(201)
                .contentType("application/json")
                .responseBody("{\"id\":1}")
                .build();
        when(repository.findByUsernameAndIdempotencyKey("user1", "key-1"))
                .thenReturn(Optional.of(record));

        Optional<IdempotencyRecord> result = service.findExisting("user1", "key-1");

        assertTrue(result.isPresent());
        assertEquals(201, result.get().getHttpStatus());
    }

    @Test
    @DisplayName("saveIfEligible: зберігає успішну або 4xx відповідь")
    void saveIfEligible_non5xx_savesRecord() {
        service.saveIfEligible("user1", "key-1", 201, "application/json", "{\"id\":42}");

        ArgumentCaptor<IdempotencyRecord> captor = ArgumentCaptor.forClass(IdempotencyRecord.class);
        verify(repository).saveAndFlush(captor.capture());
        IdempotencyRecord saved = captor.getValue();
        assertEquals("user1", saved.getUsername());
        assertEquals("key-1", saved.getIdempotencyKey());
        assertEquals(201, saved.getHttpStatus());
        assertEquals("application/json", saved.getContentType());
        assertEquals("{\"id\":42}", saved.getResponseBody());
    }

    @Test
    @DisplayName("saveIfEligible: не зберігає відповіді зі статусом 5xx")
    void saveIfEligible_5xxStatus_skipsPersistence() {
        service.saveIfEligible("user1", "key-503", 503, "application/json", "{\"status\":503}");

        verifyNoInteractions(repository);
    }

    @Test
    @DisplayName("saveIfEligible: ігнорує DataIntegrityViolationException при конкурентному дублюванні")
    void saveIfEligible_concurrentInsert_doesNotThrow() {
        when(repository.saveAndFlush(any()))
                .thenThrow(new DataIntegrityViolationException("duplicate key"));

        assertDoesNotThrow(() ->
                service.saveIfEligible("user1", "key-dup", 201, "application/json", "{\"id\":10}")
        );
    }
}