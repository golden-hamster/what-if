package com.goldenhamster.whatif.service;

import com.goldenhamster.whatif.client.OpenAiSourceFileClient;
import com.goldenhamster.whatif.dto.ai.response.AiReportSourceContentResponse;
import java.util.Arrays;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AiReportSourceService {

    private static final Pattern FRONT_MATTER_PROPERTY = Pattern.compile("[A-Za-z0-9_-]+\\s*:.*");

    private final AiReportService aiReportService;
    private final OpenAiSourceFileClient openAiSourceFileClient;

    public AiReportSourceContentResponse getContent(Long userId, Long simulationId, String fileId) {
        AiReportSourceTarget target = aiReportService.getSourceTarget(userId, simulationId, fileId);
        String content = stripFrontMatter(openAiSourceFileClient.getContent(target.fileId()));
        return new AiReportSourceContentResponse(
                target.fileId(),
                target.filename(),
                target.title(),
                content
        );
    }

    private String stripFrontMatter(String content) {
        String normalized = content.startsWith("\uFEFF") ? content.substring(1) : content;
        String[] lines = normalized.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
        if (lines.length < 3 || !"---".equals(lines[0].trim())) {
            return content;
        }

        int closingDelimiter = -1;
        boolean hasMetadataProperty = false;
        for (int index = 1; index < lines.length; index++) {
            if ("---".equals(lines[index].trim())) {
                closingDelimiter = index;
                break;
            }
            if (FRONT_MATTER_PROPERTY.matcher(lines[index]).matches()) {
                hasMetadataProperty = true;
            }
        }
        if (closingDelimiter < 0 || !hasMetadataProperty) {
            return content;
        }

        int bodyStart = closingDelimiter + 1;
        while (bodyStart < lines.length && lines[bodyStart].isBlank()) {
            bodyStart++;
        }
        return String.join("\n", Arrays.copyOfRange(lines, bodyStart, lines.length));
    }
}
