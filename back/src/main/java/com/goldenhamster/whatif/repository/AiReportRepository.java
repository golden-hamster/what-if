package com.goldenhamster.whatif.repository;

import com.goldenhamster.whatif.entity.AiReport;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AiReportRepository extends JpaRepository<AiReport, Long> {

    @EntityGraph(attributePaths = "citations")
    Optional<AiReport> findBySimulationId(Long simulationId);
}
