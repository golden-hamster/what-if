package com.goldenhamster.whatif.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goldenhamster.whatif.client.AiReportClient;
import com.goldenhamster.whatif.dto.ai.AiReportPrompt;
import com.goldenhamster.whatif.dto.ai.AiReportCitation;
import com.goldenhamster.whatif.dto.ai.AiReportResult;
import com.goldenhamster.whatif.dto.ai.response.AiReportResponse;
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
import com.goldenhamster.whatif.exception.BadRequestException;
import com.goldenhamster.whatif.exception.ForbiddenException;
import com.goldenhamster.whatif.repository.AiReportRepository;
import com.goldenhamster.whatif.repository.AssetRepository;
import com.goldenhamster.whatif.repository.OutboxEventRepository;
import com.goldenhamster.whatif.repository.SimulationRepository;
import com.goldenhamster.whatif.repository.SimulationStatsRepository;
import com.goldenhamster.whatif.repository.UserRepository;
import com.goldenhamster.whatif.support.TestTags;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@SpringBootTest
@Tag(TestTags.INTEGRATION)
class AiReportGenerateServiceIntegrationTest {

    @Autowired
    private AiReportGenerateService aiReportGenerateService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AssetRepository assetRepository;

    @Autowired
    private SimulationRepository simulationRepository;

    @Autowired
    private SimulationStatsRepository simulationStatsRepository;

    @Autowired
    private AiReportRepository aiReportRepository;

    @Autowired
    private OutboxEventRepository outboxEventRepository;

    @Autowired
    private FakeAiReportClient fakeAiReportClient;

    @BeforeEach
    void setUp() {
        fakeAiReportClient.reset();
    }

    @Test
    void PENDING_ai_report를_COMPLETED로_저장한다() {
        User user = saveUser();
        Asset asset = assetRepository.save(Asset.create(uniqueSymbol(), "Bitcoin"));
        Simulation simulation = saveClosedSimulation(user, asset);
        saveStats(simulation);
        aiReportRepository.saveAndFlush(AiReport.pending(simulation));
        fakeAiReportClient.nextSummary = "AI 리포트 생성 완료";

        AiReportResponse response = generateSummary(user.getId(), simulation.getId());

        AiReport saved = aiReportRepository.findBySimulationId(simulation.getId()).orElseThrow();
        assertThat(response.status()).isEqualTo(AiReportStatus.COMPLETED);
        assertThat(response.overallAssessment()).isEqualTo("AI 리포트 생성 완료");
        assertThat(response.failureReason()).isNull();
        assertThat(saved.getStatus()).isEqualTo(AiReportStatus.COMPLETED);
        assertThat(saved.getOverallAssessment()).isEqualTo("AI 리포트 생성 완료");
        assertThat(fakeAiReportClient.callCount).isEqualTo(1);
    }

    @Test
    void OpenAI가_인용한_출처를_summary와_함께_저장한다() {
        User user = saveUser();
        Asset asset = assetRepository.save(Asset.create(uniqueSymbol(), "Bitcoin"));
        Simulation simulation = saveClosedSimulation(user, asset);
        saveStats(simulation);
        aiReportRepository.saveAndFlush(AiReport.pending(simulation));
        fakeAiReportClient.nextSummary = "출처가 있는 리포트";
        fakeAiReportClient.nextCitations = List.of(new AiReportCitation(
                "file_event",
                "2021-01-01-event.md",
                "테스트 이벤트",
                "신뢰할 수 있는 발행처",
                "https://example.com/event",
                "event",
                1609459200L,
                "ko"
        ));

        AiReportResponse response = generateSummary(user.getId(), simulation.getId());

        AiReport saved = aiReportRepository.findBySimulationId(simulation.getId()).orElseThrow();
        assertThat(response.citations()).singleElement().satisfies(citation -> {
            assertThat(citation.fileId()).isEqualTo("file_event");
            assertThat(citation.title()).isEqualTo("테스트 이벤트");
            assertThat(citation.publishedAt()).isEqualTo(LocalDateTime.of(2021, 1, 1, 0, 0));
        });
        assertThat(saved.getCitations()).singleElement().satisfies(citation -> {
            assertThat(citation.getFileId()).isEqualTo("file_event");
            assertThat(citation.getSourceUrl()).isEqualTo("https://example.com/event");
            assertThat(citation.getDocumentType()).isEqualTo("event");
        });
    }

