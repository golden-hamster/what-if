package com.goldenhamster.whatif.repository;

import com.goldenhamster.whatif.entity.Position;
import com.goldenhamster.whatif.entity.PositionStatus;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PositionRepository extends JpaRepository<Position, Long> {

    boolean existsBySimulationIdAndStatus(Long simulationId, PositionStatus status);
}
