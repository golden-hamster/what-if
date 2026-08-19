package com.goldenhamster.whatif.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.goldenhamster.whatif.client.AiReportClient;
import com.goldenhamster.whatif.config.AsyncConfig;
import com.goldenhamster.whatif.config.OutboxProperties;
import com.goldenhamster.whatif.dto.ai.AiReportPrompt;
import com.goldenhamster.whatif.dto.ai.AiReportResult;
import com.goldenhamster.whatif.dto.outbox.AiReportRequestedPayload;
import com.goldenhamster.whatif.dto.outbox.OutboxEventJob;
import com.goldenhamster.whatif.entity.AiReport;
import com.goldenhamster.whatif.entity.AiReportStatus;
import com.goldenhamster.whatif.entity.Asset;
import com.goldenhamster.whatif.entity.OutboxEvent;
import com.goldenhamster.whatif.entity.OutboxEventStatus;
import com.goldenhamster.whatif.entity.OutboxEventType;
import com.goldenhamster.whatif.entity.Simulation;
import com.goldenhamster.whatif.entity.SimulationStats;
import com.goldenhamster.whatif.entity.User;
import com.goldenhamster.whatif.exception.ai.AiReportClientException;
import com.goldenhamster.whatif.repository.AiReportRepository;
import com.goldenhamster.whatif.repository.AssetRepository;
import com.goldenhamster.whatif.repository.OutboxEventRepository;
import com.goldenhamster.whatif.repository.SimulationRepository;
import com.goldenhamster.whatif.repository.SimulationStatsRepository;
import com.goldenhamster.whatif.repository.UserRepository;
import jakarta.persistence.EntityManager;
import com.goldenhamster.whatif.support.TestTags;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.transaction.support.TransactionTemplate;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@SpringBootTest(properties = "outbox.max-in-flight=3")
@Tag(TestTags.INTEGRATION)
class AiReportOutboxProcessorIntegrationTest {

    private static final String AGGREGATE_TYPE_SIMULATION = "SIMULATION";
    private static final int EVENT_COUNT = 10;

    @Autowired
    private AiReportOutboxProcessor aiReportOutboxProcessor;

    @Autowired
    private OutboxEventService outboxEventService;

    @Autowired
    private OutboxEventRepository outboxEventRepository;

    @Autowired
    private AiReportRepository aiReportRepository;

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
    private AiReportStateService aiReportStateService;

    @Autowired
    private AiReportOutboxFinalizationService finalizationService;

    @Autowired
    private AiReportContextService aiReportContextService;

    @Autowired
    private AiReportPromptBuilder aiReportPromptBuilder;

    @Autowired
    private OutboxProperties outboxProperties;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    @Qualifier(AsyncConfig.AI_REPORT_TASK_EXECUTOR)
    private ThreadPoolTaskExecutor taskExecutor;

    @BeforeEach
    void setUp() throws InterruptedException {
        awaitWorkerIdle();
        cleanDatabase();
        fakeAiReportClient.reset();
    }

    @AfterEach
    void tearDown() throws InterruptedException {
        fakeAiReportClient.releaseCalls(EVENT_COUNT);
        awaitWorkerIdle();
    }

    @Test
    void outbox_event를_처리하면_PENDING_ai_report와_event를_COMPLETED로_변경한다() throws InterruptedException {
        User user = saveUser();
        Asset asset = assetRepository.save(Asset.create(uniqueSymbol(), "Bitcoin"));
        Simulation simulation = saveClosedSimulation(user, asset);
        saveStats(simulation);
        savePendingAiReport(simulation);
        outboxEventService.createAiReportRequested(user.getId(), simulation.getId());
        fakeAiReportClient.nextSummary = "Outbox로 생성된 AI 리포트";

        processNextAvailableEvent(aiReportOutboxProcessor);
        awaitOutboxStatusCount(OutboxEventStatus.COMPLETED, 1);

        AiReport aiReport = aiReportRepository.findBySimulationId(simulation.getId()).orElseThrow();
        OutboxEvent outboxEvent = findOutboxEvent(simulation.getId());
        assertThat(aiReport.getStatus()).isEqualTo(AiReportStatus.COMPLETED);
        assertThat(aiReport.getOverallAssessment()).isEqualTo("Outbox로 생성된 AI 리포트");
        assertThat(outboxEvent.getStatus()).isEqualTo(OutboxEventStatus.COMPLETED);
        assertThat(outboxEvent.getProcessedAt()).isNotNull();
        assertThat(fakeAiReportClient.callCount.get()).isEqualTo(1);
    }

