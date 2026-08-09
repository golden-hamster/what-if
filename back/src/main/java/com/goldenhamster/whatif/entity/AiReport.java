package com.goldenhamster.whatif.entity;

import com.goldenhamster.whatif.dto.ai.AiReportContent;
import com.goldenhamster.whatif.dto.ai.AiTradeEvaluationContent;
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
import java.util.Map;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.LastModifiedDate;

@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Getter
@Table(name = "ai_reports")
@Entity
public class AiReport extends BaseEntity {

    public static final int CURRENT_SCHEMA_VERSION = 1;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "simulation_id", nullable = false)
    private Simulation simulation;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AiReportStatus status;

    private Integer schemaVersion;

    @Column(length = 500)
    private String overallHeadline;

    @Column(columnDefinition = "TEXT")
    private String overallAssessment;

    @Column(columnDefinition = "TEXT")
    private String tradingPatternAnalysis;

    @Column(columnDefinition = "TEXT")
    private String failureReason;

    private LocalDateTime completedAt;

    @LastModifiedDate
    @Column(nullable = false)
    private LocalDateTime updatedAt;

    @OneToMany(mappedBy = "aiReport", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<AiTradeEvaluation> tradeEvaluations = new ArrayList<>();

    @OneToMany(mappedBy = "aiReport", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<AiReportCitation> citations = new ArrayList<>();

    private AiReport(Simulation simulation, AiReportStatus status, String failureReason) {
        this.simulation = Objects.requireNonNull(simulation);
        this.status = Objects.requireNonNull(status);
        this.failureReason = failureReason;
    }

    public static AiReport pending(Simulation simulation) {
        return new AiReport(simulation, AiReportStatus.PENDING, null);
    }

    public static AiReport failed(Simulation simulation, String failureReason) {
        return new AiReport(simulation, AiReportStatus.FAILED, Objects.requireNonNull(failureReason));
    }

    public void complete(
            AiReportContent content,
            Map<Integer, Position> positionsByTradeNumber,
            LocalDateTime completedAt
    ) {
        this.status = AiReportStatus.COMPLETED;
        this.schemaVersion = CURRENT_SCHEMA_VERSION;
        this.overallHeadline = content.overallHeadline();
        this.overallAssessment = content.overallAssessment();
        this.tradingPatternAnalysis = content.tradingPatternAnalysis();
        this.failureReason = null;
        this.completedAt = Objects.requireNonNull(completedAt);
        this.tradeEvaluations.clear();
        content.tradeEvaluations().forEach(evaluation -> addTradeEvaluation(
                evaluation,
                Objects.requireNonNull(positionsByTradeNumber.get(evaluation.tradeNumber()))
        ));
    }

    private void addTradeEvaluation(AiTradeEvaluationContent content, Position position) {
        tradeEvaluations.add(AiTradeEvaluation.create(
                this,
                position,
                content.tradeNumber(),
                content.oneLineAssessment(),
                content.assessment(),
                content.referenceBasis(),
                content.marketEventTitle(),
                content.marketEventContext()
        ));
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
        citations.add(AiReportCitation.create(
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
        this.status = AiReportStatus.FAILED;
        clearContent();
        this.failureReason = Objects.requireNonNull(failureReason);
    }

    public void startGeneration() {
        this.status = AiReportStatus.PENDING;
        clearContent();
        this.failureReason = null;
    }

    private void clearContent() {
        this.schemaVersion = null;
        this.overallHeadline = null;
        this.overallAssessment = null;
        this.tradingPatternAnalysis = null;
        this.completedAt = null;
        tradeEvaluations.clear();
        citations.clear();
    }

    public boolean isPending() {
        return status == AiReportStatus.PENDING;
    }

    public boolean isCompleted() {
        return status == AiReportStatus.COMPLETED;
    }
}
