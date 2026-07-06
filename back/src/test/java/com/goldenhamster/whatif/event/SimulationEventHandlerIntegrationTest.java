package com.goldenhamster.whatif.event;

import static org.assertj.core.api.Assertions.assertThat;

import com.goldenhamster.whatif.client.AiReportClient;
import com.goldenhamster.whatif.dto.ai.AiReportPrompt;
import com.goldenhamster.whatif.entity.Account;
import com.goldenhamster.whatif.entity.AiSummary;
import com.goldenhamster.whatif.entity.AiSummaryStatus;
import com.goldenhamster.whatif.entity.Asset;
import com.goldenhamster.whatif.entity.Candle;
import com.goldenhamster.whatif.entity.Simulation;
import com.goldenhamster.whatif.entity.User;
import com.goldenhamster.whatif.exception.ai.AiReportClientException;
import com.goldenhamster.whatif.repository.AccountRepository;
import com.goldenhamster.whatif.repository.AiSummaryRepository;
import com.goldenhamster.whatif.repository.AssetRepository;
import com.goldenhamster.whatif.repository.CandleRepository;
import com.goldenhamster.whatif.repository.SimulationRepository;
import com.goldenhamster.whatif.repository.UserRepository;
import com.goldenhamster.whatif.service.SimulationService;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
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
class SimulationEventHandlerIntegrationTest {

    @Autowired
    private SimulationService simulationService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private AssetRepository assetRepository;

    @Autowired
    private CandleRepository candleRepository;

    @Autowired
    private SimulationRepository simulationRepository;

    @Autowired
    private AiSummaryRepository aiSummaryRepository;

    @Autowired
    private FakeAiReportClient fakeAiReportClient;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        cleanDatabase();
        fakeAiReportClient.reset();
    }

    @AfterEach
    void tearDown() {
        cleanDatabase();
    }

    @Test
    void simulation_종료가_commit되면_ai_summary를_비동기로_생성한다() throws Exception {
        User user = createUserWithAccount();
        Asset asset = assetRepository.save(Asset.create(uniqueSymbol(), "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        saveCandles(asset, start, 10);
        Simulation simulation = simulationRepository.save(Simulation.create(
                user,
                asset,
                start,
                price("100000.00000000")
        ));
        simulation.changeCurrentTime(start.plusMinutes(10));
        simulation = simulationRepository.saveAndFlush(simulation);
        fakeAiReportClient.nextSummary = "자동 생성된 AI 리포트";

        simulationService.finishSimulationByUserId(user.getId());

        AiSummary saved = awaitAiSummaryStatus(simulation.getId(), AiSummaryStatus.COMPLETED);
        assertThat(saved.getStatus()).isEqualTo(AiSummaryStatus.COMPLETED);
        assertThat(saved.getSummary()).isEqualTo("자동 생성된 AI 리포트");
        assertThat(saved.getFailureReason()).isNull();
        assertThat(fakeAiReportClient.callCount()).isEqualTo(1);
    }

    @Test
    void 자동_ai_summary_생성이_실패하면_FAILED로_저장한다() throws Exception {
        User user = createUserWithAccount();
        Asset asset = assetRepository.save(Asset.create(uniqueSymbol(), "Bitcoin"));
        LocalDateTime start = LocalDateTime.of(2021, 1, 1, 0, 0);
        saveCandles(asset, start, 10);
        Simulation simulation = simulationRepository.save(Simulation.create(
                user,
                asset,
                start,
                price("100000.00000000")
        ));
        simulation.changeCurrentTime(start.plusMinutes(10));
        simulation = simulationRepository.saveAndFlush(simulation);
        fakeAiReportClient.exception = new AiReportClientException("OpenAI 리포트 생성 요청이 실패했습니다.");

        simulationService.finishSimulationByUserId(user.getId());

        AiSummary saved = awaitAiSummaryStatus(simulation.getId(), AiSummaryStatus.FAILED);
        assertThat(saved.getStatus()).isEqualTo(AiSummaryStatus.FAILED);
        assertThat(saved.getSummary()).isNull();
        assertThat(saved.getFailureReason()).isEqualTo("OpenAI 리포트 생성 요청이 실패했습니다.");
        assertThat(fakeAiReportClient.callCount()).isEqualTo(1);
    }

    private User createUserWithAccount() {
        User user = userRepository.save(User.create(uniqueUsername(), "password", "이삭"));
        accountRepository.save(Account.createInitial(user, price("100000.00000000")));
        return user;
    }

    private void saveCandles(Asset asset, LocalDateTime start, int count) {
        for (int index = 0; index < count; index++) {
            BigDecimal close = price(String.valueOf(100 + index));
            candleRepository.save(Candle.create(
                    asset,
                    "1m",
                    start.plusMinutes(index),
                    start.plusMinutes(index).plusSeconds(59),
                    close,
                    close,
                    close,
                    close,
                    price("10.00000000"),
                    price("1000.00000000")
            ));
        }
    }

    private AiSummary awaitAiSummaryStatus(
            Long simulationId,
            AiSummaryStatus expectedStatus
    ) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 2_000L;
        while (System.currentTimeMillis() < deadline) {
            AiSummary aiSummary = aiSummaryRepository.findBySimulationId(simulationId)
                    .orElse(null);
            if (aiSummary != null && aiSummary.getStatus() == expectedStatus) {
                return aiSummary;
            }

            Thread.sleep(50L);
        }

        AiSummary aiSummary = aiSummaryRepository.findBySimulationId(simulationId)
                .orElseThrow();
        throw new AssertionError(
                "AI summary status가 " + expectedStatus + "로 변경되지 않았습니다. actual=" + aiSummary.getStatus()
        );
    }

    private void cleanDatabase() {
        jdbcTemplate.execute("SET REFERENTIAL_INTEGRITY FALSE");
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

    private BigDecimal price(String value) {
        return new BigDecimal(value);
    }

    private String uniqueUsername() {
        return "event_user_" + UUID.randomUUID().toString().replace("-", "");
    }

    private String uniqueSymbol() {
        return "BTC" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }

    @TestConfiguration
    static class SimulationEventHandlerIntegrationTestConfig {

        @Bean
        @Primary
        FakeAiReportClient fakeAiReportClient() {
            return new FakeAiReportClient();
        }
    }

    static class FakeAiReportClient implements AiReportClient {

        private String nextSummary = "AI 리포트";
        private AiReportClientException exception;
        private final AtomicInteger callCount = new AtomicInteger();

        @Override
        public String generate(AiReportPrompt prompt) {
            callCount.incrementAndGet();
            if (exception != null) {
                throw exception;
            }
            return nextSummary;
        }

        private int callCount() {
            return callCount.get();
        }

        private void reset() {
            nextSummary = "AI 리포트";
            exception = null;
            callCount.set(0);
        }
    }
}
