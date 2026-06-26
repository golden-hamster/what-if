package com.goldenhamster.whatif.repository;

import com.goldenhamster.whatif.entity.IdempotencyOperation;
import com.goldenhamster.whatif.entity.IdempotencyStatus;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class IdempotencyKeyCommandRepository {

    private final JdbcTemplate jdbcTemplate;

    public boolean insertProcessing(
            Long userId,
            String idempotencyKey,
            IdempotencyOperation operation,
            String requestHash
    ) {
        try {
            jdbcTemplate.update(
                    """
                            insert into idempotency_keys (
                                user_id,
                                idempotency_key,
                                operation,
                                request_hash,
                                status,
                                created_at
                            ) values (?, ?, ?, ?, ?, ?)
                            """,
                    userId,
                    idempotencyKey,
                    operation.name(),
                    requestHash,
                    IdempotencyStatus.PROCESSING.name(),
                    Timestamp.valueOf(LocalDateTime.now())
            );
            return true;
        } catch (DuplicateKeyException exception) {
            return false;
        }
    }
}

