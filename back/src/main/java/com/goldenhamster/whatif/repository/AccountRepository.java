package com.goldenhamster.whatif.repository;

import com.goldenhamster.whatif.entity.Account;
import java.math.BigDecimal;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AccountRepository extends JpaRepository<Account, Long> {

    Optional<Account> findByUserId(Long userId);

    @Modifying(flushAutomatically = true)
    @Query("""
            update Account a
            set a.availableBalance = a.availableBalance - :amount
            where a.user.id = :userId
              and a.availableBalance >= :amount
            """)
    int withdrawAvailableBalance(
            @Param("userId") Long userId,
            @Param("amount") BigDecimal amount
    );

    @Modifying(flushAutomatically = true)
    @Query("""
            update Account a
            set a.availableBalance = a.availableBalance + :amount
            where a.user.id = :userId
            """)
    int depositAvailableBalance(
            @Param("userId") Long userId,
            @Param("amount") BigDecimal amount
    );

    @Modifying(flushAutomatically = true)
    @Query("""
            update Account a
            set a.availableBalance = a.availableBalance - :amount,
                a.lockedBalance = a.lockedBalance + :amount
            where a.user.id = :userId
              and a.availableBalance >= :amount
            """)
    int lockAvailableBalance(
            @Param("userId") Long userId,
            @Param("amount") BigDecimal amount
    );

    @Modifying(flushAutomatically = true)
    @Query("""
            update Account a
            set a.lockedBalance = a.lockedBalance - :amount,
                a.availableBalance = a.availableBalance + :amount
            where a.user.id = :userId
              and a.lockedBalance >= :amount
            """)
    int releaseLockedBalance(
            @Param("userId") Long userId,
            @Param("amount") BigDecimal amount
    );
}
