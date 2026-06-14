package com.goldenhamster.whatif.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Getter
@Table(name = "simulations")
@Entity
public class Simulation extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "asset_id", nullable = false)
    private Asset asset;

    @Column(nullable = false)
    private LocalDateTime startTime;

    private LocalDateTime endTime;

    @Column(name = "`current_time`", nullable = false)
    private LocalDateTime currentTime;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SimulationStatus status;

    @Column(nullable = false, precision = 19, scale = 8)
    private BigDecimal initialAsset;

    @Column(precision = 19, scale = 8)
    private BigDecimal finalAsset;

    @Column(precision = 10, scale = 4)
    private BigDecimal profitRate;

    private LocalDateTime closedAt;

    private LocalDateTime deletedAt;

    private Simulation(
            User user,
            Asset asset,
            LocalDateTime startTime,
            LocalDateTime currentTime,
            SimulationStatus status,
            BigDecimal initialAsset
    ) {
        this.user = user;
        this.asset = asset;
        this.startTime = startTime;
        this.currentTime = currentTime;
        this.status = status;
        this.initialAsset = initialAsset;
    }

    public static Simulation create(User user, Asset asset, LocalDateTime startTime, BigDecimal initialAsset) {
        return new Simulation(
                user,
                asset,
                startTime,
                startTime,
                SimulationStatus.ACTIVE,
                initialAsset
        );
    }

    public void changeCurrentTime(LocalDateTime currentTime) {
        this.currentTime = currentTime;
    }

    public void finish(BigDecimal finalAsset, BigDecimal profitRate, LocalDateTime closedAt) {
        this.endTime = currentTime;
        this.finalAsset = finalAsset;
        this.profitRate = profitRate;
        this.closedAt = closedAt;
        this.status = SimulationStatus.CLOSED;
    }

    public boolean isActive() {
        return status == SimulationStatus.ACTIVE;
    }
}
