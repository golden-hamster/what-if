package com.goldenhamster.whatif.entity;

import com.goldenhamster.whatif.exception.account.InsufficientBalanceException;
import com.goldenhamster.whatif.exception.account.InsufficientLockedBalanceException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Getter
@Table(name = "accounts")
@Entity
public class Account extends BaseEntity {

    private static final BigDecimal ZERO_BALANCE = new BigDecimal("0.00000000");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false, precision = 19, scale = 8)
    private BigDecimal availableBalance;

    @Column(nullable = false, precision = 19, scale = 8)
    private BigDecimal lockedBalance;

    private Account(User user, BigDecimal availableBalance, BigDecimal lockedBalance) {
        this.user = user;
        this.availableBalance = availableBalance;
        this.lockedBalance = lockedBalance;
    }

    public static Account createInitial(User user, BigDecimal initialBalance) {
        return new Account(user, initialBalance, ZERO_BALANCE);
    }

    public void withdrawAvailableBalance(BigDecimal amount) {
        if (availableBalance.compareTo(amount) < 0) {
            throw new InsufficientBalanceException();
        }

        availableBalance = availableBalance.subtract(amount);
    }

    public void depositAvailableBalance(BigDecimal amount) {
        availableBalance = availableBalance.add(amount);
    }

    public void lockAvailableBalance(BigDecimal amount) {
        withdrawAvailableBalance(amount);
        lockedBalance = lockedBalance.add(amount);
    }

    public void releaseLockedBalance(BigDecimal amount) {
        if (lockedBalance.compareTo(amount) < 0) {
            throw new InsufficientLockedBalanceException();
        }

        lockedBalance = lockedBalance.subtract(amount);
        depositAvailableBalance(amount);
    }
}