    @Test
    void 재시도_가능한_실패는_event를_PENDING으로_되돌리고_다음_처리에서_다시_시도한다()
            throws InterruptedException {
        User user = saveUser();
        Asset asset = assetRepository.save(Asset.create(uniqueSymbol(), "Bitcoin"));
        Simulation simulation = saveClosedSimulation(user, asset);
        saveStats(simulation);
        savePendingAiReport(simulation);
        outboxEventService.createAiReportRequested(user.getId(), simulation.getId());
        fakeAiReportClient.exception = new AiReportClientException("OpenAI 연결에 실패했습니다.");

        processNextAvailableEvent(aiReportOutboxProcessor);
        awaitCondition(() -> {
            OutboxEvent event = findOutboxEvent(simulation.getId());
            return event.getStatus() == OutboxEventStatus.PENDING && event.getRetryCount() == 1;
        });

        OutboxEvent failedOnce = findOutboxEvent(simulation.getId());
        AiReport retryingSummary = aiReportRepository.findBySimulationId(simulation.getId()).orElseThrow();
        assertThat(failedOnce.getStatus()).isEqualTo(OutboxEventStatus.PENDING);
        assertThat(failedOnce.getRetryCount()).isEqualTo(1);
        assertThat(retryingSummary.getStatus()).isEqualTo(AiReportStatus.PENDING);

        awaitWorkerIdle();
        fakeAiReportClient.reset();
        fakeAiReportClient.nextSummary = "재시도 성공";
        processNextAvailableEvent(aiReportOutboxProcessor);
        awaitOutboxStatusCount(OutboxEventStatus.COMPLETED, 1);

        OutboxEvent completed = findOutboxEvent(simulation.getId());
        AiReport completedSummary = aiReportRepository.findBySimulationId(simulation.getId()).orElseThrow();
        assertThat(completed.getStatus()).isEqualTo(OutboxEventStatus.COMPLETED);
        assertThat(completedSummary.getStatus()).isEqualTo(AiReportStatus.COMPLETED);
        assertThat(completedSummary.getOverallAssessment()).isEqualTo("재시도 성공");
        assertThat(fakeAiReportClient.callCount.get()).isEqualTo(1);
    }

    @Test
    void 재시도_횟수를_소진하면_outbox와_ai_report를_함께_FAILED로_확정한다() throws Exception {
        User user = saveUser();
        Asset asset = assetRepository.save(Asset.create(uniqueSymbol(), "Bitcoin"));
        Simulation simulation = saveClosedSimulation(user, asset);
        saveStats(simulation);
        savePendingAiReport(simulation);
        outboxEventService.createAiReportRequested(user.getId(), simulation.getId());
        fakeAiReportClient.exception = new AiReportClientException("계속되는 OpenAI 연결 실패");

        for (int attempt = 1; attempt <= 3; attempt++) {
            processNextAvailableEvent(aiReportOutboxProcessor);
            int expectedRetryCount = attempt;
            OutboxEventStatus expectedStatus = attempt < 3
                    ? OutboxEventStatus.PENDING
                    : OutboxEventStatus.FAILED;
            awaitCondition(() -> {
                OutboxEvent event = findOutboxEvent(simulation.getId());
                return event.getStatus() == expectedStatus
                        && event.getRetryCount() == expectedRetryCount;
            });
            awaitWorkerIdle();

            if (attempt < 3) {
                assertThat(aiReportRepository.findBySimulationId(simulation.getId()).orElseThrow().getStatus())
                        .isEqualTo(AiReportStatus.PENDING);
                jdbcTemplate.update(
                        "UPDATE outbox_events SET next_retry_at = ? WHERE aggregate_id = ?",
                        LocalDateTime.now().minusSeconds(1),
                        simulation.getId()
                );
            }
        }

        OutboxEvent failedEvent = findOutboxEvent(simulation.getId());
        AiReport failedSummary = aiReportRepository.findBySimulationId(simulation.getId()).orElseThrow();
        assertThat(failedEvent.getStatus()).isEqualTo(OutboxEventStatus.FAILED);
        assertThat(failedEvent.getRetryCount()).isEqualTo(3);
        assertThat(failedSummary.getStatus()).isEqualTo(AiReportStatus.FAILED);
        assertThat(failedSummary.getFailureReason()).isEqualTo("계속되는 OpenAI 연결 실패");
        assertThat(fakeAiReportClient.callCount.get()).isEqualTo(3);
    }

