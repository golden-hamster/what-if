package com.goldenhamster.whatif.repository;

import com.goldenhamster.whatif.entity.OutboxEvent;
import com.goldenhamster.whatif.entity.OutboxEventStatus;
import com.goldenhamster.whatif.entity.OutboxEventType;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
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

    boolean existsByStatusAndNextRetryAtLessThanEqual(
            OutboxEventStatus status,
            LocalDateTime now
    );

    boolean existsByStatusAndProcessingStartedAtLessThanEqual(
            OutboxEventStatus status,
            LocalDateTime processingTimeoutThreshold
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = LOCK_TIMEOUT_MILLIS))
    @Query("select e from OutboxEvent e where e.id = :eventId")
    Optional<OutboxEvent> findByIdForUpdate(@Param("eventId") Long eventId);

    @Query(value = """
            select /*+ INDEX(e idx_outbox_events_status_next_retry_at) */ e.*
              from outbox_events e
             where e.status = :pendingStatus
               and e.next_retry_at <= :now
             order by e.next_retry_at asc, e.id asc
             limit :limit
             for update skip locked
            """, nativeQuery = true)
    List<OutboxEvent> findPendingEvents(
            @Param("pendingStatus") String pendingStatus,
            @Param("now") LocalDateTime now,
            @Param("limit") int limit
    );

    @Query(value = """
            select /*+ INDEX(e idx_outbox_events_status_processing_started_at) */ e.*
              from outbox_events e
             where e.status = :processingStatus
               and e.processing_started_at <= :processingTimeoutThreshold
             order by e.processing_started_at asc, e.id asc
             limit :limit
             for update skip locked
            """, nativeQuery = true)
    List<OutboxEvent> findStaleProcessingEvents(
            @Param("processingStatus") String processingStatus,
            @Param("processingTimeoutThreshold") LocalDateTime processingTimeoutThreshold,
            @Param("limit") int limit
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
                   e.processingStartedAt = null
             where e.id = :eventId
               and e.status = :processingStatus
               and e.fencingToken = :fencingToken
            """)
    int releaseIfOwned(
            @Param("eventId") Long eventId,
            @Param("fencingToken") long fencingToken,
            @Param("processingStatus") OutboxEventStatus processingStatus,
            @Param("pendingStatus") OutboxEventStatus pendingStatus
    );

}
