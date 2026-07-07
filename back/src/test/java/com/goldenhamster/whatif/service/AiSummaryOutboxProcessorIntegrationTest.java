package com.goldenhamster.whatif.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.goldenhamster.whatif.client.AiReportClient;
import com.goldenhamster.whatif.dto.ai.AiReportPrompt;
import com.goldenhamster.whatif.dto.outbox.AiSummaryRequestedPayload;
import com.goldenhamster.whatif.entity.AiSummary;
import com.goldenhamster.whatif.entity.AiSummaryStatus;
import com.goldenhamster.whatif.entity.Asset;
import com.goldenhamster.whatif.entity.OutboxEvent;
import com.goldenhamster.whatif.entity.OutboxEventStatus;
import com.goldenhamster.whatif.entity.OutboxEventType;
import com.goldenhamster.whatif.entity.Simulation;
import com.goldenhamster.whatif.entity.SimulationStats;
import com.goldenhamster.whatif.entity.User;
import com.goldenhamster.whatif.exception.ai.AiReportClientException;
import com.goldenhamster.whatif.repository.AiSummaryRepository;
import com.goldenhamster.whatif.repository.AssetRepository;
import com.goldenhamster.whatif.repository.OutboxEventRepository;
import com.goldenhamster.whatif.repository.SimulationRepository;
import com.goldenhamster.whatif.repository.SimulationStatsRepository;
import com.goldenhamster.whatif.repository.UserRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@SpringBootTest
class AiSummaryOutboxProcessorIntegrationTest {

    private static final String AGGREGATE_TYPE_SIMULATION = "SIMULATION";

    @Autowired
    private AiSummaryOutboxProcessor aiSummaryOutboxProcessor;

    @Autowired
    private OutboxEventService outboxEventService;

    @Autowired
    private OutboxEventRepository outboxEventRepository;

    @Autowired
    private AiSummaryRepository aiSummaryRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AssetRepository assetRepository;

    @Autowired
    private SimulationRepository simulationRepository;

