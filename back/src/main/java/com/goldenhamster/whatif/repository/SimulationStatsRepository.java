package com.goldenhamster.whatif.repository;

import com.goldenhamster.whatif.entity.SimulationStats;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SimulationStatsRepository extends JpaRepository<SimulationStats, Long> {

    Optional<SimulationStats> findBySimulationId(Long simulationId);
}
