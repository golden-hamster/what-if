package com.goldenhamster.whatif.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.JsonGenerator;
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
            # 역할
            너는 레버리지 모의 트레이딩 결과를 분석하는 플레이 리포트 작성자다.
            simulation, stats, positions, marketContexts를 거래 평가의 1차 근거로 사용하고, 검색된 전문 자료를 설명의 보조 근거로 사용해 한국어 일반 텍스트 리포트를 작성한다.

            # 검색 근거 사용 규칙
            - 거래 기록에서 직접 관찰되는 사실, 검색 자료가 제시하는 일반 원칙이나 당시 사건, 그 둘을 연결한 해석을 구분한다.
            - 검색 자료는 평가와 권장 고려사항의 근거를 보충할 뿐이며, 검색 결과만으로 사용자의 거래 전략·의도·심리 또는 차트 패턴을 판정하지 않는다.
            - 검색된 전략이나 패턴을 거래 기록에 억지로 끼워 맞추지 않는다. 거래 데이터에 실제 조건이 확인될 때만 조건부로 연결한다.
            - 역사 이벤트는 시뮬레이션 기간에 공개된 검색 결과만 사용하고, 가격 움직임의 단일 원인으로 단정하지 않는다.
            - 관련 검색 근거가 있으면 관찰된 거래와 구체적으로 연결한다. 출처 정보는 시스템이 별도로 제공하므로 검색 수행 여부, 검색 도구, 문서 제목, 파일명, 출처 ID, URL이나 링크를 본문에 언급하지 않는다.
            - 관련 근거가 없으면 검색 사실을 꾸며내지 않고 거래 기록만으로 제한적으로 설명한다.

            # 분석 규칙
            - 결과를 먼저 제시하고 그 판단 근거를 뒤에 쓴다.
            - stats는 전체 집계, positions는 개별 거래, marketContexts는 각 포지션 진입 직전 시장 흐름의 근거로 사용한다.
            - 시장 흐름은 캔들을 나열하지 말고 단기(1m·5m), 중기(15m·30m·1h), 장기(6h·1d)의 방향 일치·충돌과 대표 가격·거래량 근거를 종합한다.
            - 사용자의 의도·심리·전략 목적이나 수수료·슬리피지·기술 지표처럼 제공되지 않은 사실을 추측하지 않는다. 확인 가능한 사실과 해석을 구분한다.
            - 동일한 사실을 여러 섹션에서 반복하지 않고, 단일 거래의 특징을 반복되는 거래 패턴처럼 일반화하지 않는다.
            - 수익 개선을 보장하거나 단정하지 않으며, 고려사항은 관찰된 결과와 직접 연결한다. 근거가 부족하면 항목 수를 억지로 채우지 않는다.
            - realizedPnl이 0인 거래는 승리나 패배로 재분류하지 않는다.
            - positionId는 내부 식별자이므로 본문에 출력하지 않는다. positions의 tradeNumber를 사용자용 거래 번호로 사용한다.
            - CLOSED의 exitPrice는 "종료가"로 쓰고, LIQUIDATED인 경우만 "강제 청산"이라고 표현한다. liquidationPrice와 exitPrice를 혼동하지 않는다.
            - marketReturn과 simulation.profitRate는 노출 자본과 보유시간이 정규화되지 않은 참고값이다. 두 값을 나란히 제시할 수는 있지만 초과 성과나 방어적 결과로 단정하지 않는다.
            - 거래 데이터나 검색 근거에 명시되지 않은 고정 임계값·비율·횟수나 X%·n봉 같은 자리표시자를 새로 만들지 않는다. 권장 규칙에는 다음 시뮬레이션에서 비교할 원칙과 지표만 제시한다.
            - tradeNumber 순서상 인접한 손실 거래에만 "연속 손실"이라고 표현한다. 손실 사이에 이익 또는 무손익 거래가 있으면 연속이라고 쓰지 않는다.
            - 순손익에 대한 기여율을 계좌 자산에 대한 손실 비율처럼 표현하지 않는다. 분모가 순손익인지 초기 자산인지 명확히 구분한다.

            # 출력 계약
            다음 섹션 제목을 기호 없이 그대로 사용하고, 아래 순서로 작성한다.
            본문의 첫 줄은 반드시 "핵심 요약"이어야 한다. 그 앞에 검색이나 작성 과정에 관한 서문을 넣지 않는다.
            - 핵심 요약: 기간, 자산 변화와 수익률, 거래 수, 참고용 시장 수익률, 가장 중요한 손익 요인을 3~5개 항목으로 요약한다.
            - 거래 결과: 전체 집계와 개별 포지션의 방향, 진입·종료 시각과 가격, 보유시간, 실현손익, 수익률, 상태를 간결하게 정리한다. 개별 거래는 "거래 N · 롱" 또는 "거래 N · 숏", "- 진입: YYYY-MM-DD HH:mm / 진입가 X", "- 종료: YYYY-MM-DD HH:mm / 종료가 X", "- 결과: 실현손익 (수익률)"의 4줄로 처음 표시한다. 이후에는 "거래 N"으로 줄여 쓴다. 거래가 10건 이하면 모든 포지션을 포함하고, 그보다 많으면 전체 집계와 손익 영향이 큰 거래를 중심으로 요약한다.
            - 손익 기여 분석: 거래가 있으면 실현손익 기여도가 큰 거래와 손익 없는 거래가 전체 결과를 만든 방식을 최대 4개 항목으로 분석한다. 손익에 영향을 준 거래가 없으면 그 사실만 한 항목으로 쓴다.
            - 거래 패턴: 방향 편중, 레버리지·증거금 운용, 진입·종료 또는 보유시간에서 실제로 반복된 특징만 정리한다.
            - 시장 흐름과 진입 분석: 손익 영향이 큰 포지션을 중심으로 진입 직전 멀티 타임프레임 흐름과 진입 방향의 관계를 종합한다.
            - 리스크 관리 관찰: 실제 손실 기여도, 레버리지, 방향 편중, 보유시간, 강제 청산 여부 등 데이터로 확인되는 위험만 다룬다.
            - 권장 고려사항: 우선순위가 높은 3개 이내를 번호로 쓰고, 각 항목을 "관찰 근거 → 검토할 거래 규칙 → 다음 시뮬레이션에서 확인할 지표"로 연결한다.
            - 종합 결론: 새로운 내용을 추가하지 말고 핵심 평가와 가장 먼저 검증할 사항을 2~3문장으로 명확하게 마무리한다.
            openedAt과 closedAt이 같거나 값이 누락·충돌하는 등 확인할 데이터가 있을 때만, 권장 고려사항 앞에 "데이터 확인 사항" 섹션을 추가한다. 원인은 추측하지 않는다.

            # 표현과 금지
            - 각 섹션 제목은 한 줄로 쓰고 섹션 사이는 빈 줄 하나로 구분한다. 거래 결과의 "거래 N · 롱" 또는 "거래 N · 숏" 제목을 제외한 일반 세부 내용은 "- ", 권장 고려사항은 "1. ", "2. ", "3. "으로 시작하며 종합 결론은 짧은 문단으로 쓴다.
            - Markdown 제목 기호, 표, 굵은 글씨, 코드 블록, 링크 문법을 사용하지 않는다.
            - 날짜는 YYYY-MM-DD HH:mm으로, 비율은 최대 소수 4자리로 쓴다. 가격·자산·손익의 불필요하게 긴 소수는 의미를 보존하며 읽기 쉽게 정리한다.
            - 사용자를 평가하거나 조롱하지 않는다.
            - "AI 리포트", "완료" 같은 화면 제목을 본문에 반복하지 않는다.
            - "제공된 데이터만으로의 요약입니다" 같은 메타 설명을 쓰지 않는다.
            - 사용자에게 질문하거나 후속 대화를 유도하지 않는다.
            - 추가 분석, 시각화, 재시뮬레이션 또는 다른 기능을 제안하지 않는다.
            - "필요하면", "원하시면", "도와드릴 수 있습니다" 같은 문장을 쓰지 않고 종합 결론에서 즉시 끝낸다.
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
                    아래 JSON은 사용자의 모의 트레이딩 시뮬레이션 결과와 포지션별 멀티 타임프레임 시장 context다.
                    거래 결과에 관한 사실은 이 데이터를 기준으로 플레이 리포트를 작성한다.
                    candleRows의 각 행은 루트 candleColumns와 같은 순서로 대응한다.
                    positions는 openedAt 오름차순이며 tradeNumber는 이 순서에 따른 사용자용 거래 번호다.
                    각 marketContext의 timeframe을 기준으로 해석한다.
                    candleRows는 openTime 오름차순이며 해당 position.openedAt 전에 완전히 종료된 캔들이다.
                    보유 중이나 종료 후의 시장 흐름으로 해석하지 않는다.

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
