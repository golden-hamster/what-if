package com.goldenhamster.whatif.repository;

import com.goldenhamster.whatif.entity.Position;
import com.goldenhamster.whatif.entity.PositionStatus;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PositionRepository extends JpaRepository<Position, Long> {

    Optional<Position> findBySimulationIdAndStatus(Long simulationId, PositionStatus status);

    boolean existsBySimulationIdAndStatus(Long simulationId, PositionStatus status);

    @Query("""
            select p
            from Position p
            where p.simulation.id = :simulationId
              and p.status in (
                  com.goldenhamster.whatif.entity.PositionStatus.CLOSED,
                  com.goldenhamster.whatif.entity.PositionStatus.LIQUIDATED
              )
            order by p.closedAt asc, p.id asc
            """)
    List<Position> findCompletedPositionsBySimulationId(@Param("simulationId") Long simulationId);

    @Query("""
            select p
            from Position p
            where p.simulation.id = :simulationId
            order by p.openedAt asc, p.id asc
            """)
    List<Position> findPositionHistoryBySimulationId(@Param("simulationId") Long simulationId);
}