    @Test
    void PROCESSING_event가_timeout되면_PENDING_ai_report를_다시_시작해_복구한다() throws Exception {
        User user = saveUser();
        Asset asset = assetRepository.save(Asset.create(uniqueSymbol(), "Bitcoin"));
        Simulation simulation = saveClosedSimulation(user, asset);
        saveStats(simulation);
        aiReportRepository.saveAndFlush(AiReport.pending(simulation));
        OutboxEvent outboxEvent = outboxEventRepository.saveAndFlush(OutboxEvent.create(
                OutboxEventType.AI_REPORT_REQUESTED,
                AGGREGATE_TYPE_SIMULATION,
                simulation.getId(),
                payload(user.getId(), simulation.getId()),
                LocalDateTime.now().minusMinutes(10)
        ));
        outboxEvent.claim(LocalDateTime.now().minusMinutes(10));
        outboxEventRepository.saveAndFlush(outboxEvent);
        fakeAiReportClient.nextSummary = "복구 후 생성";

        processNextAvailableEvent(aiReportOutboxProcessor);
        awaitOutboxStatusCount(OutboxEventStatus.COMPLETED, 1);

        AiReport aiReport = aiReportRepository.findBySimulationId(simulation.getId()).orElseThrow();
        OutboxEvent recovered = findOutboxEvent(simulation.getId());
        assertThat(aiReport.getStatus()).isEqualTo(AiReportStatus.COMPLETED);
        assertThat(aiReport.getOverallAssessment()).isEqualTo("복구 후 생성");
        assertThat(recovered.getStatus()).isEqualTo(OutboxEventStatus.COMPLETED);
        assertThat(fakeAiReportClient.callCount.get()).isEqualTo(1);
    }

    @Test
    void stale_event를_재선점하면_fencing_token을_증가시켜_처리한다() throws Exception {
        User user = saveUser();
        Asset asset = assetRepository.save(Asset.create(uniqueSymbol(), "Bitcoin"));
        Simulation simulation = saveClosedSimulation(user, asset);
        saveStats(simulation);
        aiReportRepository.saveAndFlush(AiReport.pending(simulation));
        OutboxEvent outboxEvent = outboxEventRepository.saveAndFlush(OutboxEvent.create(
                OutboxEventType.AI_REPORT_REQUESTED,
                AGGREGATE_TYPE_SIMULATION,
                simulation.getId(),
                payload(user.getId(), simulation.getId()),
                LocalDateTime.now().minusMinutes(10)
        ));
        outboxEvent.claim(LocalDateTime.now().minusMinutes(10));
        outboxEventRepository.saveAndFlush(outboxEvent);
        long initialFencingToken = outboxEvent.getFencingToken();
        fakeAiReportClient.nextSummary = "재개 후 생성";

        AiReportOutboxProcessor nextProcessor = createProcessor(fakeAiReportClient);
        processNextAvailableEvent(nextProcessor);

        AiReport aiReport = aiReportRepository.findBySimulationId(simulation.getId()).orElseThrow();
        OutboxEvent completed = findOutboxEvent(simulation.getId());
        assertThat(completed.getStatus()).isEqualTo(OutboxEventStatus.COMPLETED);
        assertThat(completed.getRetryCount()).isZero();
        assertThat(completed.getFencingToken()).isEqualTo(initialFencingToken + 1L);
        assertThat(aiReport.getStatus()).isEqualTo(AiReportStatus.COMPLETED);
        assertThat(aiReport.getOverallAssessment()).isEqualTo("재개 후 생성");
        assertThat(fakeAiReportClient.callCount.get()).isEqualTo(1);
    }

