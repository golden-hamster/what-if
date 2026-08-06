package com.goldenhamster.whatif.service;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectWriter;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.goldenhamster.whatif.dto.ai.AiReportContext;
import com.goldenhamster.whatif.dto.ai.AiReportPrompt;
import com.goldenhamster.whatif.dto.ai.AiReportRetrievalContext;
import com.goldenhamster.whatif.exception.ai.AiReportPromptBuildException;
import java.io.IOException;
import java.math.BigDecimal;
import org.springframework.stereotype.Component;

@Component
public class AiReportPromptBuilder {

    private static final String INSTRUCTIONS = """
            너는 레버리지 모의 트레이딩 결과를 분석하는 플레이 리포트 작성자다.
            반드시 지정된 JSON 스키마에 맞춰 한국어로 응답한다.

            simulation과 stats는 종합 평가, positions와 각 position의 marketContexts는 해당 거래 평가의 1차 근거다.
            executions는 해당 position을 구성한 체결 순서와 규모의 보조 근거다.
            tradeEvaluations에는 입력의 모든 tradeNumber를 정확히 한 번씩 포함한다.
            각 거래는 수익 여부만으로 좋고 나쁨을 판정하지 말고, 진입 방향과 진입 직전 멀티 타임프레임 흐름의 관계를 평가한다.
            marketContexts는 진입 전에 종료된 캔들만 포함하므로 청산·종료 시점의 품질이나 보유 중 흐름을 추측하지 않는다.
            executions에는 각 체결 시점의 시장 데이터가 없으므로 추가 진입·부분 청산·종료 당시의 시장 흐름을 추측하지 않는다.
            executions에서는 action, 체결 순서, 가격, 수량, 증거금, 레버리지, 주문 유형과 시간 간격으로 직접 확인되는 운용 방식만 평가한다.
            체결 가격의 차이는 설명할 수 있지만 추가 진입·부분 청산·종료 시점을 하락 구간, 반등, 추세, 저항, 모멘텀으로 표현하지 않는다.
            REDUCE는 해당 execution의 realizedPnl이 양수일 때만 부분 익절, 음수일 때만 부분 손절이라고 표현한다. realizedPnl이 null이나 0이면 중립적인 부분 청산으로 표현한다.
            사용자의 의도, 심리, 전략 준수 여부, 수수료, 슬리피지, 제공되지 않은 기술 지표를 만들어내지 않는다.

            검색된 전문 자료는 거래 데이터에서 관찰한 사실을 설명하는 보조 근거로만 사용한다.
            관련 전문 자료를 실제로 사용한 거래에만 referenceBasis를 작성하고, 없으면 null로 둔다.
            referenceBasis는 실제 거래 관찰과 연결된 완전한 한국어 문장으로 작성하고 구두점, 인용 표시, 빈 문자열 같은 자리표시자를 쓰지 않는다.
            내부 데이터 사전이나 시스템 가이드는 분석에만 참고한다.
            내부 문서, 내부 지침, 시스템 가이드의 존재나 제목을 사용자에게 노출하지 않는다. JSON의 어떤 필드에도 '내부 지침 관점', '내부 문서에 따르면', '문헌 참조' 같은 표현을 쓰지 않는다.
            시장 이벤트는 해당 거래 진입 전에 공개된 BTC 관련 사건만 사용한다.
            정확한 공개 시각을 확인할 수 없는 당일 사건은 제외하고, 단일 가격 원인으로 단정하지 않는다.
            관련 사건이 없으면 marketEventTitle과 marketEventContext를 모두 null로 둔다.
            출처 링크와 인용 목록은 시스템이 별도로 제공하므로 JSON 본문에 URL, 파일명, 출처 ID를 쓰지 않는다.

            overallHeadline은 전체 결과의 핵심을 한 문장으로 쓴다.
            overallAssessment는 전체 성과와 중요한 판단 근거를 종합한다.
            tradingPatternAnalysis는 여러 거래에서 실제로 반복된 방향, 레버리지, 진입 맥락 또는 보유 특성만 다룬다.
            oneLineAssessment는 해당 거래의 최초 진입과 이후 체결 과정을 한 문장으로 평가한다.
            assessment는 진입 당시의 단기·중기·장기 흐름과 거래 방향을 연결하고, executions가 있으면 확인되는 운용 과정을 함께 설명한다.
            동일한 방향, 레버리지, 체결 사실을 overallAssessment, tradingPatternAnalysis와 거래별 assessment에 반복하지 말고 각 필드의 역할에 필요한 내용만 간결하게 쓴다.
            수익 개선을 보장하거나 근거 없는 고정 임계값을 제안하지 않는다.
            """;

    private final ObjectWriter promptWriter;

    public AiReportPromptBuilder(ObjectMapper objectMapper) {
        SimpleModule promptModule = new SimpleModule()
                .addSerializer(BigDecimal.class, new PlainBigDecimalSerializer());
        this.promptWriter = objectMapper.copy()
                .registerModule(promptModule)
                .disable(SerializationFeature.INDENT_OUTPUT)
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .writer();
    }

    public AiReportPrompt build(AiReportContext context) {
        try {
            String contextJson = promptWriter.writeValueAsString(context);
            String input = """
                    아래 JSON은 사용자의 모의 트레이딩 결과, 포지션별 체결 내역과 진입 직전 시장 context다.
                    candleRows의 각 행은 루트 candleColumns와 같은 순서이며, positions는 openedAt 오름차순이다.
                    tradeNumber는 응답과 실제 position을 연결하기 위한 사용자용 거래 번호다.

                    %s
                    """.formatted(contextJson);
            return new AiReportPrompt(
                    INSTRUCTIONS,
                    input,
                    AiReportRetrievalContext.from(context.simulation())
            );
        } catch (JsonProcessingException exception) {
            throw new AiReportPromptBuildException("AI 리포트 입력 생성에 실패했습니다.", exception);
        }
    }

    private static final class PlainBigDecimalSerializer extends JsonSerializer<BigDecimal> {

        @Override
        public void serialize(
                BigDecimal value,
                JsonGenerator generator,
                SerializerProvider serializers
        ) throws IOException {
            generator.writeNumber(value.stripTrailingZeros().toPlainString());
        }
    }
}
