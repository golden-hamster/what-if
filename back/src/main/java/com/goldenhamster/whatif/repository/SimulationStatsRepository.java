package com.goldenhamster.whatif.repository;

import com.goldenhamster.whatif.entity.SimulationStats;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SimulationStatsRepository extends JpaRepository<SimulationStats, Long> {

    Optional<SimulationStats> findBySimulationId(Long simulationId);

    @Query("""
            select ss
            from SimulationStats ss
            where ss.simulation.id in :simulationIds
            """)
    List<SimulationStats> findAllBySimulationIds(@Param("simulationIds") Collection<Long> simulationIds);
}
