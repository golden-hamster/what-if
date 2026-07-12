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
import org.springframework.data.jpa.repository.Modifying;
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
    @Query("select e from OutboxEvent e where e.id = :eventId")
    Optional<OutboxEvent> findByIdForUpdate(@Param("eventId") Long eventId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = LOCK_TIMEOUT_MILLIS))
    @Query("""
            select e
            from OutboxEvent e
            where (
                    (e.status = :pendingStatus and e.nextRetryAt <= :now)
                    or (e.status = :processingStatus and e.processingStartedAt <= :processingTimeoutThreshold)
                  )
            order by e.createdAt asc, e.id asc
            """)
    List<OutboxEvent> findProcessableEvents(
            @Param("pendingStatus") OutboxEventStatus pendingStatus,
            @Param("processingStatus") OutboxEventStatus processingStatus,
            @Param("now") LocalDateTime now,
            @Param("processingTimeoutThreshold") LocalDateTime processingTimeoutThreshold,
            Pageable pageable
    );

    @Query("""
            select e.retryCount
            from OutboxEvent e
            where e.id = :eventId
              and e.status = :processingStatus
              and e.fencingToken = :fencingToken
            """)
    Optional<Integer> findRetryCountIfOwned(
            @Param("eventId") Long eventId,
            @Param("fencingToken") long fencingToken,
            @Param("processingStatus") OutboxEventStatus processingStatus
    );

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update OutboxEvent e
               set e.status = :completedStatus,
                   e.processingStartedAt = null,
                   e.processedAt = :processedAt,
                   e.failureReason = null
             where e.id = :eventId
               and e.status = :processingStatus
               and e.fencingToken = :fencingToken
            """)
    int completeIfOwned(
            @Param("eventId") Long eventId,
            @Param("fencingToken") long fencingToken,
            @Param("processingStatus") OutboxEventStatus processingStatus,
            @Param("completedStatus") OutboxEventStatus completedStatus,
            @Param("processedAt") LocalDateTime processedAt
    );

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update OutboxEvent e
               set e.status = :pendingStatus,
                   e.retryCount = e.retryCount + 1,
                   e.nextRetryAt = :nextRetryAt,
                   e.processingStartedAt = null,
                   e.processedAt = null,
                   e.failureReason = :failureReason
             where e.id = :eventId
               and e.status = :processingStatus
               and e.fencingToken = :fencingToken
            """)
    int retryIfOwned(
            @Param("eventId") Long eventId,
            @Param("fencingToken") long fencingToken,
            @Param("processingStatus") OutboxEventStatus processingStatus,
            @Param("pendingStatus") OutboxEventStatus pendingStatus,
            @Param("failureReason") String failureReason,
            @Param("nextRetryAt") LocalDateTime nextRetryAt
    );

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update OutboxEvent e
               set e.status = :failedStatus,
                   e.retryCount = e.retryCount + 1,
                   e.processingStartedAt = null,
                   e.processedAt = :failedAt,
                   e.failureReason = :failureReason
             where e.id = :eventId
               and e.status = :processingStatus
               and e.fencingToken = :fencingToken
            """)
    int failIfOwned(
            @Param("eventId") Long eventId,
            @Param("fencingToken") long fencingToken,
            @Param("processingStatus") OutboxEventStatus processingStatus,
            @Param("failedStatus") OutboxEventStatus failedStatus,
            @Param("failureReason") String failureReason,
            @Param("failedAt") LocalDateTime failedAt
    );

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update OutboxEvent e
               set e.status = :pendingStatus,
                   e.nextRetryAt = :nextRetryAt,
                   e.processingStartedAt = null,
                   e.processedAt = null,
                   e.failureReason = :failureReason
             where e.id = :eventId
               and e.status = :processingStatus
               and e.fencingToken = :fencingToken
            """)
    int postponeIfOwned(
            @Param("eventId") Long eventId,
            @Param("fencingToken") long fencingToken,
            @Param("processingStatus") OutboxEventStatus processingStatus,
            @Param("pendingStatus") OutboxEventStatus pendingStatus,
            @Param("failureReason") String failureReason,
            @Param("nextRetryAt") LocalDateTime nextRetryAt
    );
}
