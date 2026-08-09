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
import java.net.URI;
import java.time.LocalDateTime;
import java.util.Locale;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Getter
@Table(name = "ai_report_citations")
@Entity
public class AiReportCitation {

    private static final String WHATIF_GITHUB_HOST = "github.com";
    private static final String WHATIF_GITHUB_PATH = "/golden-hamster/whatif";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ai_report_id", nullable = false)
    private AiReport aiReport;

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

    private AiReportCitation(
            AiReport aiReport,
            String fileId,
            String filename,
            String title,
            String publisher,
            String sourceUrl,
            String documentType,
            LocalDateTime publishedAt,
            String language
    ) {
        this.aiReport = aiReport;
        this.fileId = fileId;
        this.filename = filename;
        this.title = title;
        this.publisher = publisher;
        this.sourceUrl = sourceUrl;
        this.documentType = documentType;
        this.publishedAt = publishedAt;
        this.language = language;
    }

    static AiReportCitation create(
            AiReport aiReport,
            String fileId,
            String filename,
            String title,
            String publisher,
            String sourceUrl,
            String documentType,
            LocalDateTime publishedAt,
            String language
    ) {
        return new AiReportCitation(
                aiReport,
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

    public String getPublicSourceUrl() {
        if (sourceUrl == null || sourceUrl.isBlank()) {
            return null;
        }

        try {
            URI uri = URI.create(sourceUrl.trim());
            String scheme = uri.getScheme();
            String host = uri.getHost();
            String path = uri.getPath();
            if (!("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))) {
                return null;
            }
            if (isWhatIfRepositoryUrl(host, path)) {
                return null;
            }
            return uri.toString();
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    public boolean isContentAvailable() {
        return !"internal".equalsIgnoreCase(documentType == null ? "" : documentType.trim())
                && filename != null
                && filename.toLowerCase(Locale.ROOT).endsWith(".md")
                && getPublicSourceUrl() == null;
    }

    private boolean isWhatIfRepositoryUrl(String host, String path) {
        if (host == null || path == null) {
            return false;
        }

        String normalizedHost = host.toLowerCase(Locale.ROOT);
        String normalizedPath = path.toLowerCase(Locale.ROOT);
        boolean githubHost = WHATIF_GITHUB_HOST.equals(normalizedHost)
                || normalizedHost.endsWith("." + WHATIF_GITHUB_HOST);
        return githubHost
                && (WHATIF_GITHUB_PATH.equals(normalizedPath)
                || normalizedPath.startsWith(WHATIF_GITHUB_PATH + "/"));
    }
}
