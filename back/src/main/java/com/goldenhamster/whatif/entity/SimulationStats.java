package com.goldenhamster.whatif.entity;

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
@Table(name = "simulation_stats")
@Entity
public class SimulationStats extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "simulation_id", nullable = false)
    private Simulation simulation;

    @Column(nullable = false)
    private int tradeCount;

    @Column(nullable = false)
    private int winCount;

    @Column(nullable = false)
    private int loseCount;

    @Column(nullable = false)
    private int longCount;

    @Column(nullable = false)
    private int shortCount;

    @Column(nullable = false)
    private int liquidationCount;

    @Column(nullable = false)
    private int maxLeverage;

    @Column(nullable = false, precision = 10, scale = 4)
    private BigDecimal avgLeverage;

    @Column(nullable = false, precision = 10, scale = 4)
    private BigDecimal marketReturn;

    @Column(precision = 10, scale = 4)
    private BigDecimal avgProfitRate;

    @Column(precision = 10, scale = 4)
    private BigDecimal maxProfitRate;

    @Column(precision = 10, scale = 4)
    private BigDecimal maxLossRate;

    @Column(precision = 10, scale = 4)
    private BigDecimal maxDrawdown;

    private Long avgHoldingSeconds;
}
