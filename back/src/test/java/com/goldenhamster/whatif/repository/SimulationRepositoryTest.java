package com.goldenhamster.whatif.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import com.goldenhamster.whatif.entity.Asset;
import com.goldenhamster.whatif.entity.Simulation;
import com.goldenhamster.whatif.entity.SimulationStatus;
import com.goldenhamster.whatif.entity.User;
import com.goldenhamster.whatif.support.TestTags;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@DataJpaTest
@Tag(TestTags.INTEGRATION)
class SimulationRepositoryTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AssetRepository assetRepository;

    @Autowired
    private SimulationRepository simulationRepository;

    @Test
    void 사용자_id와_status로_active_simulation을_조회한다() {
        User user = userRepository.save(User.create("user1", "password", "이삭"));
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        Simulation simulation = simulationRepository.save(Simulation.create(
                user,
                asset,
                LocalDateTime.of(2021, 1, 1, 0, 0),
                new BigDecimal("100000.00000000")
        ));

        assertThat(simulationRepository.findByUserIdAndStatus(user.getId(), SimulationStatus.ACTIVE))
                .get()
                .extracting(Simulation::getId)
                .isEqualTo(simulation.getId());
        assertThat(simulationRepository.existsByUserIdAndStatus(user.getId(), SimulationStatus.ACTIVE)).isTrue();
    }

    @Test
    void 같은_사용자의_closed_이력과_active_simulation을_함께_저장할_수_있다() {
        User user = userRepository.save(User.create("user2", "password", "이삭"));
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        Simulation closed = simulationRepository.saveAndFlush(Simulation.create(
                user,
                asset,
                LocalDateTime.of(2021, 1, 1, 0, 0),
                new BigDecimal("100000.00000000")
        ));
        closed.finish(
                new BigDecimal("100000.00000000"),
                new BigDecimal("0.0000"),
                LocalDateTime.of(2026, 1, 1, 0, 0)
        );

        assertThatCode(() -> simulationRepository.saveAndFlush(Simulation.create(
                user,
                asset,
                LocalDateTime.of(2021, 1, 1, 0, 1),
                new BigDecimal("100000.00000000")
        ))).doesNotThrowAnyException();
        assertThat(simulationRepository.findSimulationsByUserId(user.getId())).hasSize(2);
    }
}
