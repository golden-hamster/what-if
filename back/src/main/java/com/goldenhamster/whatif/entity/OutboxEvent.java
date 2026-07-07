package com.goldenhamster.whatif.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Getter
@Table(name = "outbox_events")
@Entity
public class OutboxEvent extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 50)
    private OutboxEventType eventType;

    @Column(nullable = false, length = 50)
    private String aggregateType;

    @Column(nullable = false)
    private Long aggregateId;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String payload;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OutboxEventStatus status;

    @Column(nullable = false)
    private int retryCount;

    @Column(nullable = false)
    private LocalDateTime nextRetryAt;

    private LocalDateTime processingStartedAt;

    private LocalDateTime processedAt;

    @Column(columnDefinition = "TEXT")
    private String failureReason;

    private OutboxEvent(
            OutboxEventType eventType,
            String aggregateType,
            Long aggregateId,
            String payload,
            LocalDateTime nextRetryAt
    ) {
        this.eventType = Objects.requireNonNull(eventType);
        this.aggregateType = Objects.requireNonNull(aggregateType);
        this.aggregateId = Objects.requireNonNull(aggregateId);
        this.payload = Objects.requireNonNull(payload);
        this.status = OutboxEventStatus.PENDING;
        this.retryCount = 0;
        this.nextRetryAt = Objects.requireNonNull(nextRetryAt);
    }

    public static OutboxEvent create(
            OutboxEventType eventType,
            String aggregateType,
            Long aggregateId,
            String payload,
            LocalDateTime nextRetryAt
    ) {
        return new OutboxEvent(eventType, aggregateType, aggregateId, payload, nextRetryAt);
    }

    public void claim(LocalDateTime processingStartedAt) {
        this.status = OutboxEventStatus.PROCESSING;
        this.processingStartedAt = Objects.requireNonNull(processingStartedAt);
        this.failureReason = null;
    }

    public void complete(LocalDateTime processedAt) {
        this.status = OutboxEventStatus.COMPLETED;
        this.processedAt = Objects.requireNonNull(processedAt);
        this.failureReason = null;
    }

    public void retry(String failureReason, LocalDateTime nextRetryAt) {
        this.status = OutboxEventStatus.PENDING;
        this.retryCount++;
        this.nextRetryAt = Objects.requireNonNull(nextRetryAt);
        this.processingStartedAt = null;
        this.failureReason = Objects.requireNonNull(failureReason);
    }

    public void postpone(String failureReason, LocalDateTime nextRetryAt) {
        this.status = OutboxEventStatus.PENDING;
        this.nextRetryAt = Objects.requireNonNull(nextRetryAt);
        this.processingStartedAt = null;
        this.failureReason = Objects.requireNonNull(failureReason);
    }

    public void fail(String failureReason, LocalDateTime failedAt) {
        this.status = OutboxEventStatus.FAILED;
        this.retryCount++;
        this.processedAt = Objects.requireNonNull(failedAt);
        this.failureReason = Objects.requireNonNull(failureReason);
    }

    public boolean isProcessing() {
        return status == OutboxEventStatus.PROCESSING;
    }
}
