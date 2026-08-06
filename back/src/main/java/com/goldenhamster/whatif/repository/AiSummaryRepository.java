package com.goldenhamster.whatif.repository;

import com.goldenhamster.whatif.entity.AiSummary;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AiSummaryRepository extends JpaRepository<AiSummary, Long> {

    @EntityGraph(attributePaths = "citations")
    Optional<AiSummary> findBySimulationId(Long simulationId);
}
