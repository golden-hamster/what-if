package com.goldenhamster.whatif.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.goldenhamster.whatif.dto.ai.AiReportCandleContext;
import com.goldenhamster.whatif.dto.ai.AiReportContext;
import com.goldenhamster.whatif.dto.ai.AiReportMarketContext;
import com.goldenhamster.whatif.dto.ai.AiReportPositionContext;
import com.goldenhamster.whatif.dto.ai.AiReportPrompt;
import com.goldenhamster.whatif.dto.ai.AiReportSimulationContext;
import com.goldenhamster.whatif.dto.ai.AiReportStatsContext;
import com.goldenhamster.whatif.entity.PositionSide;
import com.goldenhamster.whatif.entity.PositionStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class AiReportPromptBuilderTest {

    private ObjectMapper objectMapper;
    private AiReportPromptBuilder promptBuilder;

    @BeforeEach
    void setUp() {
        objectMapper = JsonMapper.builder()
                .addModule(new JavaTimeModule())
                .build();
        promptBuilder = new AiReportPromptBuilder(objectMapper);
    }

    @Test
    void 캔들_열은_한번만_선언하고_각_캔들은_같은_순서의_행으로_직렬화한다() throws Exception {
        AiReportCandleContext firstCandle = candle(
                "2023-12-22T06:44:00",
                "2023-12-22T06:44:59.999",
                "44056.01000000",
                "44062.00000000",
                "43981.48000000",
                "43984.00000000",
                "89.73290000",
                "3950100.51968400"
        );
        AiReportCandleContext secondCandle = candle(
                "2023-12-22T06:45:00",
                "2023-12-22T06:45:59.999",
                "43984.01000000",
                "44049.25000000",
                "43943.00000000",
                "44049.24000000",
                "94.41215000",
                "4153204.54724400"
        );

        AiReportPrompt prompt = promptBuilder.build(context(List.of(firstCandle, secondCandle)));

        String contextJson = extractContextJson(prompt);
        JsonNode root = objectMapper.readTree(contextJson);
        JsonNode columns = root.path("candleColumns");
        JsonNode marketContext = root.path("positions").get(0)
                .path("marketContexts").get(0);
        JsonNode rows = marketContext.path("candleRows");

        assertThat(columns.toString()).isEqualTo(
                "[\"openTime\",\"closeTime\",\"openPrice\",\"highPrice\","
                        + "\"lowPrice\",\"closePrice\",\"volume\",\"tradeAmount\"]"
        );
        assertThat(marketContext.has("candles")).isFalse();
        assertThat(rows.size()).isEqualTo(2);
        assertCandleRow(rows.get(0), firstCandle);
        assertCandleRow(rows.get(1), secondCandle);
        assertThat(countOccurrences(contextJson, "\"candleColumns\"")).isEqualTo(1);
        assertThat(countOccurrences(contextJson, "\"openPrice\"")).isEqualTo(1);
        assertThat(prompt.input())
                .contains("candleRows의 각 행은 루트 candleColumns와 같은 순서로 대응한다.")
                .contains("candleRows는 openTime 오름차순이며");
    }

    @Test
    void 프롬프트_JSON은_개행과_BigDecimal의_불필요한_후행_0_없이_직렬화한다() {
        AiReportCandleContext candle = candle(
                "2023-12-22T06:44:00",
                "2023-12-22T06:44:59.999",
                "44056.01000000",
                "44062.00000000",
                "43981.48000000",
                "43984.00000000",
                "89.73290000",
                "1000.00000000"
        );

        AiReportPrompt prompt = promptBuilder.build(context(List.of(candle)));

        String contextJson = extractContextJson(prompt);

        assertThat(contextJson)
                .doesNotContain("\n", "\r", "44056.01000000", "1000.00000000", "1E+3")
                .contains("44056.01", "1000");
    }

    @Test
    void 캔들이_없으면_열_계약과_빈_행_목록을_유지한다() throws Exception {
        AiReportPrompt prompt = promptBuilder.build(context(List.of()));

        JsonNode root = objectMapper.readTree(extractContextJson(prompt));
        JsonNode marketContext = root.path("positions").get(0)
                .path("marketContexts").get(0);

        assertThat(root.path("candleColumns").size()).isEqualTo(8);
        assertThat(marketContext.path("candleRows").isArray()).isTrue();
        assertThat(marketContext.path("candleRows").isEmpty()).isTrue();
    }

    @Test
    void 리포트_구조와_대화형_마무리_금지를_명시한다() {
        AiReportPrompt prompt = promptBuilder.build(context(List.of()));

        assertThat(prompt.instructions()).containsSubsequence(
                "핵심 요약",
                "거래 결과",
                "손익 기여 분석",
                "거래 패턴",
                "시장 흐름과 진입 분석",
                "리스크 관리 관찰",
                "권장 고려사항",
                "종합 결론"
        );
        assertThat(prompt.instructions())
                .contains(
                        "사용자에게 질문하거나 후속 대화를 유도하지 않는다.",
                        "추가 분석, 시각화, 재시뮬레이션 또는 다른 기능을 제안하지 않는다.",
                        "realizedPnl이 0인 거래는 승리나 패배로 재분류하지 않는다.",
                        "positionId는 내부 식별자이므로 본문에 출력하지 않는다.",
                        "거래 N · 롱",
                        "거래 N · 숏",
                        "- 진입: YYYY-MM-DD HH:mm / 진입가 X",
                        "- 종료: YYYY-MM-DD HH:mm / 종료가 X",
                        "- 결과: 실현손익 (수익률)",
                        "CLOSED의 exitPrice는 \"종료가\"",
                        "LIQUIDATED인 경우만 \"강제 청산\"",
                        "초과 성과나 방어적 결과로 단정하지 않는다.",
                        "근거가 부족하면 항목 수를 억지로 채우지 않는다.",
                        "손익에 영향을 준 거래가 없으면 그 사실만 한 항목으로 쓴다.",
                        "Markdown 제목 기호, 표, 굵은 글씨, 코드 블록, 링크 문법을 사용하지 않는다."
                );
        assertThat(prompt.instructions())
                .contains(
                        "검색 자료는 평가와 권장 고려사항의 근거를 보충할 뿐이며",
                        "검색 결과만으로 사용자의 거래 전략·의도·심리 또는 차트 패턴을 판정하지 않는다.",
                        "역사 이벤트는 시뮬레이션 기간에 공개된 검색 결과만 사용하고",
                        "관련 근거가 없으면 검색 사실을 꾸며내지 않고",
                        "본문의 첫 줄은 반드시 \"핵심 요약\"이어야 한다.",
                        "검색 수행 여부, 검색 도구, 문서 제목, 파일명, 출처 ID, URL이나 링크를 본문에 언급하지 않는다.",
                        "고정 임계값·비율·횟수나 X%·n봉 같은 자리표시자를 새로 만들지 않는다.",
                        "tradeNumber 순서상 인접한 손실 거래에만 \"연속 손실\"이라고 표현한다.",
                        "순손익에 대한 기여율을 계좌 자산에 대한 손실 비율처럼 표현하지 않는다."
                );
        assertThat(prompt.input())
                .contains("해당 position.openedAt 전에 완전히 종료된 캔들이다.")
                .contains("보유 중이나 종료 후의 시장 흐름으로 해석하지 않는다.");
        assertThat(prompt.retrievalContext().assetSymbol()).isEqualTo("BTC");
        assertThat(prompt.retrievalContext().startTime())
                .isEqualTo(LocalDateTime.parse("2023-12-22T05:34:00"));
        assertThat(prompt.retrievalContext().endTime())
                .isEqualTo(LocalDateTime.parse("2023-12-23T17:51:00"));
    }

    @Test
    void 여러_포지션과_타임프레임에서도_연결과_순서를_보존한다() throws Exception {
        AiReportCandleContext firstOneMinute = candle(
                "2023-12-22T06:44:00", "2023-12-22T06:44:59.999",
                "100", "101", "99", "100.5", "10", "1000"
        );
        AiReportCandleContext secondOneMinute = candle(
                "2023-12-22T06:45:00", "2023-12-22T06:45:59.999",
                "101", "102", "100", "101.5", "11", "1100"
        );
        AiReportCandleContext firstFiveMinute = candle(
                "2023-12-22T06:40:00", "2023-12-22T06:44:59.999",
                "98", "102", "97", "100.5", "50", "5000"
        );
        AiReportCandleContext secondPositionCandle = candle(
                "2023-12-23T10:00:00", "2023-12-23T10:00:59.999",
                "110", "111", "109", "110.5", "12", "1200"
        );
        AiReportContext baseContext = context(List.of());
        AiReportContext multipleContext = new AiReportContext(
                baseContext.simulation(),
                baseContext.stats(),
                List.of(
                        position(1, List.of(
                                new AiReportMarketContext(
                                        "1m", List.of(firstOneMinute, secondOneMinute)
                                ),
                                new AiReportMarketContext("5m", List.of(firstFiveMinute))
                        )),
                        position(2, List.of(
                                new AiReportMarketContext("1m", List.of(secondPositionCandle))
                        ))
                )
        );

        JsonNode positions = objectMapper.readTree(
                        extractContextJson(promptBuilder.build(multipleContext))
                )
                .path("positions");

        assertThat(positions).hasSize(2);
        assertThat(positions.get(0).has("positionId")).isFalse();
        assertThat(positions.get(1).has("positionId")).isFalse();
        assertThat(positions.get(0).path("tradeNumber").asInt()).isEqualTo(1);
        assertThat(positions.get(1).path("tradeNumber").asInt()).isEqualTo(2);

        JsonNode firstPositionMarkets = positions.get(0).path("marketContexts");
        assertThat(firstPositionMarkets).hasSize(2);
        assertThat(firstPositionMarkets.get(0).path("timeframe").asText()).isEqualTo("1m");
        assertThat(firstPositionMarkets.get(1).path("timeframe").asText()).isEqualTo("5m");
        assertCandleRow(firstPositionMarkets.get(0).path("candleRows").get(0), firstOneMinute);
        assertCandleRow(firstPositionMarkets.get(0).path("candleRows").get(1), secondOneMinute);
        assertCandleRow(firstPositionMarkets.get(1).path("candleRows").get(0), firstFiveMinute);
        assertCandleRow(
                positions.get(1).path("marketContexts").get(0).path("candleRows").get(0),
                secondPositionCandle
        );
    }

    private AiReportContext context(List<AiReportCandleContext> candles) {
        AiReportSimulationContext simulation = new AiReportSimulationContext(
                37L,
                "BTC",
                LocalDateTime.parse("2023-12-22T05:34:00"),
                LocalDateTime.parse("2023-12-23T17:51:00"),
                new BigDecimal("81078.19355556"),
                new BigDecimal("81110.43778934"),
                new BigDecimal("0.0398")
        );
        AiReportStatsContext stats = new AiReportStatsContext(
                2,
                1,
                1,
                2,
                0,
                0,
                10,
                new BigDecimal("10.0000"),
                new BigDecimal("-0.9616"),
                new BigDecimal("-2.2892"),
                new BigDecimal("0.2462"),
                new BigDecimal("128.73354969"),
                new BigDecimal("-4.8245"),
                new BigDecimal("-96.48931591"),
                52710L
        );
        AiReportPositionContext position = new AiReportPositionContext(
                1,
                PositionSide.LONG,
                new BigDecimal("0.45683750"),
                new BigDecimal("43779.24146121"),
                new BigDecimal("43568.03000000"),
                10,
                new BigDecimal("2000.00000000"),
                new BigDecimal("39401.31714458"),
                new BigDecimal("-96.48931591"),
                new BigDecimal("-4.8245"),
                PositionStatus.CLOSED,
                LocalDateTime.parse("2023-12-22T07:14:00"),
                LocalDateTime.parse("2023-12-23T10:51:00"),
                List.of(new AiReportMarketContext("1m", candles))
        );
        return new AiReportContext(simulation, stats, List.of(position));
    }

    private AiReportPositionContext position(
            int tradeNumber,
            List<AiReportMarketContext> marketContexts
    ) {
        return new AiReportPositionContext(
                tradeNumber,
                PositionSide.LONG,
                new BigDecimal("0.45683750"),
                new BigDecimal("43779.24146121"),
                new BigDecimal("43568.03000000"),
                10,
                new BigDecimal("2000.00000000"),
                new BigDecimal("39401.31714458"),
                new BigDecimal("-96.48931591"),
                new BigDecimal("-4.8245"),
                PositionStatus.CLOSED,
                LocalDateTime.parse("2023-12-22T07:14:00"),
                LocalDateTime.parse("2023-12-23T10:51:00"),
                marketContexts
        );
    }

    private AiReportCandleContext candle(
            String openTime,
            String closeTime,
            String openPrice,
            String highPrice,
            String lowPrice,
            String closePrice,
            String volume,
            String tradeAmount
    ) {
        return new AiReportCandleContext(
                LocalDateTime.parse(openTime),
                LocalDateTime.parse(closeTime),
                new BigDecimal(openPrice),
                new BigDecimal(highPrice),
                new BigDecimal(lowPrice),
                new BigDecimal(closePrice),
                new BigDecimal(volume),
                new BigDecimal(tradeAmount)
        );
    }

    private String extractContextJson(AiReportPrompt prompt) {
        String input = prompt.input();
        return input.substring(input.indexOf('{')).strip();
    }

    private void assertCandleRow(JsonNode row, AiReportCandleContext expected) {
        assertThat(row.isArray()).isTrue();
        assertThat(row.size()).isEqualTo(8);
        assertThat(LocalDateTime.parse(row.get(0).asText())).isEqualTo(expected.openTime());
        assertThat(LocalDateTime.parse(row.get(1).asText())).isEqualTo(expected.closeTime());
        assertThat(row.get(2).decimalValue()).isEqualByComparingTo(expected.openPrice());
        assertThat(row.get(3).decimalValue()).isEqualByComparingTo(expected.highPrice());
        assertThat(row.get(4).decimalValue()).isEqualByComparingTo(expected.lowPrice());
        assertThat(row.get(5).decimalValue()).isEqualByComparingTo(expected.closePrice());
        assertThat(row.get(6).decimalValue()).isEqualByComparingTo(expected.volume());
        assertThat(row.get(7).decimalValue()).isEqualByComparingTo(expected.tradeAmount());
    }

    private int countOccurrences(String value, String token) {
        return (value.length() - value.replace(token, "").length()) / token.length();
    }
}
