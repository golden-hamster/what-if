package com.goldenhamster.whatif.repository;

import com.goldenhamster.whatif.entity.Simulation;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SimulationRepository extends JpaRepository<Simulation, Long> {
}