    @Autowired
    private SimulationStatsRepository simulationStatsRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private FakeAiReportClient fakeAiReportClient;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        cleanDatabase();
        fakeAiReportClient.reset();
    }

    @Test
    void outbox_event를_처리하면_ai_summary를_생성하고_event를_COMPLETED로_변경한다() {
        User user = saveUser();
        Asset asset = assetRepository.save(Asset.create(uniqueSymbol(), "Bitcoin"));
        Simulation simulation = saveClosedSimulation(user, asset);
        saveStats(simulation);
        outboxEventService.createAiSummaryRequested(user.getId(), simulation.getId());
        fakeAiReportClient.nextSummary = "Outbox로 생성된 AI 리포트";

        aiSummaryOutboxProcessor.processAvailableEvents();

        AiSummary aiSummary = aiSummaryRepository.findBySimulationId(simulation.getId()).orElseThrow();
        OutboxEvent outboxEvent = findOutboxEvent(simulation.getId());
        assertThat(aiSummary.getStatus()).isEqualTo(AiSummaryStatus.COMPLETED);
        assertThat(aiSummary.getSummary()).isEqualTo("Outbox로 생성된 AI 리포트");
        assertThat(outboxEvent.getStatus()).isEqualTo(OutboxEventStatus.COMPLETED);
        assertThat(outboxEvent.getProcessedAt()).isNotNull();
        assertThat(fakeAiReportClient.callCount).isEqualTo(1);
    }

    @Test
    void 재시도_가능한_실패는_event를_PENDING으로_되돌리고_다음_처리에서_다시_시도한다() {
        User user = saveUser();
        Asset asset = assetRepository.save(Asset.create(uniqueSymbol(), "Bitcoin"));
        Simulation simulation = saveClosedSimulation(user, asset);
        saveStats(simulation);
        outboxEventService.createAiSummaryRequested(user.getId(), simulation.getId());
        fakeAiReportClient.exception = new AiReportClientException("OpenAI 연결에 실패했습니다.");

        aiSummaryOutboxProcessor.processAvailableEvents();

        OutboxEvent failedOnce = findOutboxEvent(simulation.getId());
        AiSummary failedSummary = aiSummaryRepository.findBySimulationId(simulation.getId()).orElseThrow();
        assertThat(failedOnce.getStatus()).isEqualTo(OutboxEventStatus.PENDING);
        assertThat(failedOnce.getRetryCount()).isEqualTo(1);
        assertThat(failedSummary.getStatus()).isEqualTo(AiSummaryStatus.FAILED);

        fakeAiReportClient.reset();
        fakeAiReportClient.nextSummary = "재시도 성공";
        aiSummaryOutboxProcessor.processAvailableEvents();

        OutboxEvent completed = findOutboxEvent(simulation.getId());
        AiSummary completedSummary = aiSummaryRepository.findBySimulationId(simulation.getId()).orElseThrow();
        assertThat(completed.getStatus()).isEqualTo(OutboxEventStatus.COMPLETED);
        assertThat(completedSummary.getStatus()).isEqualTo(AiSummaryStatus.COMPLETED);
        assertThat(completedSummary.getSummary()).isEqualTo("재시도 성공");
        assertThat(fakeAiReportClient.callCount).isEqualTo(1);
    }

    @Test
    void PROCESSING_event가_timeout되면_PENDING_ai_summary를_다시_시작해_복구한다() throws Exception {
        User user = saveUser();
        Asset asset = assetRepository.save(Asset.create(uniqueSymbol(), "Bitcoin"));
        Simulation simulation = saveClosedSimulation(user, asset);
        saveStats(simulation);
        aiSummaryRepository.saveAndFlush(AiSummary.pending(simulation));
        OutboxEvent outboxEvent = outboxEventRepository.saveAndFlush(OutboxEvent.create(
                OutboxEventType.AI_SUMMARY_REQUESTED,
                AGGREGATE_TYPE_SIMULATION,
                simulation.getId(),
                payload(user.getId(), simulation.getId()),
                LocalDateTime.now().minusMinutes(10)
        ));
        outboxEvent.claim(LocalDateTime.now().minusMinutes(10));
        outboxEventRepository.saveAndFlush(outboxEvent);
        fakeAiReportClient.nextSummary = "복구 후 생성";

        aiSummaryOutboxProcessor.processAvailableEvents();

        AiSummary aiSummary = aiSummaryRepository.findBySimulationId(simulation.getId()).orElseThrow();
        OutboxEvent recovered = findOutboxEvent(simulation.getId());
        assertThat(aiSummary.getStatus()).isEqualTo(AiSummaryStatus.COMPLETED);
        assertThat(aiSummary.getSummary()).isEqualTo("복구 후 생성");
        assertThat(recovered.getStatus()).isEqualTo(OutboxEventStatus.COMPLETED);
        assertThat(fakeAiReportClient.callCount).isEqualTo(1);
    }

    @Test
    void 아직_진행중인_PENDING_ai_summary가_있으면_호출을_중복하지_않고_event만_뒤로_미룬다() {
        User user = saveUser();
        Asset asset = assetRepository.save(Asset.create(uniqueSymbol(), "Bitcoin"));
        Simulation simulation = saveClosedSimulation(user, asset);
        saveStats(simulation);
        aiSummaryRepository.saveAndFlush(AiSummary.pending(simulation));
        outboxEventService.createAiSummaryRequested(user.getId(), simulation.getId());

        aiSummaryOutboxProcessor.processAvailableEvents();

        OutboxEvent postponed = findOutboxEvent(simulation.getId());
        AiSummary aiSummary = aiSummaryRepository.findBySimulationId(simulation.getId()).orElseThrow();
        assertThat(postponed.getStatus()).isEqualTo(OutboxEventStatus.PENDING);
        assertThat(postponed.getRetryCount()).isZero();
        assertThat(postponed.getFailureReason()).isEqualTo("AI 리포트 생성이 이미 진행 중입니다.");
        assertThat(aiSummary.getStatus()).isEqualTo(AiSummaryStatus.PENDING);
        assertThat(fakeAiReportClient.callCount).isZero();
    }

    private OutboxEvent findOutboxEvent(Long simulationId) {
        return outboxEventRepository.findByEventTypeAndAggregateTypeAndAggregateId(
                OutboxEventType.AI_SUMMARY_REQUESTED,
                AGGREGATE_TYPE_SIMULATION,
                simulationId
        ).orElseThrow();
    }

    private String payload(Long userId, Long simulationId) throws JsonProcessingException {
        return objectMapper.writeValueAsString(AiSummaryRequestedPayload.of(userId, simulationId));
    }

    private User saveUser() {
        String username = "outbox_processor_" + UUID.randomUUID().toString().replace("-", "");
        return userRepository.save(User.create(username, "password", "이삭"));
    }

    private Simulation saveClosedSimulation(User user, Asset asset) {
        LocalDateTime startTime = LocalDateTime.of(2021, 1, 1, 0, 0);
        Simulation simulation = simulationRepository.save(Simulation.create(
                user,
                asset,
                startTime,
                price("100000.00000000")
        ));
        LocalDateTime endTime = startTime.plusHours(1);
        simulation.changeCurrentTime(endTime);
        simulation.finish(price("105000.00000000"), price("5.0000"), endTime);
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
                price("5.0000"),
                null,
                null,
                null,
                null,
                null,
                null
        ));
    }

    private BigDecimal price(String value) {
        return new BigDecimal(value);
    }

    private String uniqueSymbol() {
        return "BTC" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }

    private void cleanDatabase() {
        jdbcTemplate.execute("SET REFERENTIAL_INTEGRITY FALSE");
        jdbcTemplate.execute("TRUNCATE TABLE outbox_events");
        jdbcTemplate.execute("TRUNCATE TABLE idempotency_keys");
        jdbcTemplate.execute("TRUNCATE TABLE ai_summaries");
        jdbcTemplate.execute("TRUNCATE TABLE simulation_stats");
        jdbcTemplate.execute("TRUNCATE TABLE positions");
        jdbcTemplate.execute("TRUNCATE TABLE orders");
        jdbcTemplate.execute("TRUNCATE TABLE candles");
        jdbcTemplate.execute("TRUNCATE TABLE simulations");
        jdbcTemplate.execute("TRUNCATE TABLE accounts");
        jdbcTemplate.execute("TRUNCATE TABLE assets");
        jdbcTemplate.execute("TRUNCATE TABLE users");
        jdbcTemplate.execute("SET REFERENTIAL_INTEGRITY TRUE");
    }

    @TestConfiguration
    static class AiSummaryOutboxProcessorIntegrationTestConfig {

        @Bean
        @Primary
        FakeAiReportClient fakeAiReportClient() {
            return new FakeAiReportClient();
        }
    }

    static class FakeAiReportClient implements AiReportClient {

        private String nextSummary = "AI 리포트";
        private AiReportClientException exception;
        private int callCount;

        @Override
        public String generate(AiReportPrompt prompt) {
            callCount++;
            if (exception != null) {
                throw exception;
            }
            return nextSummary;
        }

        private void reset() {
            nextSummary = "AI 리포트";
            exception = null;
            callCount = 0;
        }
    }
}
