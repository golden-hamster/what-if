package com.goldenhamster.whatif.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goldenhamster.whatif.dto.ai.AiReportRequestStatus;
import com.goldenhamster.whatif.dto.ai.response.AiReportRequestResponse;
import com.goldenhamster.whatif.entity.AiReport;
import com.goldenhamster.whatif.entity.AiReportStatus;
import com.goldenhamster.whatif.entity.Asset;
import com.goldenhamster.whatif.entity.OutboxEventStatus;
import com.goldenhamster.whatif.entity.OutboxEventType;
import com.goldenhamster.whatif.entity.Simulation;
import com.goldenhamster.whatif.entity.User;
import com.goldenhamster.whatif.exception.BadRequestException;
import com.goldenhamster.whatif.exception.ForbiddenException;
import com.goldenhamster.whatif.repository.AiReportRepository;
import com.goldenhamster.whatif.repository.AssetRepository;
import com.goldenhamster.whatif.repository.OutboxEventRepository;
import com.goldenhamster.whatif.repository.SimulationRepository;
import com.goldenhamster.whatif.repository.UserRepository;
import com.goldenhamster.whatif.support.TestTags;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@Transactional
@SpringBootTest
@Tag(TestTags.INTEGRATION)
class AiReportRequestServiceIntegrationTest {

    private static final String AGGREGATE_TYPE_SIMULATION = "SIMULATION";

    @Autowired
    private AiReportRequestService requestService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AssetRepository assetRepository;

    @Autowired
    private SimulationRepository simulationRepository;

    @Autowired
    private AiReportRepository aiReportRepository;

    @Autowired
    private OutboxEventRepository outboxEventRepository;

    @Test
    void 종료된_simulation의_ai_report를_접수하면_report와_outbox를_함께_저장한다() {
        User user = saveUser();
        Simulation simulation = saveClosedSimulation(user);

        AiReportRequestResponse result = requestService.request(user.getId(), simulation.getId());

        AiReport report = aiReportRepository.findBySimulationId(simulation.getId()).orElseThrow();
        assertThat(result.requestStatus()).isEqualTo(AiReportRequestStatus.ACCEPTED);
        assertThat(result.report().status()).isEqualTo(AiReportStatus.PENDING);
        assertThat(report.getStatus()).isEqualTo(AiReportStatus.PENDING);
        assertThat(findOutbox(simulation.getId()).getStatus()).isEqualTo(OutboxEventStatus.PENDING);
    }

    @Test
    void 이미_PENDING인_report는_새_outbox를_만들지_않고_기존_상태를_반환한다() {
        User user = saveUser();
        Simulation simulation = saveClosedSimulation(user);
        requestService.request(user.getId(), simulation.getId());

        AiReportRequestResponse second = requestService.request(user.getId(), simulation.getId());

        assertThat(second.requestStatus()).isEqualTo(AiReportRequestStatus.ALREADY_PENDING);
        assertThat(outboxEventRepository.findAll().stream()
                .filter(event -> event.getAggregateId().equals(simulation.getId())))
                .hasSize(1);
    }

    @Test
    void FAILED_report를_재요청하면_report와_기존_outbox를_PENDING으로_초기화한다() {
        User user = saveUser();
        Simulation simulation = saveClosedSimulation(user);
        requestService.request(user.getId(), simulation.getId());
        AiReport report = aiReportRepository.findBySimulationId(simulation.getId()).orElseThrow();
        report.fail("이전 실패");
        var outbox = findOutbox(simulation.getId());
        outbox.claim(LocalDateTime.now());
        outboxEventRepository.saveAndFlush(outbox);

        AiReportRequestResponse result = requestService.request(user.getId(), simulation.getId());

        assertThat(result.requestStatus()).isEqualTo(AiReportRequestStatus.ACCEPTED);
        assertThat(report.getStatus()).isEqualTo(AiReportStatus.PENDING);
        assertThat(findOutbox(simulation.getId()).getStatus()).isEqualTo(OutboxEventStatus.PENDING);
        assertThat(outboxEventRepository.findAll().stream()
                .filter(event -> event.getAggregateId().equals(simulation.getId())))
                .hasSize(1);
    }

    @Test
    void 진행중인_simulation은_ai_report를_요청할_수_없다() {
        User user = saveUser();
        Simulation simulation = saveActiveSimulation(user);

        assertThatThrownBy(() -> requestService.request(user.getId(), simulation.getId()))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("종료된 시뮬레이션만 AI 리포트를 생성할 수 있습니다.");
    }

    @Test
    void 다른_사용자의_simulation은_ai_report를_요청할_수_없다() {
        User owner = saveUser();
        User other = saveUser();
        Simulation simulation = saveClosedSimulation(owner);

        assertThatThrownBy(() -> requestService.request(other.getId(), simulation.getId()))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("시뮬레이션에 접근할 권한이 없습니다.");
    }

    private com.goldenhamster.whatif.entity.OutboxEvent findOutbox(Long simulationId) {
        return outboxEventRepository.findByEventTypeAndAggregateTypeAndAggregateId(
                OutboxEventType.AI_REPORT_REQUESTED,
                AGGREGATE_TYPE_SIMULATION,
                simulationId
        ).orElseThrow();
    }

    private User saveUser() {
        return userRepository.save(User.create(
                "ai_request_" + UUID.randomUUID().toString().replace("-", ""),
                "password",
                "이삭"
        ));
    }

    private Simulation saveActiveSimulation(User user) {
        Asset asset = assetRepository.save(Asset.create(uniqueSymbol(), "Bitcoin"));
        return simulationRepository.saveAndFlush(Simulation.create(
                user,
                asset,
                LocalDateTime.of(2021, 1, 1, 0, 0),
                new BigDecimal("100000.00000000")
        ));
    }

    private Simulation saveClosedSimulation(User user) {
        Simulation simulation = saveActiveSimulation(user);
        LocalDateTime endTime = LocalDateTime.of(2021, 1, 1, 1, 0);
        simulation.changeCurrentTime(endTime);
        simulation.finish(new BigDecimal("105000.00000000"), new BigDecimal("5.0000"), endTime);
        return simulationRepository.saveAndFlush(simulation);
    }

    private String uniqueSymbol() {
        return "BTC" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }
}
