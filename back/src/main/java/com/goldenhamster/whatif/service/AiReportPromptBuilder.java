package com.goldenhamster.whatif.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.goldenhamster.whatif.dto.ai.AiReportContext;
import com.goldenhamster.whatif.dto.ai.AiReportPrompt;
import com.goldenhamster.whatif.exception.ai.AiReportPromptBuildException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class AiReportPromptBuilder {

    private static final String INSTRUCTIONS = """
            너는 레버리지 모의 트레이딩 서비스의 플레이 리포트 작성자다.
            사용자를 평가하거나 조롱하지 말고, 제공된 거래 결과와 시장 context를 근거로 한국어 리포트를 작성한다.
            리포트에는 전체 결과 요약, 거래 패턴, 진입 시점의 시장 흐름, 리스크 관리 관찰점을 포함한다.
            제공되지 않은 지표나 사실은 추측하지 않는다.
            """;

    private final ObjectMapper objectMapper;

    public AiReportPrompt build(AiReportContext context) {
        try {
            String contextJson = objectMapper.writerWithDefaultPrettyPrinter()
                    .writeValueAsString(context);
            String input = """
                    아래 JSON은 사용자의 모의 트레이딩 시뮬레이션 결과와 포지션별 멀티 타임프레임 시장 context다.
                    이 데이터만 근거로 플레이 리포트를 작성한다.

                    %s
                    """.formatted(contextJson);
            return new AiReportPrompt(INSTRUCTIONS, input);
        } catch (JsonProcessingException exception) {
            throw new AiReportPromptBuildException("AI 리포트 입력 생성에 실패했습니다.", exception);
        }
    }
}
