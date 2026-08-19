package com.goldenhamster.whatif.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.goldenhamster.whatif.client.AiReportClient;
import com.goldenhamster.whatif.dto.ai.AiReportPrompt;
import com.goldenhamster.whatif.dto.ai.AiReportResult;
import com.goldenhamster.whatif.dto.auth.request.SignupRequest;
import com.goldenhamster.whatif.entity.AiReport;
import com.goldenhamster.whatif.entity.AiReportStatus;
import com.goldenhamster.whatif.entity.Asset;
import com.goldenhamster.whatif.entity.Candle;
import com.goldenhamster.whatif.entity.Simulation;
import com.goldenhamster.whatif.entity.SimulationStats;
import com.goldenhamster.whatif.entity.SimulationStatus;
import com.goldenhamster.whatif.entity.User;
import com.goldenhamster.whatif.exception.ai.AiReportClientException;
import com.goldenhamster.whatif.repository.AiReportRepository;
import com.goldenhamster.whatif.repository.AssetRepository;
import com.goldenhamster.whatif.repository.CandleRepository;
import com.goldenhamster.whatif.repository.SimulationRepository;
import com.goldenhamster.whatif.repository.SimulationStatsRepository;
import com.goldenhamster.whatif.repository.UserRepository;
import com.goldenhamster.whatif.support.TestTags;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@Tag(TestTags.E2E)
@Transactional
@AutoConfigureMockMvc
@SpringBootTest
class SimulationApiE2ETest {

    private static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private AssetRepository assetRepository;

    @Autowired
    private CandleRepository candleRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private SimulationRepository simulationRepository;

    @Autowired
    private AiReportRepository aiReportRepository;

    @Autowired
    private SimulationStatsRepository simulationStatsRepository;

    @Autowired
    private FakeAiReportClient fakeAiReportClient;

    @Autowired
    private EntityManager entityManager;

    @BeforeEach
    void setUp() {
        fakeAiReportClient.reset();
    }

