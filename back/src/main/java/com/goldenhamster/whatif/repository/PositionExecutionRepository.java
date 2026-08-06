package com.goldenhamster.whatif.repository;

import com.goldenhamster.whatif.entity.PositionExecution;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PositionExecutionRepository extends JpaRepository<PositionExecution, Long> {

    @Query("""
            select pe
            from PositionExecution pe
            join fetch pe.order
            where pe.position.id in :positionIds
            order by pe.order.executedAt asc, pe.id asc
            """)
    List<PositionExecution> findAllByPositionIds(@Param("positionIds") List<Long> positionIds);
}
