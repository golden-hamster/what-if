package com.goldenhamster.whatif.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.Objects;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.LastModifiedDate;

@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Getter
@Table(name = "ai_trade_evaluations")
@Entity
public class AiTradeEvaluation extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ai_report_id", nullable = false)
    private AiReport aiReport;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "position_id", nullable = false)
    private Position position;

    @Column(nullable = false)
    private Integer tradeNumber;

    @Column(nullable = false, length = 500)
    private String oneLineAssessment;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String assessment;

    @Column(columnDefinition = "TEXT")
    private String referenceBasis;

    @Column(length = 500)
    private String marketEventTitle;

    @Column(columnDefinition = "TEXT")
    private String marketEventContext;

    @LastModifiedDate
    @Column(nullable = false)
    private LocalDateTime updatedAt;

    static AiTradeEvaluation create(
            AiReport aiReport,
            Position position,
            int tradeNumber,
            String oneLineAssessment,
            String assessment,
            String referenceBasis,
            String marketEventTitle,
            String marketEventContext
    ) {
        AiTradeEvaluation evaluation = new AiTradeEvaluation();
        evaluation.aiReport = Objects.requireNonNull(aiReport);
        evaluation.position = Objects.requireNonNull(position);
        evaluation.tradeNumber = tradeNumber;
        evaluation.oneLineAssessment = Objects.requireNonNull(oneLineAssessment);
        evaluation.assessment = Objects.requireNonNull(assessment);
        evaluation.referenceBasis = referenceBasis;
        evaluation.marketEventTitle = marketEventTitle;
        evaluation.marketEventContext = marketEventContext;
        return evaluation;
    }
}
