package com.goldenhamster.whatif.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.goldenhamster.whatif.dto.outbox.AiReportRequestedPayload;
import com.goldenhamster.whatif.dto.ai.AiReportRequestStatus;
import com.goldenhamster.whatif.dto.simulation.response.SimulationFinishResponse;
import com.goldenhamster.whatif.entity.AiReportStatus;
import com.goldenhamster.whatif.entity.Account;
import com.goldenhamster.whatif.entity.Asset;
import com.goldenhamster.whatif.entity.Candle;
import com.goldenhamster.whatif.entity.OutboxEvent;
import com.goldenhamster.whatif.entity.OutboxEventStatus;
import com.goldenhamster.whatif.entity.OutboxEventType;
import com.goldenhamster.whatif.entity.Simulation;
import com.goldenhamster.whatif.entity.User;
import com.goldenhamster.whatif.repository.AccountRepository;
import com.goldenhamster.whatif.repository.AiReportRepository;
import com.goldenhamster.whatif.repository.AssetRepository;
import com.goldenhamster.whatif.repository.CandleRepository;
import com.goldenhamster.whatif.repository.OutboxEventRepository;
import com.goldenhamster.whatif.repository.SimulationRepository;
import com.goldenhamster.whatif.repository.UserRepository;
import com.goldenhamster.whatif.support.TestTags;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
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
class SimulationOutboxIntegrationTest {

    private static final String AGGREGATE_TYPE_SIMULATION = "SIMULATION";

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
    private OutboxEventRepository outboxEventRepository;

    @Autowired
    private AiReportRepository aiReportRepository;

    @Autowired
    private AiReportCapacityGate capacityGate;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void simulation_종료시_ai_report_outbox_event를_같은_트랜잭션에_저장한다() throws Exception {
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

        SimulationFinishResponse response = simulationService.finishSimulationByUserId(user.getId());

        OutboxEvent outboxEvent = outboxEventRepository.findByEventTypeAndAggregateTypeAndAggregateId(
                OutboxEventType.AI_REPORT_REQUESTED,
                AGGREGATE_TYPE_SIMULATION,
                simulation.getId()
        ).orElseThrow();
        AiReportRequestedPayload payload = objectMapper.readValue(
                outboxEvent.getPayload(),
                AiReportRequestedPayload.class
        );

        assertThat(outboxEvent.getStatus()).isEqualTo(OutboxEventStatus.PENDING);
        assertThat(outboxEvent.getRetryCount()).isZero();
        assertThat(aiReportRepository.findBySimulationId(simulation.getId()))
                .get()
                .extracting(report -> report.getStatus())
                .isEqualTo(AiReportStatus.PENDING);
        assertThat(response.aiReportRequestStatus()).isEqualTo(AiReportRequestStatus.ACCEPTED);
        assertThat(payload.userId()).isEqualTo(user.getId());
        assertThat(payload.simulationId()).isEqualTo(simulation.getId());
    }

    @Test
    void ai_report_capacity가_가득차도_simulation은_종료하고_요청은_저장하지_않는다() {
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
        List<AiReportCapacityGate.Reservation> reservations = new ArrayList<>();
        capacityGate.tryAcquire().ifPresent(reservations::add);
        while (true) {
            var reservation = capacityGate.tryAcquire();
            if (reservation.isEmpty()) {
                break;
            }
            reservations.add(reservation.get());
        }
        assertThat(reservations).isNotEmpty();

        try {
            SimulationFinishResponse response = simulationService.finishSimulationByUserId(user.getId());

            assertThat(response.status()).isEqualTo(com.goldenhamster.whatif.entity.SimulationStatus.CLOSED);
            assertThat(response.aiReportRequestStatus()).isEqualTo(AiReportRequestStatus.REJECTED_BUSY);
            assertThat(aiReportRepository.findBySimulationId(simulation.getId())).isEmpty();
            assertThat(outboxEventRepository.findByEventTypeAndAggregateTypeAndAggregateId(
                    OutboxEventType.AI_REPORT_REQUESTED,
                    AGGREGATE_TYPE_SIMULATION,
                    simulation.getId()
            )).isEmpty();
        } finally {
            reservations.forEach(AiReportCapacityGate.Reservation::release);
        }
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

    private BigDecimal price(String value) {
        return new BigDecimal(value);
    }

    private String uniqueUsername() {
        return "outbox_user_" + UUID.randomUUID().toString().replace("-", "");
    }

    private String uniqueSymbol() {
        return "BTC" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }
}