    @Test
    void worker_concurrency만큼만_event를_claim하고_동시에_실행한다() throws Exception {
        saveOutboxEvents(EVENT_COUNT);
        fakeAiReportClient.blockCalls(3);

        try {
            for (int index = 0; index < 3; index++) {
                taskExecutor.execute(this::processNextAvailableEvent);
            }
            assertThat(fakeAiReportClient.awaitBlockedCalls(Duration.ofSeconds(5))).isTrue();
            assertThat(countOutboxStatus(OutboxEventStatus.PROCESSING)).isEqualTo(3);
            assertThat(countOutboxStatus(OutboxEventStatus.PENDING)).isEqualTo(7);
            assertThat(fakeAiReportClient.maxActiveCalls.get()).isEqualTo(3);

            assertThat(countOutboxStatus(OutboxEventStatus.PROCESSING)).isEqualTo(3);
            assertThat(countOutboxStatus(OutboxEventStatus.PENDING)).isEqualTo(7);

            fakeAiReportClient.releaseCalls(1);
            awaitOutboxStatusCount(OutboxEventStatus.COMPLETED, 1);
            awaitCondition(() -> taskExecutor.getActiveCount() == 2);

            taskExecutor.execute(this::processNextAvailableEvent);
            awaitCondition(() -> fakeAiReportClient.callCount.get() == 4);
            assertThat(countOutboxStatus(OutboxEventStatus.PROCESSING)).isEqualTo(3);
            assertThat(countOutboxStatus(OutboxEventStatus.PENDING)).isEqualTo(6);
            assertThat(countOutboxStatus(OutboxEventStatus.COMPLETED)).isEqualTo(1);
            assertThat(fakeAiReportClient.maxActiveCalls.get()).isEqualTo(3);
        } finally {
            fakeAiReportClient.releaseCalls(EVENT_COUNT);
        }
        awaitOutboxStatusCount(OutboxEventStatus.COMPLETED, 4);
    }

    @Test
    void 재선점한_worker가_완료한_뒤_이전_worker가_실패해도_완료_상태를_되돌리지_않는다() throws Exception {
        User user = saveUser();
        Asset asset = assetRepository.save(Asset.create(uniqueSymbol(), "Bitcoin"));
        Simulation simulation = saveClosedSimulation(user, asset);
        saveStats(simulation);
        savePendingAiReport(simulation);
        outboxEventService.createAiReportRequested(user.getId(), simulation.getId());

        CountDownLatch workerAStarted = new CountDownLatch(1);
        CountDownLatch releaseWorkerA = new CountDownLatch(1);
        ExecutorService workerAExecutor = Executors.newSingleThreadExecutor();
        ExecutorService workerBExecutor = Executors.newSingleThreadExecutor();
        AiReportOutboxProcessor workerA = createProcessor(prompt -> {
            workerAStarted.countDown();
            awaitLatch(releaseWorkerA);
            throw new AiReportClientException("이전 worker의 늦은 실패");
        });
        AiReportOutboxProcessor workerB = createProcessor(
                prompt -> com.goldenhamster.whatif.support.AiReportTestData.result("재선점한 worker의 리포트")
        );

        try {
            workerAExecutor.submit(() -> processNextAvailableEvent(workerA));
            assertThat(workerAStarted.await(5, TimeUnit.SECONDS)).isTrue();

            OutboxEvent claimedByWorkerA = findOutboxEvent(simulation.getId());
            long workerAFencingToken = claimedByWorkerA.getFencingToken();
            assertThat(workerAFencingToken).isEqualTo(1L);
            jdbcTemplate.update(
                    "UPDATE outbox_events SET processing_started_at = ? WHERE id = ?",
                    LocalDateTime.now().minusMinutes(10),
                    claimedByWorkerA.getId()
            );

            workerBExecutor.submit(() -> processNextAvailableEvent(workerB));
            awaitOutboxStatusCount(OutboxEventStatus.COMPLETED, 1);
            assertThat(findOutboxEvent(simulation.getId()).getFencingToken())
                    .isEqualTo(workerAFencingToken + 1L);
            assertThat(aiReportRepository.findBySimulationId(simulation.getId()).orElseThrow().getOverallAssessment())
                    .isEqualTo("재선점한 worker의 리포트");

            releaseWorkerA.countDown();
            workerAExecutor.shutdown();
            workerBExecutor.shutdown();
            assertThat(workerAExecutor.awaitTermination(5, TimeUnit.SECONDS)).isTrue();
            assertThat(workerBExecutor.awaitTermination(5, TimeUnit.SECONDS)).isTrue();

            OutboxEvent finalOutboxEvent = findOutboxEvent(simulation.getId());
            AiReport finalAiReport = aiReportRepository.findBySimulationId(simulation.getId()).orElseThrow();
            assertThat(finalOutboxEvent.getStatus()).isEqualTo(OutboxEventStatus.COMPLETED);
            assertThat(finalOutboxEvent.getRetryCount()).isZero();
            assertThat(finalOutboxEvent.getFailureReason()).isNull();
            assertThat(finalAiReport.getStatus()).isEqualTo(AiReportStatus.COMPLETED);
            assertThat(finalAiReport.getOverallAssessment()).isEqualTo("재선점한 worker의 리포트");
        } finally {
            releaseWorkerA.countDown();
            workerAExecutor.shutdownNow();
            workerBExecutor.shutdownNow();
        }
    }

