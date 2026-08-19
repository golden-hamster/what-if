package com.goldenhamster.whatif.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.goldenhamster.whatif.client.AiReportClient;
import com.goldenhamster.whatif.dto.ai.AiReportPrompt;
import com.goldenhamster.whatif.dto.ai.AiReportRequestStatus;
import com.goldenhamster.whatif.dto.ai.AiReportResult;
import com.goldenhamster.whatif.dto.ai.response.AiReportRequestResponse;
import com.goldenhamster.whatif.entity.AiReportStatus;
import com.goldenhamster.whatif.entity.Asset;
import com.goldenhamster.whatif.entity.OutboxEventStatus;
import com.goldenhamster.whatif.entity.OutboxEventType;
import com.goldenhamster.whatif.entity.Simulation;
import com.goldenhamster.whatif.entity.SimulationStats;
import com.goldenhamster.whatif.entity.User;
import com.goldenhamster.whatif.repository.AiReportRepository;
import com.goldenhamster.whatif.repository.AssetRepository;
import com.goldenhamster.whatif.repository.OutboxEventRepository;
import com.goldenhamster.whatif.repository.SimulationRepository;
import com.goldenhamster.whatif.repository.SimulationStatsRepository;
import com.goldenhamster.whatif.repository.UserRepository;
import com.goldenhamster.whatif.support.TestTags;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:ai-report-event-test;MODE=MySQL;DATABASE_TO_LOWER=TRUE;CASE_INSENSITIVE_IDENTIFIERS=TRUE",
        "outbox.worker-enabled=true",
        "outbox.max-in-flight=1",
        "outbox.recovery-polling-delay=1h"
})
@Tag(TestTags.INTEGRATION)
class AiReportEventExecutionIntegrationTest {

    @Autowired
    private AiReportRequestService requestService;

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

    @Test
    void transaction_commit후_spring_event가_outbox를_즉시_실행한다() throws Exception {
        User user = userRepository.save(User.create(
                "event_user_" + UUID.randomUUID().toString().replace("-", ""),
                "password",
                "이삭"
        ));
        Asset asset = assetRepository.save(Asset.create(uniqueSymbol(), "Bitcoin"));
        Simulation simulation = saveClosedSimulation(user, asset);
        saveStats(simulation);

        AiReportRequestResponse result = requestService.request(user.getId(), simulation.getId());

        assertThat(result.requestStatus()).isEqualTo(AiReportRequestStatus.ACCEPTED);
        awaitCondition(() -> aiReportRepository.findBySimulationId(simulation.getId())
                .map(report -> report.getStatus() == AiReportStatus.COMPLETED)
                .orElse(false));
        assertThat(findOutboxStatus(simulation.getId())).isEqualTo(OutboxEventStatus.COMPLETED);
    }

    private Simulation saveClosedSimulation(User user, Asset asset) {
        LocalDateTime startTime = LocalDateTime.of(2021, 1, 1, 0, 0);
        Simulation simulation = simulationRepository.save(Simulation.create(
                user,
                asset,
                startTime,
                new BigDecimal("100000.00000000")
        ));
        LocalDateTime endTime = startTime.plusHours(1);
        simulation.changeCurrentTime(endTime);
        simulation.finish(new BigDecimal("105000.00000000"), new BigDecimal("5.0000"), endTime);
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
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                null,
                null,
                null,
                null,
                null,
                null
        ));
    }

    private OutboxEventStatus findOutboxStatus(Long simulationId) {
        return outboxEventRepository.findByEventTypeAndAggregateTypeAndAggregateId(
                OutboxEventType.AI_REPORT_REQUESTED,
                "SIMULATION",
                simulationId
        ).orElseThrow().getStatus();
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

    private String uniqueSymbol() {
        return "BTC" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }

    @TestConfiguration
    static class AiReportEventExecutionTestConfig {

        @Bean
        @Primary
        AiReportClient fakeAiReportClient() {
            return new AiReportClient() {
                @Override
                public AiReportResult generate(AiReportPrompt prompt) {
                    return com.goldenhamster.whatif.support.AiReportTestData.result("이벤트 실행 완료");
                }
            };
        }
    }
}
