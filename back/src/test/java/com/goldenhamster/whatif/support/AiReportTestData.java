package com.goldenhamster.whatif.support;

import com.goldenhamster.whatif.dto.ai.AiReportCitation;
import com.goldenhamster.whatif.dto.ai.AiReportContent;
import com.goldenhamster.whatif.dto.ai.AiReportResult;
import com.goldenhamster.whatif.entity.AiReport;
import com.goldenhamster.whatif.entity.Simulation;
import java.time.LocalDateTime;
import java.util.List;

public final class AiReportTestData {

    private AiReportTestData() {
    }

    public static AiReportResult result(String assessment) {
        return result(assessment, List.of());
    }

    public static AiReportResult result(String assessment, List<AiReportCitation> citations) {
        return new AiReportResult(content(assessment), citations);
    }

    public static AiReport completedReport(
            Simulation simulation,
            String assessment,
            LocalDateTime completedAt
    ) {
        AiReport report = AiReport.pending(simulation);
        report.complete(content(assessment), java.util.Map.of(), completedAt);
        return report;
    }

    private static AiReportContent content(String assessment) {
        return new AiReportContent(assessment, assessment, assessment, List.of());
    }
}