    @Test
    void 이미_COMPLETED이면_OpenAI를_호출하지_않고_기존_결과를_반환한다() {
        User user = saveUser();
        Asset asset = assetRepository.save(Asset.create(uniqueSymbol(), "Bitcoin"));
        Simulation simulation = saveClosedSimulation(user, asset);
        saveStats(simulation);
        aiReportRepository.saveAndFlush(com.goldenhamster.whatif.support.AiReportTestData.completedReport(
                simulation,
                "기존 리포트",
                LocalDateTime.of(2021, 1, 2, 0, 0)
        ));

        AiReportResponse response = generateSummary(user.getId(), simulation.getId());

        assertThat(response.status()).isEqualTo(AiReportStatus.COMPLETED);
        assertThat(response.overallAssessment()).isEqualTo("기존 리포트");
        assertThat(fakeAiReportClient.callCount).isZero();
    }

    @Test
    void 현재_fencing_token을_소유한_worker는_기존_PENDING_summary를_재개한다() {
        User user = saveUser();
        Asset asset = assetRepository.save(Asset.create(uniqueSymbol(), "Bitcoin"));
        Simulation simulation = saveClosedSimulation(user, asset);
        saveStats(simulation);
        aiReportRepository.saveAndFlush(AiReport.pending(simulation));
        fakeAiReportClient.nextSummary = "PENDING 재개 완료";

        AiReportResponse response = generateSummary(user.getId(), simulation.getId());

        AiReport saved = aiReportRepository.findBySimulationId(simulation.getId()).orElseThrow();
        assertThat(response.status()).isEqualTo(AiReportStatus.COMPLETED);
        assertThat(response.overallAssessment()).isEqualTo("PENDING 재개 완료");
        assertThat(saved.getStatus()).isEqualTo(AiReportStatus.COMPLETED);
        assertThat(fakeAiReportClient.callCount).isEqualTo(1);
    }

    @Test
    void FAILED이면_PENDING으로_전환한_뒤_다시_COMPLETED로_저장한다() {
        User user = saveUser();
        Asset asset = assetRepository.save(Asset.create(uniqueSymbol(), "Bitcoin"));
        Simulation simulation = saveClosedSimulation(user, asset);
        saveStats(simulation);
        aiReportRepository.saveAndFlush(AiReport.failed(simulation, "이전 실패"));
        fakeAiReportClient.nextSummary = "재시도 성공";

        AiReportResponse response = generateSummary(user.getId(), simulation.getId());

        AiReport saved = aiReportRepository.findBySimulationId(simulation.getId()).orElseThrow();
        assertThat(response.status()).isEqualTo(AiReportStatus.COMPLETED);
        assertThat(response.overallAssessment()).isEqualTo("재시도 성공");
        assertThat(saved.getStatus()).isEqualTo(AiReportStatus.COMPLETED);
        assertThat(saved.getFailureReason()).isNull();
        assertThat(fakeAiReportClient.callCount).isEqualTo(1);
    }

    @Test
    void 재시도_가능한_OpenAI_호출_실패는_PENDING으로_유지한다() {
        User user = saveUser();
        Asset asset = assetRepository.save(Asset.create(uniqueSymbol(), "Bitcoin"));
        Simulation simulation = saveClosedSimulation(user, asset);
        saveStats(simulation);
        aiReportRepository.saveAndFlush(AiReport.pending(simulation));
        fakeAiReportClient.exception = new AiReportClientException(
                "OpenAI 요청이 실패했습니다. (400 Bad Request) Invalid model: gpt-5.5"
        );

        AiReportResponse response = generateSummary(user.getId(), simulation.getId());

        AiReport saved = aiReportRepository.findBySimulationId(simulation.getId()).orElseThrow();
        assertThat(response.status()).isEqualTo(AiReportStatus.PENDING);
        assertThat(response.overallAssessment()).isNull();
        assertThat(response.failureReason()).isNull();
        assertThat(saved.getStatus()).isEqualTo(AiReportStatus.PENDING);
        assertThat(saved.getFailureReason()).isNull();
        assertThat(findOutboxEvent(simulation.getId()).getStatus()).isEqualTo(OutboxEventStatus.PENDING);
        assertThat(fakeAiReportClient.callCount).isEqualTo(1);
    }

