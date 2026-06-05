package com.goldenhamster.whatif.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goldenhamster.whatif.entity.Asset;
import com.goldenhamster.whatif.entity.Simulation;
import com.goldenhamster.whatif.entity.User;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@Transactional
@SpringBootTest
class SimulationRepositoryTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AssetRepository assetRepository;

    @Autowired
    private SimulationRepository simulationRepository;

    @Test
    void 사용자_id로_simulation을_조회한다() {
        User user = userRepository.save(User.create("user1", "password", "이삭"));
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        Simulation simulation = simulationRepository.save(Simulation.create(
                user,
                asset,
                LocalDateTime.of(2021, 1, 1, 0, 0),
                new BigDecimal("100000.00000000")
        ));

        assertThat(simulationRepository.findByUserId(user.getId()))
                .get()
                .extracting(Simulation::getId)
                .isEqualTo(simulation.getId());
        assertThat(simulationRepository.existsByUserId(user.getId())).isTrue();
    }

    @Test
    void 한_사용자는_simulation을_하나만_가질_수_있다() {
        User user = userRepository.save(User.create("user2", "password", "이삭"));
        Asset asset = assetRepository.save(Asset.create("BTC", "Bitcoin"));
        simulationRepository.saveAndFlush(Simulation.create(
                user,
                asset,
                LocalDateTime.of(2021, 1, 1, 0, 0),
                new BigDecimal("100000.00000000")
        ));

        assertThatThrownBy(() -> simulationRepository.saveAndFlush(Simulation.create(
                user,
                asset,
                LocalDateTime.of(2021, 1, 1, 0, 1),
                new BigDecimal("100000.00000000")
        )))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
