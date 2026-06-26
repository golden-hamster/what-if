package com.goldenhamster.whatif.repository;

import com.goldenhamster.whatif.entity.Simulation;
import com.goldenhamster.whatif.entity.SimulationStatus;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

public interface SimulationRepository extends JpaRepository<Simulation, Long> {

    String LOCK_TIMEOUT_MILLIS = "3000";

    Optional<Simulation> findByUserIdAndStatus(Long userId, SimulationStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = LOCK_TIMEOUT_MILLIS))
    @Query("""
            select s
            from Simulation s
            where s.user.id = :userId
              and s.status = com.goldenhamster.whatif.entity.SimulationStatus.ACTIVE
            """)
    Optional<Simulation> findActiveByUserIdForUpdate(@Param("userId") Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = LOCK_TIMEOUT_MILLIS))
    @Query("""
            select s
            from Simulation s
            where s.id = :simulationId
            """)
    Optional<Simulation> findByIdForUpdate(@Param("simulationId") Long simulationId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = LOCK_TIMEOUT_MILLIS))
    @Query("""
            select s
            from Simulation s
            where exists (
                  select 1
                  from Order o
                  where o.simulation = s
                    and o.id = :orderId
                    and o.user.id = :userId
                  )
            """)
    Optional<Simulation> findByOrderIdAndUserIdForUpdate(
            @Param("orderId") Long orderId,
            @Param("userId") Long userId
    );

    boolean existsByUserIdAndStatus(Long userId, SimulationStatus status);

    @Query("""
            select s
            from Simulation s
            where s.user.id = :userId
            order by s.createdAt desc, s.id desc
            """)
    List<Simulation> findSimulationsByUserId(@Param("userId") Long userId);
}
