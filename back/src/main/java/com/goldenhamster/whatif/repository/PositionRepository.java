package com.goldenhamster.whatif.repository;

import com.goldenhamster.whatif.entity.Position;
import com.goldenhamster.whatif.entity.PositionStatus;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PositionRepository extends JpaRepository<Position, Long> {

    Optional<Position> findBySimulationIdAndStatus(Long simulationId, PositionStatus status);

    boolean existsBySimulationIdAndStatus(Long simulationId, PositionStatus status);
}
