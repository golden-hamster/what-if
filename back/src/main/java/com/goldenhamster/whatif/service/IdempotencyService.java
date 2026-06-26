package com.goldenhamster.whatif.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.goldenhamster.whatif.dto.ApiResponse;
import com.goldenhamster.whatif.entity.IdempotencyKey;
import com.goldenhamster.whatif.entity.IdempotencyOperation;
import com.goldenhamster.whatif.exception.idempotency.IdempotencyKeyConflictException;
import com.goldenhamster.whatif.exception.idempotency.IdempotencyRequestProcessingException;
import com.goldenhamster.whatif.exception.idempotency.IdempotencyResponseReadException;
import com.goldenhamster.whatif.exception.idempotency.IdempotencyResponseWriteException;
import com.goldenhamster.whatif.exception.idempotency.InvalidIdempotencyKeyException;
import com.goldenhamster.whatif.exception.idempotency.MissingIdempotencyKeyException;
import com.goldenhamster.whatif.repository.IdempotencyKeyCommandRepository;
import com.goldenhamster.whatif.repository.IdempotencyKeyRepository;
import java.util.Map;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class IdempotencyService {

    private static final int MAX_KEY_LENGTH = 255;

    private final IdempotencyKeyRepository idempotencyKeyRepository;
    private final IdempotencyKeyCommandRepository idempotencyKeyCommandRepository;
    private final IdempotencyRequestHashService requestHashService;
    private final ObjectMapper objectMapper;

    @Transactional
    public <T> ResponseEntity<ApiResponse<T>> execute(
            Long userId,
            String idempotencyKey,
            IdempotencyOperation operation,
            Map<String, ?> payload,
            Supplier<ResponseEntity<ApiResponse<T>>> command
    ) {
        String normalizedKey = normalizeKey(idempotencyKey);
        String requestHash = requestHashService.generate(operation, payload);

        if (!idempotencyKeyCommandRepository.insertProcessing(userId, normalizedKey, operation, requestHash)) {
            return replayOrReject(userId, normalizedKey, requestHash);
        }

        ResponseEntity<ApiResponse<T>> response = command.get();
        IdempotencyKey savedKey = idempotencyKeyRepository
                .findByUserIdAndIdempotencyKey(userId, normalizedKey)
                .orElseThrow(IdempotencyRequestProcessingException::new);
        savedKey.complete(response.getStatusCode().value(), writeResponse(response.getBody()));

        return response;
    }

    private String normalizeKey(String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new MissingIdempotencyKeyException();
        }

        String normalized = idempotencyKey.trim();
        if (normalized.length() > MAX_KEY_LENGTH) {
            throw new InvalidIdempotencyKeyException("Idempotency-Key는 255자 이하여야 합니다.");
        }
        return normalized;
    }

    private <T> ResponseEntity<ApiResponse<T>> replayOrReject(
            Long userId,
            String idempotencyKey,
            String requestHash
    ) {
        IdempotencyKey savedKey = idempotencyKeyRepository
                .findByUserIdAndIdempotencyKey(userId, idempotencyKey)
                .orElseThrow(IdempotencyRequestProcessingException::new);
        if (!savedKey.hasSameRequestHash(requestHash)) {
            throw new IdempotencyKeyConflictException();
        }
        if (savedKey.isProcessing()) {
            throw new IdempotencyRequestProcessingException();
        }
        return replay(savedKey);
    }

    @SuppressWarnings("unchecked")
    private <T> ResponseEntity<ApiResponse<T>> replay(IdempotencyKey savedKey) {
        try {
            ApiResponse<?> response = objectMapper.readValue(savedKey.getResponseBody(), ApiResponse.class);
            return ResponseEntity
                    .status(savedKey.getResponseStatus())
                    .body((ApiResponse<T>) response);
        } catch (JsonProcessingException exception) {
            throw new IdempotencyResponseReadException(exception);
        }
    }

    private String writeResponse(ApiResponse<?> response) {
        try {
            return objectMapper.writeValueAsString(response);
        } catch (JsonProcessingException exception) {
            throw new IdempotencyResponseWriteException(exception);
        }
    }
}