    @Test
    void 재선점_뒤에는_이전_worker가_먼저_성공해도_리포트를_저장하지_못한다() throws Exception {
        User user = saveUser();
        Asset asset = assetRepository.save(Asset.create(uniqueSymbol(), "Bitcoin"));
        Simulation simulation = saveClosedSimulation(user, asset);
        saveStats(simulation);
        savePendingAiReport(simulation);
        outboxEventService.createAiReportRequested(user.getId(), simulation.getId());

        CountDownLatch workerAStarted = new CountDownLatch(1);
        CountDownLatch workerBStarted = new CountDownLatch(1);
        CountDownLatch releaseWorkerA = new CountDownLatch(1);
        CountDownLatch releaseWorkerB = new CountDownLatch(1);
        ExecutorService workerAExecutor = Executors.newSingleThreadExecutor();
        ExecutorService workerBExecutor = Executors.newSingleThreadExecutor();
        AiReportOutboxProcessor workerA = createProcessor(prompt -> {
            workerAStarted.countDown();
            awaitLatch(releaseWorkerA);
            return com.goldenhamster.whatif.support.AiReportTestData.result("이전 worker의 리포트");
        });
        AiReportOutboxProcessor workerB = createProcessor(prompt -> {
            workerBStarted.countDown();
            awaitLatch(releaseWorkerB);
            return com.goldenhamster.whatif.support.AiReportTestData.result("재선점한 worker의 리포트");
        });

        try {
            workerAExecutor.submit(() -> processNextAvailableEvent(workerA));
            assertThat(workerAStarted.await(5, TimeUnit.SECONDS)).isTrue();

            OutboxEvent claimedByWorkerA = findOutboxEvent(simulation.getId());
            long workerAFencingToken = claimedByWorkerA.getFencingToken();
            jdbcTemplate.update(
                    "UPDATE outbox_events SET processing_started_at = ? WHERE id = ?",
                    LocalDateTime.now().minusMinutes(10),
                    claimedByWorkerA.getId()
            );

            workerBExecutor.submit(() -> processNextAvailableEvent(workerB));
            assertThat(workerBStarted.await(5, TimeUnit.SECONDS)).isTrue();
            OutboxEvent claimedByWorkerB = findOutboxEvent(simulation.getId());
            assertThat(claimedByWorkerB.getFencingToken()).isEqualTo(workerAFencingToken + 1L);

            releaseWorkerA.countDown();
            workerAExecutor.shutdown();
            assertThat(workerAExecutor.awaitTermination(5, TimeUnit.SECONDS)).isTrue();

            OutboxEvent afterStaleSuccess = findOutboxEvent(simulation.getId());
            AiReport summaryBeforeCurrentWorkerFinishes = aiReportRepository
                    .findBySimulationId(simulation.getId())
                    .orElseThrow();
            assertThat(afterStaleSuccess.getStatus()).isEqualTo(OutboxEventStatus.PROCESSING);
            assertThat(afterStaleSuccess.getFencingToken()).isEqualTo(workerAFencingToken + 1L);
            assertThat(summaryBeforeCurrentWorkerFinishes.getStatus()).isEqualTo(AiReportStatus.PENDING);
            assertThat(summaryBeforeCurrentWorkerFinishes.getOverallAssessment()).isNull();

            releaseWorkerB.countDown();
            workerBExecutor.shutdown();
            assertThat(workerBExecutor.awaitTermination(5, TimeUnit.SECONDS)).isTrue();

            OutboxEvent finalOutboxEvent = findOutboxEvent(simulation.getId());
            AiReport finalAiReport = aiReportRepository.findBySimulationId(simulation.getId()).orElseThrow();
            assertThat(finalOutboxEvent.getStatus()).isEqualTo(OutboxEventStatus.COMPLETED);
            assertThat(finalAiReport.getStatus()).isEqualTo(AiReportStatus.COMPLETED);
            assertThat(finalAiReport.getOverallAssessment()).isEqualTo("재선점한 worker의 리포트");
        } finally {
            releaseWorkerA.countDown();
            releaseWorkerB.countDown();
            workerAExecutor.shutdownNow();
            workerBExecutor.shutdownNow();
        }
    }