    @Test
    void 통계가_없으면_FAILED로_저장하고_응답한다() {
        User user = saveUser();
        Asset asset = assetRepository.save(Asset.create(uniqueSymbol(), "Bitcoin"));
        Simulation simulation = saveClosedSimulation(user, asset);
        aiReportRepository.saveAndFlush(AiReport.pending(simulation));

        AiReportResponse response = generateSummary(user.getId(), simulation.getId());

        AiReport saved = aiReportRepository.findBySimulationId(simulation.getId()).orElseThrow();
        assertThat(response.status()).isEqualTo(AiReportStatus.FAILED);
        assertThat(response.overallAssessment()).isNull();
        assertThat(response.failureReason()).isEqualTo("시뮬레이션 통계를 찾을 수 없습니다.");
        assertThat(saved.getStatus()).isEqualTo(AiReportStatus.FAILED);
        assertThat(saved.getFailureReason()).isEqualTo("시뮬레이션 통계를 찾을 수 없습니다.");
        assertThat(findOutboxEvent(simulation.getId()).getStatus()).isEqualTo(OutboxEventStatus.FAILED);
        assertThat(fakeAiReportClient.callCount).isZero();
    }

    @Test
    void 종료되지_않은_simulation은_생성할_수_없다() {
        User user = saveUser();
        Asset asset = assetRepository.save(Asset.create(uniqueSymbol(), "Bitcoin"));
        Simulation simulation = saveActiveSimulation(user, asset);

        assertThatThrownBy(() -> generateSummary(user.getId(), simulation.getId()))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("종료된 시뮬레이션만 AI 리포트를 생성할 수 있습니다.");
        assertThat(aiReportRepository.findBySimulationId(simulation.getId())).isEmpty();
        assertThat(findOutboxEvent(simulation.getId()).getStatus()).isEqualTo(OutboxEventStatus.FAILED);
        assertThat(fakeAiReportClient.callCount).isZero();
    }

    @Test
    void 다른_사용자의_simulation은_생성할_수_없다() {
        User owner = saveUser();
        User other = saveUser();
        Asset asset = assetRepository.save(Asset.create(uniqueSymbol(), "Bitcoin"));
        Simulation simulation = saveClosedSimulation(owner, asset);
        saveStats(simulation);

        assertThatThrownBy(() -> generateSummary(other.getId(), simulation.getId()))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("시뮬레이션에 접근할 권한이 없습니다.");
        assertThat(aiReportRepository.findBySimulationId(simulation.getId())).isEmpty();
        assertThat(findOutboxEvent(simulation.getId()).getStatus()).isEqualTo(OutboxEventStatus.FAILED);
        assertThat(fakeAiReportClient.callCount).isZero();
    }

    private User saveUser() {
        String username = "ai_generate_" + UUID.randomUUID().toString().replace("-", "");
        return userRepository.save(User.create(username, "password", "이삭"));
    }

    private AiReportResponse generateSummary(Long userId, Long simulationId) {
        OutboxEvent outboxEvent = outboxEventRepository.saveAndFlush(OutboxEvent.create(
                OutboxEventType.AI_REPORT_REQUESTED,
                "SIMULATION",
                simulationId,
                "{}",
                LocalDateTime.now()
        ));
        outboxEvent.claim(LocalDateTime.now());
        outboxEventRepository.saveAndFlush(outboxEvent);
        return aiReportGenerateService.generateSummaryFromOutbox(
                outboxEvent.getId(),
                outboxEvent.getFencingToken(),
                userId,
                simulationId
        ).response();
    }

    private OutboxEvent findOutboxEvent(Long simulationId) {
        return outboxEventRepository.findByEventTypeAndAggregateTypeAndAggregateId(
                OutboxEventType.AI_REPORT_REQUESTED,
                "SIMULATION",
                simulationId
        ).orElseThrow();
    }

    private Simulation saveActiveSimulation(User user, Asset asset) {
        return simulationRepository.saveAndFlush(Simulation.create(
                user,
                asset,
                LocalDateTime.of(2021, 1, 1, 0, 0),
                price("100000.00000000")
        ));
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

    @TestConfiguration
    static class AiReportGenerateServiceTestConfig {

        @Bean
        @Primary
        FakeAiReportClient fakeAiReportClient() {
            return new FakeAiReportClient();
        }
    }

    static class FakeAiReportClient implements AiReportClient {

        private String nextSummary = "AI 리포트";
        private List<AiReportCitation> nextCitations = List.of();
        private AiReportClientException exception;
        private int callCount;

        @Override
        public AiReportResult generate(AiReportPrompt prompt) {
            callCount++;
            if (exception != null) {
                throw exception;
            }
            return com.goldenhamster.whatif.support.AiReportTestData.result(nextSummary, nextCitations);
        }

        private void reset() {
            nextSummary = "AI 리포트";
            nextCitations = List.of();
            exception = null;
            callCount = 0;
        }
    }
}