    @Test
    void token이_없으면_simulation을_생성할_수_없다() throws Exception {
        mockMvc.perform(post("/api/simulations")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401))
                .andExpect(jsonPath("$.message").value("인증이 필요합니다."))
                .andExpect(jsonPath("$.data").value(nullValue()));
    }

    @Test
    void token이_없으면_내_simulation을_조회할_수_없다() throws Exception {
        mockMvc.perform(get("/api/simulations/me")
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401))
                .andExpect(jsonPath("$.message").value("인증이 필요합니다."))
                .andExpect(jsonPath("$.data").value(nullValue()));
    }

    @Test
    void token이_없으면_simulation_candle을_조회할_수_없다() throws Exception {
        mockMvc.perform(get("/api/simulations/{simulationId}/candles", 1L)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401))
                .andExpect(jsonPath("$.message").value("인증이 필요합니다."))
                .andExpect(jsonPath("$.data").value(nullValue()));
    }

    @Test
    void token이_없으면_simulation을_진행할_수_없다() throws Exception {
        mockMvc.perform(post("/api/simulations/{simulationId}/advance", 1L)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"count\":1}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401))
                .andExpect(jsonPath("$.message").value("인증이 필요합니다."))
                .andExpect(jsonPath("$.data").value(nullValue()));
    }

    @Test
    void token이_없으면_simulation을_종료할_수_없다() throws Exception {
        mockMvc.perform(post("/api/simulations/{simulationId}/finish", 1L)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401))
                .andExpect(jsonPath("$.message").value("인증이 필요합니다."))
                .andExpect(jsonPath("$.data").value(nullValue()));
    }

    @Test
    void token이_없으면_simulation_stats를_조회할_수_없다() throws Exception {
        mockMvc.perform(get("/api/simulations/{simulationId}/stats", 1L)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401))
                .andExpect(jsonPath("$.message").value("인증이 필요합니다."))
                .andExpect(jsonPath("$.data").value(nullValue()));
    }

    @Test
    void token이_없으면_ai_report를_조회할_수_없다() throws Exception {
        mockMvc.perform(get("/api/simulations/{simulationId}/ai-report", 1L)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401))
                .andExpect(jsonPath("$.message").value("인증이 필요합니다."))
                .andExpect(jsonPath("$.data").value(nullValue()));
    }

    @Test
    void token이_없으면_ai_report를_요청할_수_없다() throws Exception {
        mockMvc.perform(post("/api/simulations/{simulationId}/ai-report", 1L)
                        .header(IDEMPOTENCY_KEY_HEADER, idempotencyKey())
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401))
                .andExpect(jsonPath("$.message").value("인증이 필요합니다."))
                .andExpect(jsonPath("$.data").value(nullValue()));
    }

    @Test
    void 인증된_사용자는_simulation을_생성하고_실제_과거_시각은_응답하지_않는다() throws Exception {
        String token = signupAndExtractToken(uniqueUsername(), "password123!", "이삭");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        saveCandle(asset, LocalDateTime.of(2021, 1, 1, 0, 0));
        saveCandle(asset, LocalDateTime.of(2021, 1, 1, 0, 1));

        mockMvc.perform(post("/api/simulations")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header(IDEMPOTENCY_KEY_HEADER, idempotencyKey())
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(201))
                .andExpect(jsonPath("$.message").value("CREATED"))
                .andExpect(jsonPath("$.data.simulationId").isNumber())
                .andExpect(jsonPath("$.data.assetSymbol").value("BTC"))
                .andExpect(jsonPath("$.data.speed").doesNotExist())
                .andExpect(jsonPath("$.data.status").value("ACTIVE"))
                .andExpect(jsonPath("$.data.initialAsset").isNumber())
                .andExpect(jsonPath("$.data.startTime").doesNotExist())
                .andExpect(jsonPath("$.data.currentTime").doesNotExist());
    }

    @Test
    void simulation이_없으면_내_simulation_조회는_404를_응답한다() throws Exception {
        String token = signupAndExtractToken(uniqueUsername(), "password123!", "이삭");

        mockMvc.perform(get("/api/simulations/me/active")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(404))
                .andExpect(jsonPath("$.message").value("진행 중인 시뮬레이션이 없습니다."))
                .andExpect(jsonPath("$.data").value(nullValue()));
    }

    @Test
    void simulation이_없으면_내_simulation_목록은_빈_배열을_응답한다() throws Exception {
        String token = signupAndExtractToken(uniqueUsername(), "password123!", "이삭");

        mockMvc.perform(get("/api/simulations/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.message").value("OK"))
                .andExpect(jsonPath("$.data.simulations").isArray())
                .andExpect(jsonPath("$.data.simulations.length()").value(0));
    }

    @Test
    void simulation이_없으면_simulation_candle_조회는_404를_응답한다() throws Exception {
        String token = signupAndExtractToken(uniqueUsername(), "password123!", "이삭");

        mockMvc.perform(get("/api/simulations/{simulationId}/candles", 999999L)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(404))
                .andExpect(jsonPath("$.message").value("시뮬레이션을 찾을 수 없습니다."))
                .andExpect(jsonPath("$.data").value(nullValue()));
    }

    @Test
    void 내_simulation을_조회하고_실제_과거_시각은_응답하지_않는다() throws Exception {
        String token = signupAndExtractToken(uniqueUsername(), "password123!", "이삭");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        saveCandle(asset, LocalDateTime.of(2021, 1, 1, 0, 0));
        saveCandle(asset, LocalDateTime.of(2021, 1, 1, 0, 1));

        mockMvc.perform(post("/api/simulations")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header(IDEMPOTENCY_KEY_HEADER, idempotencyKey())
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/simulations/me/active")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.message").value("OK"))
                .andExpect(jsonPath("$.data.simulationId").isNumber())
                .andExpect(jsonPath("$.data.assetSymbol").value("BTC"))
                .andExpect(jsonPath("$.data.speed").doesNotExist())
                .andExpect(jsonPath("$.data.status").value("ACTIVE"))
                .andExpect(jsonPath("$.data.initialAsset").isNumber())
                .andExpect(jsonPath("$.data.startTime").doesNotExist())
                .andExpect(jsonPath("$.data.currentTime").doesNotExist());
    }

    @Test
    void 내_simulation_목록은_active와_closed_이력을_함께_응답한다() throws Exception {
        String token = signupAndExtractToken(uniqueUsername(), "password123!", "이삭");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        saveCandle(asset, LocalDateTime.of(2021, 1, 1, 0, 0));
        saveCandle(asset, LocalDateTime.of(2021, 1, 1, 0, 1));

        Long closedSimulationId = createSimulationAndExtractId(token);
        mockMvc.perform(post("/api/simulations/{simulationId}/finish", closedSimulationId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header(IDEMPOTENCY_KEY_HEADER, idempotencyKey())
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk());
        Long activeSimulationId = createSimulationAndExtractId(token);

        mockMvc.perform(get("/api/simulations/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.message").value("OK"))
                .andExpect(jsonPath("$.data.simulations.length()").value(2))
                .andExpect(jsonPath("$.data.simulations[0].simulationId").value(activeSimulationId))
                .andExpect(jsonPath("$.data.simulations[0].status").value("ACTIVE"))
                .andExpect(jsonPath("$.data.simulations[0].startTime").doesNotExist())
                .andExpect(jsonPath("$.data.simulations[0].stats").value(nullValue()))
                .andExpect(jsonPath("$.data.simulations[1].simulationId").value(closedSimulationId))
                .andExpect(jsonPath("$.data.simulations[1].status").value("CLOSED"))
                .andExpect(jsonPath("$.data.simulations[1].startTime").isString())
                .andExpect(jsonPath("$.data.simulations[1].endTime").isString())
                .andExpect(jsonPath("$.data.simulations[1].stats.tradeCount").value(0));
    }

    @Test
    void 내_simulation_candle을_조회하고_실제_과거_시각은_응답하지_않는다() throws Exception {
        String token = signupAndExtractToken(uniqueUsername(), "password123!", "이삭");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        saveCandle(asset, LocalDateTime.of(2021, 1, 1, 0, 0));

        MvcResult createResult = mockMvc.perform(post("/api/simulations")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header(IDEMPOTENCY_KEY_HEADER, idempotencyKey())
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isCreated())
                .andReturn();
        Long simulationId = objectMapper.readTree(createResult.getResponse().getContentAsString())
                .path("data")
                .path("simulationId")
                .asLong();

        mockMvc.perform(get("/api/simulations/{simulationId}/candles", simulationId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.message").value("OK"))
                .andExpect(jsonPath("$.data.candlesByTimeframe['1m'][0].sequence").value(1))
                .andExpect(jsonPath("$.data.candlesByTimeframe['1m'][0].startSequence").value(0))
                .andExpect(jsonPath("$.data.candlesByTimeframe['1m'][0].endSequence").value(0))
                .andExpect(jsonPath("$.data.candlesByTimeframe['1m'][0].openPrice").isNumber())
                .andExpect(jsonPath("$.data.candlesByTimeframe['1m'][0].highPrice").isNumber())
                .andExpect(jsonPath("$.data.candlesByTimeframe['1m'][0].lowPrice").isNumber())
                .andExpect(jsonPath("$.data.candlesByTimeframe['1m'][0].closePrice").isNumber())
                .andExpect(jsonPath("$.data.candlesByTimeframe['1m'][0].volume").isNumber())
                .andExpect(jsonPath("$.data.candlesByTimeframe['5m']").isArray())
                .andExpect(jsonPath("$.data.candlesByTimeframe['15m']").isArray())
                .andExpect(jsonPath("$.data.candlesByTimeframe['30m']").isArray())
                .andExpect(jsonPath("$.data.candlesByTimeframe['1h']").isArray())
                .andExpect(jsonPath("$.data.candlesByTimeframe['6h']").isArray())
                .andExpect(jsonPath("$.data.candlesByTimeframe['1d']").isArray())
                .andExpect(jsonPath("$.data.hasMore").value(false))
                .andExpect(jsonPath("$.data.nextCursor").doesNotExist())
                .andExpect(jsonPath("$.data.startTime").doesNotExist())
                .andExpect(jsonPath("$.data.currentTime").doesNotExist())
                .andExpect(jsonPath("$.data.candlesByTimeframe['1m'][0].openTime").doesNotExist())
                .andExpect(jsonPath("$.data.candlesByTimeframe['1m'][0].closeTime").doesNotExist());
    }

    @Test
    void 내_simulation_candle은_공개_시간_범위_안에서_여러_timeframe으로_조회한다() throws Exception {
        String username = uniqueUsername();
        String token = signupAndExtractToken(username, "password123!", "이삭");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        for (int i = 0; i < 15; i++) {
            saveCandle(asset, "1m", start.plusMinutes(i), String.valueOf(10 + i));
        }
        saveCandle(asset, "5m", start, "100.00000000");
        saveCandle(asset, "5m", start.plusMinutes(5), "105.00000000");
        saveCandle(asset, "5m", start.plusMinutes(10), "110.00000000");
        Simulation simulation = createSimulation(username, asset, start.plusMinutes(15));

        mockMvc.perform(get("/api/simulations/{simulationId}/candles", simulation.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.message").value("OK"))
                .andExpect(jsonPath("$.data.candlesByTimeframe['1m'].length()").value(15))
                .andExpect(jsonPath("$.data.candlesByTimeframe['5m'].length()").value(3))
                .andExpect(jsonPath("$.data.candlesByTimeframe['5m'][0].sequence").value(1))
                .andExpect(jsonPath("$.data.candlesByTimeframe['5m'][0].openPrice").value(100.00000000))
                .andExpect(jsonPath("$.data.candlesByTimeframe['5m'][1].openPrice").value(105.00000000))
                .andExpect(jsonPath("$.data.candlesByTimeframe['5m'][2].openPrice").value(110.00000000));
    }

    @Test
    void 이미_simulation이_있으면_다시_생성할_수_없다() throws Exception {
        String token = signupAndExtractToken(uniqueUsername(), "password123!", "이삭");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        saveCandle(asset, LocalDateTime.of(2021, 1, 1, 0, 0));
        saveCandle(asset, LocalDateTime.of(2021, 1, 1, 0, 1));

        mockMvc.perform(post("/api/simulations")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header(IDEMPOTENCY_KEY_HEADER, idempotencyKey())
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/simulations")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header(IDEMPOTENCY_KEY_HEADER, idempotencyKey())
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(409))
                .andExpect(jsonPath("$.message").value("이미 생성된 시뮬레이션이 있습니다."))
                .andExpect(jsonPath("$.data").value(nullValue()));
    }

    @Test
    void 지원하지_않는_진행_단위이면_400을_응답한다() throws Exception {
        String token = signupAndExtractToken(uniqueUsername(), "password123!", "이삭");

        mockMvc.perform(post("/api/simulations/{simulationId}/advance", 999999L)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header(IDEMPOTENCY_KEY_HEADER, idempotencyKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"count\":2}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("지원하지 않는 진행 단위입니다."))
                .andExpect(jsonPath("$.data").value(nullValue()));
    }

    @Test
    void simulation을_요청한_count만큼_진행하고_새_candle과_거래_상태를_응답한다() throws Exception {
        String username = uniqueUsername();
        String token = signupAndExtractToken(username, "password123!", "이삭");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        saveCandle(asset, start, "100.00000000");
        saveCandle(asset, start.plusMinutes(1), "101.00000000");
        Simulation simulation = createSimulation(username, asset, start);

        mockMvc.perform(post("/api/simulations/{simulationId}/advance", simulation.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header(IDEMPOTENCY_KEY_HEADER, idempotencyKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"count\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.message").value("OK"))
                .andExpect(jsonPath("$.data.candlesByTimeframe['1m'].length()").value(1))
                .andExpect(jsonPath("$.data.candlesByTimeframe['1m'][0].sequence").value(1))
                .andExpect(jsonPath("$.data.candlesByTimeframe['1m'][0].startSequence").value(1))
                .andExpect(jsonPath("$.data.candlesByTimeframe['1m'][0].endSequence").value(1))
                .andExpect(jsonPath("$.data.candlesByTimeframe['1m'][0].openPrice").value(100.00000000))
                .andExpect(jsonPath("$.data.trading.account.availableBalance").isNumber())
                .andExpect(jsonPath("$.data.trading.account.lockedBalance").isNumber())
                .andExpect(jsonPath("$.data.trading.position").value(nullValue()))
                .andExpect(jsonPath("$.data.trading.orders").isArray())
                .andExpect(jsonPath("$.data.startTime").doesNotExist())
                .andExpect(jsonPath("$.data.currentTime").doesNotExist());
    }

    @Test
    void 같은_key로_simulation_진행을_재시도하면_current_time은_한번만_진행된다() throws Exception {
        String username = uniqueUsername();
        String token = signupAndExtractToken(username, "password123!", "이삭");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        saveCandle(asset, start, "100.00000000");
        saveCandle(asset, start.plusMinutes(1), "101.00000000");
        Simulation simulation = createSimulation(username, asset, start);
        String idempotencyKey = idempotencyKey();

        mockMvc.perform(post("/api/simulations/{simulationId}/advance", simulation.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header(IDEMPOTENCY_KEY_HEADER, idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"count\":1}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/simulations/{simulationId}/advance", simulation.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header(IDEMPOTENCY_KEY_HEADER, idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"count\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        clearPersistenceContext();
        User user = userRepository.findByUsername(username).orElseThrow();
        Simulation savedSimulation = simulationRepository
                .findByUserIdAndStatus(user.getId(), SimulationStatus.ACTIVE)
                .orElseThrow();
        assertThat(savedSimulation.getCurrentTime()).isEqualTo(start.plusMinutes(1));
    }

    @Test
    void 열린_position이_없으면_simulation을_종료하고_최종_결과를_응답한다() throws Exception {
        String token = signupAndExtractToken(uniqueUsername(), "password123!", "이삭");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        saveCandle(asset, LocalDateTime.of(2021, 1, 1, 0, 0));
        Long simulationId = createSimulation(token);

        mockMvc.perform(post("/api/simulations/{simulationId}/finish", simulationId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header(IDEMPOTENCY_KEY_HEADER, idempotencyKey())
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.message").value("OK"))
                .andExpect(jsonPath("$.data.simulationId").isNumber())
                .andExpect(jsonPath("$.data.assetSymbol").value("BTC"))
                .andExpect(jsonPath("$.data.status").value("CLOSED"))
                .andExpect(jsonPath("$.data.startTime").isString())
                .andExpect(jsonPath("$.data.endTime").isString())
                .andExpect(jsonPath("$.data.initialAsset").value(100000.00000000))
                .andExpect(jsonPath("$.data.finalAsset").value(100000.00000000))
                .andExpect(jsonPath("$.data.profitRate").value(0.0000))
                .andExpect(jsonPath("$.data.closedAt").isString())
                .andExpect(jsonPath("$.data.aiReportRequestStatus").value("ACCEPTED"))
                .andExpect(jsonPath("$.data.currentTime").doesNotExist());
    }

    @Test
    void 종료된_simulation_stats를_조회한다() throws Exception {
        String token = signupAndExtractToken(uniqueUsername(), "password123!", "이삭");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        saveCandle(asset, LocalDateTime.of(2021, 1, 1, 0, 0), "100.00000000");
        Long simulationId = createSimulationAndExtractId(token);

        mockMvc.perform(post("/api/simulations/{simulationId}/finish", simulationId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header(IDEMPOTENCY_KEY_HEADER, idempotencyKey())
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/simulations/{simulationId}/stats", simulationId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.message").value("OK"))
                .andExpect(jsonPath("$.data.simulationId").value(simulationId))
                .andExpect(jsonPath("$.data.tradeCount").value(0))
                .andExpect(jsonPath("$.data.winCount").value(0))
                .andExpect(jsonPath("$.data.loseCount").value(0))
                .andExpect(jsonPath("$.data.longCount").value(0))
                .andExpect(jsonPath("$.data.shortCount").value(0))
                .andExpect(jsonPath("$.data.liquidationCount").value(0))
                .andExpect(jsonPath("$.data.maxLeverage").value(0))
                .andExpect(jsonPath("$.data.avgLeverage").value(0.0000))
                .andExpect(jsonPath("$.data.marketReturn").value(0.0000))
                .andExpect(jsonPath("$.data.avgProfitRate").value(nullValue()))
                .andExpect(jsonPath("$.data.maxProfitRate").value(nullValue()))
                .andExpect(jsonPath("$.data.maxProfitAmount").value(nullValue()))
                .andExpect(jsonPath("$.data.maxLossRate").value(nullValue()))
                .andExpect(jsonPath("$.data.maxLossAmount").value(nullValue()))
                .andExpect(jsonPath("$.data.avgHoldingSeconds").value(nullValue()));
    }

    @Test
    void 종료된_simulation_상세는_결과와_통계와_거래_기록을_응답한다() throws Exception {
        String token = signupAndExtractToken(uniqueUsername(), "password123!", "이삭");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        saveCandle(asset, LocalDateTime.of(2021, 1, 1, 0, 0), "100.00000000");
        saveCandle(asset, LocalDateTime.of(2021, 1, 1, 0, 1), "110.00000000");
        Long simulationId = createSimulationAndExtractId(token);
        createMarketOrder(token, simulationId, "BUY", "1000.00000000", 10);
        createMarketOrder(token, simulationId, "SELL", "1000.00000000", 10);

        mockMvc.perform(post("/api/simulations/{simulationId}/finish", simulationId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header(IDEMPOTENCY_KEY_HEADER, idempotencyKey())
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/simulations/{simulationId}", simulationId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.message").value("OK"))
                .andExpect(jsonPath("$.data.simulation.simulationId").value(simulationId))
                .andExpect(jsonPath("$.data.simulation.status").value("CLOSED"))
                .andExpect(jsonPath("$.data.simulation.startTime").isString())
                .andExpect(jsonPath("$.data.simulation.endTime").isString())
                .andExpect(jsonPath("$.data.stats.tradeCount").value(1))
                .andExpect(jsonPath("$.data.orders.length()").value(2))
                .andExpect(jsonPath("$.data.positions.length()").value(1))
                .andExpect(jsonPath("$.data.positions[0].status").value("CLOSED"));
    }

    @Test
    void 종료된_simulation_캔들_기록은_실제_시간을_포함해_응답한다() throws Exception {
        String token = signupAndExtractToken(uniqueUsername(), "password123!", "이삭");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        saveCandle(asset, LocalDateTime.of(2021, 1, 1, 0, 0), "100.00000000");
        saveCandle(asset, LocalDateTime.of(2021, 1, 1, 0, 1), "110.00000000");
        Long simulationId = createSimulationAndExtractId(token);

        mockMvc.perform(post("/api/simulations/{simulationId}/advance", simulationId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header(IDEMPOTENCY_KEY_HEADER, idempotencyKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"count\":1}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/simulations/{simulationId}/finish", simulationId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header(IDEMPOTENCY_KEY_HEADER, idempotencyKey())
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/simulations/{simulationId}/candles", simulationId)
                        .queryParam("timeframe", "1m")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.message").value("OK"))
                .andExpect(jsonPath("$.data.timeframe").value("1m"))
                .andExpect(jsonPath("$.data.candles.length()").value(1))
                .andExpect(jsonPath("$.data.candles[0].sequence").value(1))
                .andExpect(jsonPath("$.data.candles[0].openTime").value("2021-01-01T00:01:00"))
                .andExpect(jsonPath("$.data.candles[0].closeTime").value("2021-01-01T00:01:59"))
                .andExpect(jsonPath("$.data.candles[0].closePrice").value(110.00000000));
    }

    @Test
    void 종료된_simulation_캔들_기록은_요청한_timeframe으로_조회한다() throws Exception {
        String username = uniqueUsername();
        String token = signupAndExtractToken(username, "password123!", "이삭");
        User user = userRepository.findByUsername(username).orElseThrow();
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        saveCandle(asset, "1m", start, "10.00000000");
        saveCandle(asset, "1m", start.plusMinutes(14), "20.00000000");
        saveCandle(asset, "5m", start, "100.00000000");
        saveCandle(asset, "5m", start.plusMinutes(5), "105.00000000");
        saveCandle(asset, "5m", start.plusMinutes(10), "110.00000000");
        Simulation simulation = simulationRepository.save(Simulation.create(
                user,
                asset,
                start,
                price("100000.00000000")
        ));
        simulation.changeCurrentTime(start.plusMinutes(15));
        simulationRepository.saveAndFlush(simulation);

        mockMvc.perform(post("/api/simulations/{simulationId}/finish", simulation.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header(IDEMPOTENCY_KEY_HEADER, idempotencyKey())
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/simulations/{simulationId}/candles", simulation.getId())
                        .queryParam("timeframe", "5m")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.message").value("OK"))
                .andExpect(jsonPath("$.data.timeframe").value("5m"))
                .andExpect(jsonPath("$.data.candles.length()").value(3))
                .andExpect(jsonPath("$.data.candles[0].sequence").value(1))
                .andExpect(jsonPath("$.data.candles[0].openTime").value("2021-01-01T00:00:00"))
                .andExpect(jsonPath("$.data.candles[0].closeTime").value("2021-01-01T00:04:59"))
                .andExpect(jsonPath("$.data.candles[2].openTime").value("2021-01-01T00:10:00"))
                .andExpect(jsonPath("$.data.candles[2].closeTime").value("2021-01-01T00:14:59"));
    }

    @Test
    void active_simulation_캔들_기록은_조회할_수_없다() throws Exception {
        String token = signupAndExtractToken(uniqueUsername(), "password123!", "이삭");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        saveCandle(asset, LocalDateTime.of(2021, 1, 1, 0, 0), "100.00000000");
        Long simulationId = createSimulationAndExtractId(token);

        mockMvc.perform(get("/api/simulations/{simulationId}/candles", simulationId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.message").value("OK"))
                .andExpect(jsonPath("$.data.candlesByTimeframe['1m'][0].sequence").value(1))
                .andExpect(jsonPath("$.data.candlesByTimeframe['1m'][0].openTime").doesNotExist())
                .andExpect(jsonPath("$.data.candlesByTimeframe['1m'][0].closeTime").doesNotExist());
    }

    @Test
    void 다른_사용자의_simulation_stats는_조회할_수_없다() throws Exception {
        String ownerToken = signupAndExtractToken(uniqueUsername(), "password123!", "이삭");
        String otherToken = signupAndExtractToken(uniqueUsername(), "password123!", "민수");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        saveCandle(asset, LocalDateTime.of(2021, 1, 1, 0, 0), "100.00000000");
        Long simulationId = createSimulationAndExtractId(ownerToken);

        mockMvc.perform(post("/api/simulations/{simulationId}/finish", simulationId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                        .header(IDEMPOTENCY_KEY_HEADER, idempotencyKey())
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/simulations/{simulationId}/stats", simulationId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + otherToken)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.message").value("시뮬레이션에 접근할 권한이 없습니다."))
                .andExpect(jsonPath("$.data").value(nullValue()));
    }

    @Test
    void 열린_position이_있으면_simulation_종료는_409를_응답한다() throws Exception {
        String token = signupAndExtractToken(uniqueUsername(), "password123!", "이삭");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        saveCandle(asset, LocalDateTime.of(2021, 1, 1, 0, 0), "100.00000000");
        Long simulationId = createSimulation(token);
        createMarketOrder(token, simulationId, "BUY", "1000.00000000", 10);

        mockMvc.perform(post("/api/simulations/{simulationId}/finish", simulationId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header(IDEMPOTENCY_KEY_HEADER, idempotencyKey())
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(409))
                .andExpect(jsonPath("$.message").value("열린 포지션이 있어 시뮬레이션을 종료할 수 없습니다."))
                .andExpect(jsonPath("$.data").value(nullValue()));
    }

    @Test
    void token이_없으면_simulation_trading_상태를_조회할_수_없다() throws Exception {
        mockMvc.perform(get("/api/simulations/{simulationId}/trading", 1L)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401))
                .andExpect(jsonPath("$.message").value("인증이 필요합니다."))
                .andExpect(jsonPath("$.data").value(nullValue()));
    }

    @Test
    void simulation이_없으면_simulation_trading_조회는_404를_응답한다() throws Exception {
        String token = signupAndExtractToken(uniqueUsername(), "password123!", "이삭");

        mockMvc.perform(get("/api/simulations/{simulationId}/trading", 999999L)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(404))
                .andExpect(jsonPath("$.message").value("시뮬레이션을 찾을 수 없습니다."))
                .andExpect(jsonPath("$.data").value(nullValue()));
    }

    @Test
    void 열린_position이_없으면_simulation_trading_상태에서_position은_null이고_orders는_빈_배열이다() throws Exception {
        String token = signupAndExtractToken(uniqueUsername(), "password123!", "이삭");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime firstOpenTime = LocalDateTime.of(2021, 1, 1, 0, 0);
        saveCandle(asset, firstOpenTime);
        saveCandle(asset, firstOpenTime.plusMinutes(1));
        Long simulationId = createSimulation(token);

        mockMvc.perform(get("/api/simulations/{simulationId}/trading", simulationId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.account.availableBalance").isNumber())
                .andExpect(jsonPath("$.data.account.lockedBalance").isNumber())
                .andExpect(jsonPath("$.data.position").value(nullValue()))
                .andExpect(jsonPath("$.data.orders").isArray())
                .andExpect(jsonPath("$.data.orders.length()").value(0));
    }

    @Test
    void 열린_position과_최근_주문을_simulation_trading_상태로_조회한다() throws Exception {
        String username = uniqueUsername();
        String token = signupAndExtractToken(username, "password123!", "이삭");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime firstOpenTime = LocalDateTime.of(2021, 1, 1, 0, 0);
        LocalDateTime secondOpenTime = firstOpenTime.plusMinutes(1);
        saveCandle(asset, firstOpenTime, "100.00000000");
        saveCandle(asset, secondOpenTime, "110.00000000");
        Long simulationId = createSimulation(token);
        createMarketOrder(token, simulationId, "BUY", "1000.00000000", 10);
        changeSimulationCurrentTime(username, secondOpenTime.plusMinutes(1));

        mockMvc.perform(get("/api/simulations/{simulationId}/trading", simulationId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.account.availableBalance").value(99000.00000000))
                .andExpect(jsonPath("$.data.account.lockedBalance").value(0.00000000))
                .andExpect(jsonPath("$.data.position.side").value("LONG"))
                .andExpect(jsonPath("$.data.position.quantity").value(100.00000000))
                .andExpect(jsonPath("$.data.position.entryPrice").value(100.00000000))
                .andExpect(jsonPath("$.data.position.liquidationPrice").value(90.00000000))
                .andExpect(jsonPath("$.data.position.margin").value(1000.00000000))
                .andExpect(jsonPath("$.data.position.leverage").value(10))
                .andExpect(jsonPath("$.data.position.status").value("OPEN"))
                .andExpect(jsonPath("$.data.position.unrealizedPnl").value(1000.00000000))
                .andExpect(jsonPath("$.data.position.profitRate").value(100.0000))
                .andExpect(jsonPath("$.data.orders.length()").value(1))
                .andExpect(jsonPath("$.data.orders[0].orderType").value("MARKET"))
                .andExpect(jsonPath("$.data.orders[0].side").value("BUY"))
                .andExpect(jsonPath("$.data.orders[0].quantity").value(100.00000000))
                .andExpect(jsonPath("$.data.orders[0].leverage").value(10))
                .andExpect(jsonPath("$.data.orders[0].executedPrice").value(100.00000000))
                .andExpect(jsonPath("$.data.orders[0].margin").value(1000.00000000))
                .andExpect(jsonPath("$.data.orders[0].status").value("EXECUTED"))
                .andExpect(jsonPath("$.data.orders[0].executedAt").value("2021-01-01T00:01:00"))
                .andExpect(jsonPath("$.data.orders[0].executedSequence").value(0));
    }

    @Test
    void closeAll로_종료한_position은_simulation_trading_상태의_position_history로_조회된다() throws Exception {
        String token = signupAndExtractToken(uniqueUsername(), "password123!", "이삭");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        LocalDateTime firstOpenTime = LocalDateTime.of(2021, 1, 1, 0, 0);
        saveCandle(asset, firstOpenTime, "100.00000000");
        saveCandle(asset, firstOpenTime.plusMinutes(1), "110.00000000");
        Long simulationId = createSimulation(token);
        createMarketOrder(token, simulationId, "BUY", "1000.00000000", 10);
        closeAllPosition(token, simulationId);

        mockMvc.perform(get("/api/simulations/{simulationId}/trading", simulationId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.position").value(nullValue()))
                .andExpect(jsonPath("$.data.positionHistory.length()").value(1))
                .andExpect(jsonPath("$.data.positionHistory[0].side").value("LONG"))
                .andExpect(jsonPath("$.data.positionHistory[0].status").value("CLOSED"))
                .andExpect(jsonPath("$.data.positionHistory[0].entryPrice").value(100.00000000))
                .andExpect(jsonPath("$.data.positionHistory[0].exitPrice").value(100.00000000))
                .andExpect(jsonPath("$.data.positionHistory[0].closedAt").value("2021-01-01T00:01:00"));
    }

    @Test
    void 완료된_ai_report를_조회한다() throws Exception {
        String token = signupAndExtractToken(uniqueUsername(), "password123!", "이삭");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        saveCandle(asset, LocalDateTime.of(2021, 1, 1, 0, 0));
        Long simulationId = createSimulationAndExtractId(token);
        Simulation simulation = closeSimulation(simulationId);
        LocalDateTime completedAt = LocalDateTime.of(2021, 1, 1, 1, 0);
        AiReport aiReport = com.goldenhamster.whatif.support.AiReportTestData.completedReport(
                simulation,
                "좋은 진입과 빠른 청산이 돋보였습니다.",
                completedAt
        );
        aiReport.addCitation(
                "file_risk",
                "risk-management.pdf",
                "Understanding Trading Risk",
                "CFTC",
                "https://example.com/risk.pdf",
                "original",
                LocalDateTime.of(2021, 1, 1, 0, 0),
                "en"
        );
        aiReportRepository.saveAndFlush(aiReport);

        mockMvc.perform(get("/api/simulations/{simulationId}/ai-report", simulationId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.simulationId").value(simulationId))
                .andExpect(jsonPath("$.data.status").value(AiReportStatus.COMPLETED.name()))
                .andExpect(jsonPath("$.data.generationState").value("COMPLETED"))
                .andExpect(jsonPath("$.data.schemaVersion").value(1))
                .andExpect(jsonPath("$.data.overallHeadline").value("좋은 진입과 빠른 청산이 돋보였습니다."))
                .andExpect(jsonPath("$.data.overallAssessment").value("좋은 진입과 빠른 청산이 돋보였습니다."))
                .andExpect(jsonPath("$.data.tradingPatternAnalysis").value("좋은 진입과 빠른 청산이 돋보였습니다."))
                .andExpect(jsonPath("$.data.tradeEvaluations.length()").value(0))
                .andExpect(jsonPath("$.data.failureReason").value(nullValue()))
                .andExpect(jsonPath("$.data.completedAt").value("2021-01-01T01:00:00"))
                .andExpect(jsonPath("$.data.createdAt").exists())
                .andExpect(jsonPath("$.data.citations.length()").value(1))
                .andExpect(jsonPath("$.data.citations[0].fileId").value("file_risk"))
                .andExpect(jsonPath("$.data.citations[0].filename").value("risk-management.pdf"))
                .andExpect(jsonPath("$.data.citations[0].title").value("Understanding Trading Risk"))
                .andExpect(jsonPath("$.data.citations[0].publisher").value("CFTC"))
                .andExpect(jsonPath("$.data.citations[0].sourceUrl").value("https://example.com/risk.pdf"))
                .andExpect(jsonPath("$.data.citations[0].documentType").value("original"))
                .andExpect(jsonPath("$.data.citations[0].publishedAt").value("2021-01-01T00:00:00"))
                .andExpect(jsonPath("$.data.citations[0].language").value("en"));
    }

    @Test
    void 생성중인_ai_report를_조회한다() throws Exception {
        String token = signupAndExtractToken(uniqueUsername(), "password123!", "이삭");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        saveCandle(asset, LocalDateTime.of(2021, 1, 1, 0, 0));
        Long simulationId = createSimulationAndExtractId(token);
        Simulation simulation = closeSimulation(simulationId);
        aiReportRepository.saveAndFlush(AiReport.pending(simulation));

        mockMvc.perform(get("/api/simulations/{simulationId}/ai-report", simulationId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.simulationId").value(simulationId))
                .andExpect(jsonPath("$.data.status").value(AiReportStatus.PENDING.name()))
                .andExpect(jsonPath("$.data.generationState").value("QUEUED"))
                .andExpect(jsonPath("$.data.overallAssessment").value(nullValue()))
                .andExpect(jsonPath("$.data.failureReason").value(nullValue()))
                .andExpect(jsonPath("$.data.completedAt").value(nullValue()))
                .andExpect(jsonPath("$.data.citations.length()").value(0));
    }

    @Test
    void 실패한_ai_report를_조회한다() throws Exception {
        String token = signupAndExtractToken(uniqueUsername(), "password123!", "이삭");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        saveCandle(asset, LocalDateTime.of(2021, 1, 1, 0, 0));
        Long simulationId = createSimulationAndExtractId(token);
        Simulation simulation = closeSimulation(simulationId);
        aiReportRepository.saveAndFlush(AiReport.failed(simulation, "AI 리포트 생성 요청에 실패했습니다."));

        mockMvc.perform(get("/api/simulations/{simulationId}/ai-report", simulationId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.simulationId").value(simulationId))
                .andExpect(jsonPath("$.data.status").value(AiReportStatus.FAILED.name()))
                .andExpect(jsonPath("$.data.generationState").value("FAILED"))
                .andExpect(jsonPath("$.data.overallAssessment").value(nullValue()))
                .andExpect(jsonPath("$.data.failureReason").value("AI 리포트 생성 요청에 실패했습니다."))
                .andExpect(jsonPath("$.data.completedAt").value(nullValue()));
    }

    @Test
    void ai_report가_없으면_404를_응답한다() throws Exception {
        String token = signupAndExtractToken(uniqueUsername(), "password123!", "이삭");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        saveCandle(asset, LocalDateTime.of(2021, 1, 1, 0, 0));
        Long simulationId = createSimulationAndExtractId(token);

        mockMvc.perform(get("/api/simulations/{simulationId}/ai-report", simulationId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(404))
                .andExpect(jsonPath("$.data").value(nullValue()));
    }

    @Test
    void 다른_사용자의_ai_report는_조회할_수_없다() throws Exception {
        String ownerToken = signupAndExtractToken(uniqueUsername(), "password123!", "이삭");
        String otherToken = signupAndExtractToken(uniqueUsername(), "password123!", "민수");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        saveCandle(asset, LocalDateTime.of(2021, 1, 1, 0, 0));
        Long simulationId = createSimulationAndExtractId(ownerToken);
        Simulation simulation = closeSimulation(simulationId);
        aiReportRepository.saveAndFlush(com.goldenhamster.whatif.support.AiReportTestData.completedReport(
                simulation,
                "소유자만 볼 수 있는 리포트입니다.",
                LocalDateTime.of(2021, 1, 1, 1, 0)
        ));

        mockMvc.perform(get("/api/simulations/{simulationId}/ai-report", simulationId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + otherToken)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.data").value(nullValue()));
    }

    @Test
    void 종료된_simulation의_ai_report를_직접_접수하고_중복_요청은_기존_PENDING을_반환한다() throws Exception {
        String token = signupAndExtractToken(uniqueUsername(), "password123!", "이삭");
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        saveCandle(asset, LocalDateTime.of(2021, 1, 1, 0, 0));
        Long simulationId = createSimulationAndExtractId(token);
        Simulation simulation = closeSimulation(simulationId);
        saveStats(simulation);

        mockMvc.perform(post("/api/simulations/{simulationId}/ai-report", simulationId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header(IDEMPOTENCY_KEY_HEADER, idempotencyKey())
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.requestStatus").value("ACCEPTED"))
                .andExpect(jsonPath("$.data.report.simulationId").value(simulationId))
                .andExpect(jsonPath("$.data.report.status").value("PENDING"));

        mockMvc.perform(post("/api/simulations/{simulationId}/ai-report", simulationId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header(IDEMPOTENCY_KEY_HEADER, idempotencyKey())
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.requestStatus").value("ALREADY_PENDING"))
                .andExpect(jsonPath("$.data.report.status").value("PENDING"));

        assertThat(aiReportRepository.findBySimulationId(simulationId)).isPresent();
    }

    private String signupAndExtractToken(String username, String password, String nickname) throws Exception {
        SignupRequest request = new SignupRequest(username, password, nickname);
        MvcResult result = mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString());
        return root.path("data").path("accessToken").asText();
    }

    private Long createSimulation(String token) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/simulations")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header(IDEMPOTENCY_KEY_HEADER, idempotencyKey())
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString());
        return root.path("data").path("simulationId").asLong();
    }

    private Long createSimulationAndExtractId(String token) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/simulations")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header(IDEMPOTENCY_KEY_HEADER, idempotencyKey())
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString());
        return root.path("data").path("simulationId").asLong();
    }

    private Simulation createSimulation(String username, Asset asset, LocalDateTime startTime) {
        User user = userRepository.findByUsername(username).orElseThrow();
        return simulationRepository.save(Simulation.create(
                user,
                asset,
                startTime,
                price("100000.00000000")
        ));
    }

    private void createMarketOrder(
            String token,
            Long simulationId,
            String side,
            String margin,
            int leverage
    ) throws Exception {
        mockMvc.perform(post("/api/simulations/{simulationId}/orders/market", simulationId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header(IDEMPOTENCY_KEY_HEADER, idempotencyKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "side": "%s",
                                  "margin": %s,
                                  "leverage": %d
                                }
                                """.formatted(side, margin, leverage)))
                .andExpect(status().isCreated());
        clearPersistenceContext();
    }

    private void closeAllPosition(String token, Long simulationId) throws Exception {
        mockMvc.perform(post("/api/simulations/{simulationId}/positions/close-all", simulationId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header(IDEMPOTENCY_KEY_HEADER, idempotencyKey())
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isCreated());
        clearPersistenceContext();
    }

    private void changeSimulationCurrentTime(String username, LocalDateTime currentTime) {
        User user = userRepository.findByUsername(username).orElseThrow();
        Simulation simulation = simulationRepository.findByUserIdAndStatus(user.getId(), SimulationStatus.ACTIVE)
                .orElseThrow();
        simulation.changeCurrentTime(currentTime);
        simulationRepository.saveAndFlush(simulation);
    }

    private Simulation closeSimulation(Long simulationId) {
        Simulation simulation = simulationRepository.findById(simulationId).orElseThrow();
        simulation.finish(price("100000.00000000"), BigDecimal.ZERO, simulation.getCurrentTime());
        return simulationRepository.saveAndFlush(simulation);
    }

    private void saveStats(Simulation simulation) {
        simulationStatsRepository.saveAndFlush(SimulationStats.create(
                simulation,
                0,
                0,
                0,
                0,
                0,
                0,
                0,
                price("0.0000"),
                price("0.0000"),
                null,
                null,
                null,
                null,
                null,
                null
        ));
    }

    private void saveCandle(Asset asset, LocalDateTime openTime) {
        saveCandle(asset, openTime, "100.5");
    }

    private void saveCandle(Asset asset, LocalDateTime openTime, String closePrice) {
        saveCandle(asset, "1m", openTime, closePrice);
    }

    private void saveCandle(Asset asset, String timeframe, LocalDateTime openTime, String closePrice) {
        BigDecimal close = price(closePrice);
        candleRepository.save(Candle.create(
                asset,
                timeframe,
                openTime,
                openTime.plusMinutes(minutesOf(timeframe)).minusSeconds(1),
                close,
                close.add(BigDecimal.ONE),
                close.subtract(BigDecimal.ONE),
                close,
                price("10"),
                price("1000")
        ));
    }

    private long minutesOf(String timeframe) {
        return switch (timeframe) {
            case "5m" -> 5L;
            case "15m" -> 15L;
            case "30m" -> 30L;
            case "1h" -> 60L;
            case "6h" -> 360L;
            case "1d" -> 1_440L;
            default -> 1L;
        };
    }

    private BigDecimal price(String value) {
        return new BigDecimal(value);
    }

    private void clearPersistenceContext() {
        entityManager.flush();
        entityManager.clear();
    }

    private String uniqueUsername() {
        return "user_" + UUID.randomUUID().toString().replace("-", "");
    }

    private String idempotencyKey() {
        return UUID.randomUUID().toString();
    }

    @TestConfiguration
    static class SimulationApiE2ETestConfig {

        @Bean
        @Primary
        FakeAiReportClient fakeAiReportClient() {
            return new FakeAiReportClient();
        }
    }

    static class FakeAiReportClient implements AiReportClient {

        private String nextSummary = "AI report";
        private AiReportClientException exception;

        @Override
        public AiReportResult generate(AiReportPrompt prompt) {
            if (exception != null) {
                throw exception;
            }
            return com.goldenhamster.whatif.support.AiReportTestData.result(nextSummary);
        }

        private void reset() {
            nextSummary = "AI report";
            exception = null;
        }
    }
}
