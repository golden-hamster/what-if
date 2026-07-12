package com.goldenhamster.whatif.repository;

import com.goldenhamster.whatif.entity.OutboxEvent;
import com.goldenhamster.whatif.entity.OutboxEventStatus;
import com.goldenhamster.whatif.entity.OutboxEventType;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, Long> {

    String LOCK_TIMEOUT_MILLIS = "3000";

    Optional<OutboxEvent> findByEventTypeAndAggregateTypeAndAggregateId(
            OutboxEventType eventType,
            String aggregateType,
            Long aggregateId
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = LOCK_TIMEOUT_MILLIS))
    @Query("""
            select e
            from OutboxEvent e
            where (
                    (e.status = :pendingStatus and e.nextRetryAt <= :now)
                    or (e.status = :processingStatus and e.processingStartedAt <= :processingTimeoutThreshold)
                  )
              and e.id not in :excludedEventIds
            order by e.createdAt asc, e.id asc
            """)
    List<OutboxEvent> findProcessableEvents(
            @Param("pendingStatus") OutboxEventStatus pendingStatus,
            @Param("processingStatus") OutboxEventStatus processingStatus,
            @Param("now") LocalDateTime now,
            @Param("processingTimeoutThreshold") LocalDateTime processingTimeoutThreshold,
            @Param("excludedEventIds") List<Long> excludedEventIds,
            Pageable pageable
    );
}
