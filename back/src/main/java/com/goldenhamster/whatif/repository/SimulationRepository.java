package com.goldenhamster.whatif.repository;

import com.goldenhamster.whatif.entity.Simulation;
import com.goldenhamster.whatif.entity.SimulationStatus;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SimulationRepository extends JpaRepository<Simulation, Long> {

    Optional<Simulation> findByUserIdAndStatus(Long userId, SimulationStatus status);

    boolean existsByUserIdAndStatus(Long userId, SimulationStatus status);

    @Query("""
            select s
            from Simulation s
            where s.user.id = :userId
            order by s.createdAt desc, s.id desc
            """)
    List<Simulation> findSimulationsByUserId(@Param("userId") Long userId);
}