    @Test
    void 최종_확정_transaction이_rollback되면_outbox와_ai_report가_모두_원래_상태로_돌아간다() {
        User user = saveUser();
        Asset asset = assetRepository.save(Asset.create(uniqueSymbol(), "Bitcoin"));
        Simulation simulation = saveClosedSimulation(user, asset);
        saveStats(simulation);
        AiReport pendingSummary = aiReportRepository.saveAndFlush(AiReport.pending(simulation));
        outboxEventService.createAiReportRequested(user.getId(), simulation.getId());
        OutboxEventJob job = claimOneProcessableEvent();

        assertThatThrownBy(() -> transactionTemplate.executeWithoutResult(status -> {
            finalizationService.complete(
                    job.eventId(),
                    job.fencingToken(),
                    pendingSummary.getId(),
                    com.goldenhamster.whatif.support.AiReportTestData.result("rollback될 리포트")
            );
            throw new IllegalStateException("강제 rollback");
        })).isInstanceOf(IllegalStateException.class)
                .hasMessage("강제 rollback");

        OutboxEvent outboxEvent = findOutboxEvent(simulation.getId());
        AiReport aiReport = aiReportRepository.findBySimulationId(simulation.getId()).orElseThrow();
        assertThat(outboxEvent.getStatus()).isEqualTo(OutboxEventStatus.PROCESSING);
        assertThat(outboxEvent.getFencingToken()).isEqualTo(job.fencingToken());
        assertThat(aiReport.getStatus()).isEqualTo(AiReportStatus.PENDING);
        assertThat(aiReport.getOverallAssessment()).isNull();
    }

    @Test
    void 소유권을_잃은_worker는_AI_호출_준비_단계에서도_summary를_변경하지_못한다() {
        User user = saveUser();
        Asset asset = assetRepository.save(Asset.create(uniqueSymbol(), "Bitcoin"));
        Simulation simulation = saveClosedSimulation(user, asset);
        saveStats(simulation);
        aiReportRepository.saveAndFlush(AiReport.failed(simulation, "현재 worker가 확정한 실패"));
        outboxEventService.createAiReportRequested(user.getId(), simulation.getId());

        OutboxEventJob staleJob = claimOneProcessableEvent();
        jdbcTemplate.update(
                "UPDATE outbox_events SET processing_started_at = ? WHERE id = ?",
                LocalDateTime.now().minusMinutes(10),
                staleJob.eventId()
        );
        OutboxEventJob currentJob = claimOneProcessableEvent();

        AiReportGenerationPreparation preparation = aiReportStateService.prepareGeneration(
                staleJob.eventId(),
                staleJob.fencingToken(),
                user.getId(),
                simulation.getId()
        );

        AiReport aiReport = aiReportRepository.findBySimulationId(simulation.getId()).orElseThrow();
        assertThat(currentJob.fencingToken()).isEqualTo(staleJob.fencingToken() + 1L);
        assertThat(preparation.isDiscarded()).isTrue();
        assertThat(aiReport.getStatus()).isEqualTo(AiReportStatus.FAILED);
        assertThat(aiReport.getFailureReason()).isEqualTo("현재 worker가 확정한 실패");
    }

    @Test
    void 처리_가능한_event는_요청한_개수까지만_한_transaction에서_선점한다() {
        saveOutboxEvents(5);

        List<OutboxEventJob> jobs = outboxEventService.claimProcessableEvents(3);

        assertThat(jobs).hasSize(3)
                .extracting(OutboxEventJob::fencingToken)
                .containsOnly(1L);
        assertThat(countOutboxStatus(OutboxEventStatus.PROCESSING)).isEqualTo(3);
        assertThat(countOutboxStatus(OutboxEventStatus.PENDING)).isEqualTo(2);
    }

    @Test
    void 실행기에_제출하지_못한_event는_retry_count_증가_없이_PENDING으로_반환한다() {
        saveOutboxEvents(1);
        OutboxEventJob firstClaim = claimOneProcessableEvent();

        assertThat(outboxEventService.releaseClaim(firstClaim.eventId(), firstClaim.fencingToken())).isTrue();

        OutboxEvent released = outboxEventRepository.findById(firstClaim.eventId()).orElseThrow();
        assertThat(released.getStatus()).isEqualTo(OutboxEventStatus.PENDING);
        assertThat(released.getRetryCount()).isZero();
        assertThat(released.getProcessingStartedAt()).isNull();

        OutboxEventJob secondClaim = claimOneProcessableEvent();
        assertThat(secondClaim.fencingToken()).isEqualTo(firstClaim.fencingToken() + 1L);
    }

