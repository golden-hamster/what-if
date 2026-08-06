package com.goldenhamster.whatif.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Getter
@Table(name = "ai_summaries")
@Entity
public class AiSummary extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "simulation_id", nullable = false)
    private Simulation simulation;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AiSummaryStatus status;

    @Column(columnDefinition = "TEXT")
    private String summary;

    @Column(columnDefinition = "TEXT")
    private String failureReason;

    private LocalDateTime completedAt;

    @OneToMany(mappedBy = "aiSummary", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<AiSummaryCitation> citations = new ArrayList<>();

    private AiSummary(
            Simulation simulation,
            AiSummaryStatus status,
            String summary,
            String failureReason,
            LocalDateTime completedAt
    ) {
        this.simulation = Objects.requireNonNull(simulation);
        this.status = Objects.requireNonNull(status);
        this.summary = summary;
        this.failureReason = failureReason;
        this.completedAt = completedAt;
    }

    public static AiSummary pending(Simulation simulation) {
        return new AiSummary(
                simulation,
                AiSummaryStatus.PENDING,
                null,
                null,
                null
        );
    }

    public static AiSummary completed(Simulation simulation, String summary, LocalDateTime completedAt) {
        return new AiSummary(
                simulation,
                AiSummaryStatus.COMPLETED,
                Objects.requireNonNull(summary),
                null,
                Objects.requireNonNull(completedAt)
        );
    }

    public static AiSummary failed(Simulation simulation, String failureReason) {
        return new AiSummary(
                simulation,
                AiSummaryStatus.FAILED,
                null,
                Objects.requireNonNull(failureReason),
                null
        );
    }

    public void complete(String summary, LocalDateTime completedAt) {
        this.status = AiSummaryStatus.COMPLETED;
        this.summary = Objects.requireNonNull(summary);
        this.failureReason = null;
        this.completedAt = Objects.requireNonNull(completedAt);
    }

    public void clearCitations() {
        citations.clear();
    }

    public void addCitation(
            String fileId,
            String filename,
            String title,
            String publisher,
            String sourceUrl,
            String documentType,
            LocalDateTime publishedAt,
            String language
    ) {
        citations.add(AiSummaryCitation.create(
                this,
                Objects.requireNonNull(fileId),
                filename,
                title,
                publisher,
                sourceUrl,
                documentType,
                publishedAt,
                language
        ));
    }

    public void fail(String failureReason) {
        this.status = AiSummaryStatus.FAILED;
        this.summary = null;
        this.failureReason = Objects.requireNonNull(failureReason);
        this.completedAt = null;
        citations.clear();
    }

    public void startGeneration() {
        this.status = AiSummaryStatus.PENDING;
        this.summary = null;
        this.failureReason = null;
        this.completedAt = null;
        citations.clear();
    }

    public boolean isPending() {
        return status == AiSummaryStatus.PENDING;
    }

    public boolean isCompleted() {
        return status == AiSummaryStatus.COMPLETED;
    }

}
