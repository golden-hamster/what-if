package com.goldenhamster.whatif.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
@Table(name = "candles")
@Entity
public class Candle {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "asset_id", nullable = false)
    private Asset asset;

    @Column(nullable = false, length = 10)
    private String timeframe;

    @Column(nullable = false)
    private LocalDateTime openTime;

    @Column(nullable = false)
    private LocalDateTime closeTime;

    @Column(nullable = false, precision = 19, scale = 8)
    private BigDecimal openPrice;

    @Column(nullable = false, precision = 19, scale = 8)
    private BigDecimal highPrice;

    @Column(nullable = false, precision = 19, scale = 8)
    private BigDecimal lowPrice;

    @Column(nullable = false, precision = 19, scale = 8)
    private BigDecimal closePrice;

    @Column(nullable = false, precision = 30, scale = 8)
    private BigDecimal volume;

    @Column(nullable = false, precision = 30, scale = 8)
    private BigDecimal tradeAmount;
}
