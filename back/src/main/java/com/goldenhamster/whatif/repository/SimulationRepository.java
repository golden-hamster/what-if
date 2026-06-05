package com.goldenhamster.whatif.repository;

import com.goldenhamster.whatif.entity.Simulation;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SimulationRepository extends JpaRepository<Simulation, Long> {

    Optional<Simulation> findByUserId(Long userId);

    boolean existsByUserId(Long userId);
}