    @Test
    void event_10건을_최대_3개씩_중복과_누락_없이_처리한다() throws Exception {
        saveOutboxEvents(EVENT_COUNT);
        int completedCount = 0;

        for (int waveSize : new int[]{3, 3, 3, 1}) {
            fakeAiReportClient.blockCalls(waveSize);
            for (int index = 0; index < waveSize; index++) {
                taskExecutor.execute(this::processNextAvailableEvent);
            }
            assertThat(fakeAiReportClient.awaitBlockedCalls(Duration.ofSeconds(5))).isTrue();
            fakeAiReportClient.releaseCalls(waveSize);
            completedCount += waveSize;
            awaitOutboxStatusCount(OutboxEventStatus.COMPLETED, completedCount);
            awaitWorkerIdle();
        }

        assertThat(fakeAiReportClient.callCount.get()).isEqualTo(EVENT_COUNT);
        assertThat(fakeAiReportClient.maxActiveCalls.get()).isEqualTo(3);
        assertThat(countOutboxStatus(OutboxEventStatus.COMPLETED)).isEqualTo(EVENT_COUNT);
        assertThat(countOutboxStatus(OutboxEventStatus.PENDING)).isZero();
        assertThat(countOutboxStatus(OutboxEventStatus.PROCESSING)).isZero();
        assertThat(aiReportRepository.findAll()).hasSize(EVENT_COUNT)
                .allMatch(summary -> summary.getStatus() == AiReportStatus.COMPLETED);
    }

    private OutboxEvent findOutboxEvent(Long simulationId) {
        return outboxEventRepository.findByEventTypeAndAggregateTypeAndAggregateId(
                OutboxEventType.AI_REPORT_REQUESTED,
                AGGREGATE_TYPE_SIMULATION,
                simulationId
        ).orElseThrow();
    }

    private AiReportOutboxProcessor createProcessor(AiReportClient aiReportClient) {
        AiReportGenerateService generateService = new AiReportGenerateService(
                aiReportStateService,
                finalizationService,
                outboxEventService,
                aiReportContextService,
                aiReportPromptBuilder,
                aiReportClient
        );
        return new AiReportOutboxProcessor(outboxEventService, generateService, objectMapper);
    }

    private void processNextAvailableEvent() {
        processNextAvailableEvent(aiReportOutboxProcessor);
    }

