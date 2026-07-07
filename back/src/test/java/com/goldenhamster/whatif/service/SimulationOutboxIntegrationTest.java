package com.goldenhamster.whatif.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.goldenhamster.whatif.dto.outbox.AiSummaryRequestedPayload;
import com.goldenhamster.whatif.entity.Account;
import com.goldenhamster.whatif.entity.Asset;
import com.goldenhamster.whatif.entity.Candle;
import com.goldenhamster.whatif.entity.OutboxEvent;
import com.goldenhamster.whatif.entity.OutboxEventStatus;
import com.goldenhamster.whatif.entity.OutboxEventType;
import com.goldenhamster.whatif.entity.Simulation;
import com.goldenhamster.whatif.entity.User;
import com.goldenhamster.whatif.repository.AccountRepository;
import com.goldenhamster.whatif.repository.AssetRepository;
import com.goldenhamster.whatif.repository.CandleRepository;
import com.goldenhamster.whatif.repository.OutboxEventRepository;
import com.goldenhamster.whatif.repository.SimulationRepository;
import com.goldenhamster.whatif.repository.UserRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@Transactional
@SpringBootTest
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
    private ObjectMapper objectMapper;

    @Test
    void simulation_종료시_ai_summary_outbox_event를_같은_트랜잭션에_저장한다() throws Exception {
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

        simulationService.finishSimulationByUserId(user.getId());

        OutboxEvent outboxEvent = outboxEventRepository.findByEventTypeAndAggregateTypeAndAggregateId(
                OutboxEventType.AI_SUMMARY_REQUESTED,
                AGGREGATE_TYPE_SIMULATION,
                simulation.getId()
        ).orElseThrow();
        AiSummaryRequestedPayload payload = objectMapper.readValue(
                outboxEvent.getPayload(),
                AiSummaryRequestedPayload.class
        );

        assertThat(outboxEvent.getStatus()).isEqualTo(OutboxEventStatus.PENDING);
        assertThat(outboxEvent.getRetryCount()).isZero();
        assertThat(payload.userId()).isEqualTo(user.getId());
        assertThat(payload.simulationId()).isEqualTo(simulation.getId());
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
