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
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Getter
@Table(name = "ai_summary_citations")
@Entity
public class AiSummaryCitation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ai_summary_id", nullable = false)
    private AiSummary aiSummary;

    @Column(nullable = false, length = 255)
    private String fileId;

    @Column(length = 500)
    private String filename;

    @Column(length = 500)
    private String title;

    @Column(length = 255)
    private String publisher;

    @Column(length = 2048)
    private String sourceUrl;

    @Column(length = 50)
    private String documentType;

    private LocalDateTime publishedAt;

    @Column(length = 20)
    private String language;

    private AiSummaryCitation(
            AiSummary aiSummary,
            String fileId,
            String filename,
            String title,
            String publisher,
            String sourceUrl,
            String documentType,
            LocalDateTime publishedAt,
            String language
    ) {
        this.aiSummary = aiSummary;
        this.fileId = fileId;
        this.filename = filename;
        this.title = title;
        this.publisher = publisher;
        this.sourceUrl = sourceUrl;
        this.documentType = documentType;
        this.publishedAt = publishedAt;
        this.language = language;
    }

    static AiSummaryCitation create(
            AiSummary aiSummary,
            String fileId,
            String filename,
            String title,
            String publisher,
            String sourceUrl,
            String documentType,
            LocalDateTime publishedAt,
            String language
    ) {
        return new AiSummaryCitation(
                aiSummary,
                fileId,
                filename,
                title,
                publisher,
                sourceUrl,
                documentType,
                publishedAt,
                language
        );
    }
}