    private void processNextAvailableEvent(AiReportOutboxProcessor processor) {
        while (true) {
            List<OutboxEventJob> jobs = outboxEventService.claimProcessableEvents(1);
            if (!jobs.isEmpty()) {
                processor.process(jobs.get(0));
                return;
            }
            try {
                Thread.sleep(10L);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    private OutboxEventJob claimOneProcessableEvent() {
        for (int attempt = 0; attempt < 100; attempt++) {
            List<OutboxEventJob> jobs = outboxEventService.claimProcessableEvents(1);
            if (!jobs.isEmpty()) {
                return jobs.get(0);
            }
            try {
                Thread.sleep(10L);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        throw new IllegalStateException("처리 가능한 Outbox event를 찾지 못했습니다.");
    }

    private void awaitLatch(CountDownLatch latch) {
        try {
            if (!latch.await(10, TimeUnit.SECONDS)) {
                throw new AiReportClientException("테스트 worker 대기 시간이 초과됐습니다.");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AiReportClientException("테스트 worker 대기가 중단됐습니다.", exception);
        }
    }

    private String payload(Long userId, Long simulationId) throws JsonProcessingException {
        return objectMapper.writeValueAsString(AiReportRequestedPayload.of(userId, simulationId));
    }

    private void saveOutboxEvents(int count) {
        Asset asset = assetRepository.save(Asset.create(uniqueSymbol(), "Bitcoin"));
        for (int index = 0; index < count; index++) {
            User user = saveUser();
            Simulation simulation = saveClosedSimulation(user, asset);
            saveStats(simulation);
            savePendingAiReport(simulation);
            outboxEventService.createAiReportRequested(user.getId(), simulation.getId());
        }
    }

    private void savePendingAiReport(Simulation simulation) {
        aiReportRepository.saveAndFlush(AiReport.pending(simulation));
    }

    private long countOutboxStatus(OutboxEventStatus status) {
        return outboxEventRepository.findAll().stream()
                .filter(event -> event.getStatus() == status)
                .count();
    }

    private void awaitOutboxStatusCount(OutboxEventStatus status, long expectedCount) throws InterruptedException {
        awaitCondition(() -> countOutboxStatus(status) == expectedCount);
    }

    private void awaitWorkerIdle() throws InterruptedException {
        long deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos();
        long idleSince = 0L;
        while (System.nanoTime() < deadline) {
            boolean idle = taskExecutor.getActiveCount() == 0
                    && taskExecutor.getThreadPoolExecutor().getQueue().isEmpty();
            if (idle) {
                if (idleSince == 0L) {
                    idleSince = System.nanoTime();
                } else if (System.nanoTime() - idleSince >= Duration.ofMillis(100).toNanos()) {
                    return;
                }
            } else {
                idleSince = 0L;
            }
            Thread.sleep(10L);
        }
        assertThat(taskExecutor.getActiveCount()).isZero();
        assertThat(taskExecutor.getThreadPoolExecutor().getQueue()).isEmpty();
    }

    private void awaitCondition(BooleanSupplier condition) throws InterruptedException {
        long deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos();
        while (System.nanoTime() < deadline) {
            if (condition.getAsBoolean()) {
                return;
            }
            Thread.sleep(10L);
        }
        assertThat(condition.getAsBoolean()).isTrue();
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
        jdbcTemplate.execute("TRUNCATE TABLE position_executions");
        jdbcTemplate.execute("TRUNCATE TABLE ai_trade_evaluations");
        jdbcTemplate.execute("TRUNCATE TABLE ai_report_citations");
        jdbcTemplate.execute("TRUNCATE TABLE ai_reports");
        jdbcTemplate.execute("TRUNCATE TABLE simulation_stats");
        jdbcTemplate.execute("TRUNCATE TABLE positions");
        jdbcTemplate.execute("TRUNCATE TABLE orders");
        jdbcTemplate.execute("TRUNCATE TABLE candles");
        jdbcTemplate.execute("TRUNCATE TABLE simulations");
        jdbcTemplate.execute("TRUNCATE TABLE accounts");
        jdbcTemplate.execute("TRUNCATE TABLE assets");
        jdbcTemplate.execute("TRUNCATE TABLE users");
        jdbcTemplate.execute("SET REFERENTIAL_INTEGRITY TRUE");
        entityManager.clear();
    }

    @TestConfiguration
    static class AiReportOutboxProcessorIntegrationTestConfig {

        @Bean
        @Primary
        FakeAiReportClient fakeAiReportClient() {
            return new FakeAiReportClient();
        }
    }

    static class FakeAiReportClient implements AiReportClient {

        private volatile String nextSummary = "AI 리포트";
        private volatile AiReportClientException exception;
        private final AtomicInteger callCount = new AtomicInteger();
        private final AtomicInteger activeCalls = new AtomicInteger();
        private final AtomicInteger maxActiveCalls = new AtomicInteger();
        private volatile CountDownLatch blockedCallsStarted = new CountDownLatch(0);
        private volatile Semaphore completionPermits = new Semaphore(0);
        private volatile boolean blocking;

        @Override
        public AiReportResult generate(AiReportPrompt prompt) {
            callCount.incrementAndGet();
            int activeCallCount = activeCalls.incrementAndGet();
            maxActiveCalls.accumulateAndGet(activeCallCount, Math::max);
            blockedCallsStarted.countDown();
            try {
                awaitCompletionPermit();
                if (exception != null) {
                    throw exception;
                }
                return com.goldenhamster.whatif.support.AiReportTestData.result(nextSummary);
            } finally {
                activeCalls.decrementAndGet();
            }
        }

        private void awaitCompletionPermit() {
            if (!blocking) {
                return;
            }
            try {
                if (!completionPermits.tryAcquire(5, TimeUnit.SECONDS)) {
                    throw new AiReportClientException("fake AI 호출 대기 시간이 초과됐습니다.");
                }
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new AiReportClientException("fake AI 호출이 중단됐습니다.", exception);
            }
        }

        private void blockCalls(int expectedCallCount) {
            blocking = true;
            blockedCallsStarted = new CountDownLatch(expectedCallCount);
            completionPermits = new Semaphore(0);
        }

        private boolean awaitBlockedCalls(Duration timeout) throws InterruptedException {
            return blockedCallsStarted.await(timeout.toMillis(), TimeUnit.MILLISECONDS);
        }

        private void releaseCalls(int count) {
            completionPermits.release(count);
        }

        private void reset() {
            completionPermits.release(EVENT_COUNT);
            nextSummary = "AI 리포트";
            exception = null;
            callCount.set(0);
            activeCalls.set(0);
            maxActiveCalls.set(0);
            blockedCallsStarted = new CountDownLatch(0);
            completionPermits = new Semaphore(0);
            blocking = false;
        }
    }
}
