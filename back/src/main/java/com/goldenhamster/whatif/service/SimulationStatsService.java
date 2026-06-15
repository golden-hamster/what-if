package com.goldenhamster.whatif.service;

import com.goldenhamster.whatif.dto.simulation.response.SimulationStatsResponse;
import com.goldenhamster.whatif.entity.Position;
import com.goldenhamster.whatif.entity.PositionSide;
import com.goldenhamster.whatif.entity.PositionStatus;
import com.goldenhamster.whatif.entity.Simulation;
import com.goldenhamster.whatif.entity.SimulationStats;
import com.goldenhamster.whatif.exception.ForbiddenException;
import com.goldenhamster.whatif.exception.SimulationNotFoundException;
import com.goldenhamster.whatif.exception.SimulationStatsNotFoundException;
import com.goldenhamster.whatif.repository.CandleRepository;
import com.goldenhamster.whatif.repository.PositionRepository;
import com.goldenhamster.whatif.repository.SimulationRepository;
import com.goldenhamster.whatif.repository.SimulationStatsRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SimulationStatsService {

    private static final String BASE_TIMEFRAME = "1m";
    private static final int RATE_SCALE = 4;
    private static final int MONEY_SCALE = 8;
    private static final int CALCULATION_SCALE = 8;
    private static final BigDecimal PERCENT = BigDecimal.valueOf(100);
    private static final BigDecimal RATE_ZERO = BigDecimal.ZERO.setScale(RATE_SCALE);

    private final SimulationRepository simulationRepository;
    private final SimulationStatsRepository simulationStatsRepository;
    private final PositionRepository positionRepository;
    private final CandleRepository candleRepository;

    @Transactional
    public SimulationStats createStats(Simulation simulation) {
        List<Position> positions = positionRepository.findCompletedPositionsBySimulationId(simulation.getId());
        List<BigDecimal> closePrices = candleRepository.findClosePricesBetween(
                simulation.getAsset().getSymbol(),
                BASE_TIMEFRAME,
                simulation.getStartTime(),
                simulation.getEndTime()
        );

        SimulationStats stats = SimulationStats.create(
                simulation,
                positions.size(),
                countWinPositions(positions),
                countLosePositions(positions),
                countSidePositions(positions, PositionSide.LONG),
                countSidePositions(positions, PositionSide.SHORT),
                countLiquidatedPositions(positions),
                calculateMaxLeverage(positions),
                calculateAvgLeverage(positions),
                calculateMarketReturn(closePrices),
                calculateAvgProfitRate(positions),
                calculateMaxProfitRate(positions),
                calculateMaxProfitAmount(positions),
                calculateMaxLossRate(positions),
                calculateMaxLossAmount(positions),
                calculateMaxDrawdown(closePrices),
                calculateAvgHoldingSeconds(positions)
        );

        return simulationStatsRepository.save(stats);
    }

    public SimulationStatsResponse getStats(Long userId, Long simulationId) {
        Simulation simulation = simulationRepository.findById(simulationId)
                .orElseThrow(() -> new SimulationNotFoundException("시뮬레이션을 찾을 수 없습니다."));
        validateOwner(userId, simulation);

        SimulationStats stats = simulationStatsRepository.findBySimulationId(simulationId)
                .orElseThrow(SimulationStatsNotFoundException::new);
        return SimulationStatsResponse.from(stats);
    }

    private void validateOwner(Long userId, Simulation simulation) {
        if (!Objects.equals(simulation.getUser().getId(), userId)) {
            throw new ForbiddenException("시뮬레이션에 접근할 권한이 없습니다.");
        }
    }

    private int countWinPositions(List<Position> positions) {
        return (int) positions.stream()
                .filter(position -> position.getRealizedPnl() != null)
                .filter(position -> position.getRealizedPnl().compareTo(BigDecimal.ZERO) > 0)
                .count();
    }

    private int countLosePositions(List<Position> positions) {
        return (int) positions.stream()
                .filter(position -> position.getRealizedPnl() != null)
                .filter(position -> position.getRealizedPnl().compareTo(BigDecimal.ZERO) < 0)
                .count();
    }

    private int countSidePositions(List<Position> positions, PositionSide side) {
        return (int) positions.stream()
                .filter(position -> position.getSide() == side)
                .count();
    }

    private int countLiquidatedPositions(List<Position> positions) {
        return (int) positions.stream()
                .filter(position -> position.getStatus() == PositionStatus.LIQUIDATED)
                .count();
    }

    private int calculateMaxLeverage(List<Position> positions) {
        return positions.stream()
                .mapToInt(Position::getLeverage)
                .max()
                .orElse(0);
    }

    private BigDecimal calculateAvgLeverage(List<Position> positions) {
        if (positions.isEmpty()) {
            return RATE_ZERO;
        }

        BigDecimal sum = positions.stream()
                .map(position -> BigDecimal.valueOf(position.getLeverage()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return sum.divide(BigDecimal.valueOf(positions.size()), RATE_SCALE, RoundingMode.HALF_UP);
    }

    private BigDecimal calculateMarketReturn(List<BigDecimal> closePrices) {
        if (closePrices.size() < 2) {
            return RATE_ZERO;
        }

        BigDecimal firstClose = closePrices.get(0);
        BigDecimal lastClose = closePrices.get(closePrices.size() - 1);
        if (firstClose.compareTo(BigDecimal.ZERO) == 0) {
            return RATE_ZERO;
        }

        return lastClose.subtract(firstClose)
                .divide(firstClose, CALCULATION_SCALE, RoundingMode.HALF_UP)
                .multiply(PERCENT)
                .setScale(RATE_SCALE, RoundingMode.HALF_UP);
    }

    private BigDecimal calculateAvgProfitRate(List<Position> positions) {
        List<BigDecimal> profitRates = positions.stream()
                .map(Position::getProfitRate)
                .filter(Objects::nonNull)
                .toList();
        if (profitRates.isEmpty()) {
            return null;
        }

        BigDecimal sum = profitRates.stream()
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return sum.divide(BigDecimal.valueOf(profitRates.size()), RATE_SCALE, RoundingMode.HALF_UP);
    }

    private BigDecimal calculateMaxProfitRate(List<Position> positions) {
        return positions.stream()
                .map(Position::getProfitRate)
                .filter(Objects::nonNull)
                .filter(profitRate -> profitRate.compareTo(BigDecimal.ZERO) > 0)
                .max(BigDecimal::compareTo)
                .orElse(null);
    }

    private BigDecimal calculateMaxProfitAmount(List<Position> positions) {
        return positions.stream()
                .map(Position::getRealizedPnl)
                .filter(Objects::nonNull)
                .filter(realizedPnl -> realizedPnl.compareTo(BigDecimal.ZERO) > 0)
                .max(BigDecimal::compareTo)
                .map(this::toMoneyScale)
                .orElse(null);
    }

    private BigDecimal calculateMaxLossRate(List<Position> positions) {
        return positions.stream()
                .map(Position::getProfitRate)
                .filter(Objects::nonNull)
                .filter(profitRate -> profitRate.compareTo(BigDecimal.ZERO) < 0)
                .min(BigDecimal::compareTo)
                .orElse(null);
    }

    private BigDecimal calculateMaxLossAmount(List<Position> positions) {
        return positions.stream()
                .map(Position::getRealizedPnl)
                .filter(Objects::nonNull)
                .filter(realizedPnl -> realizedPnl.compareTo(BigDecimal.ZERO) < 0)
                .min(BigDecimal::compareTo)
                .map(this::toMoneyScale)
                .orElse(null);
    }

    private BigDecimal calculateMaxDrawdown(List<BigDecimal> closePrices) {
        if (closePrices.size() < 2) {
            return RATE_ZERO;
        }

        BigDecimal peak = closePrices.get(0);
        BigDecimal maxDrawdown = RATE_ZERO;
        for (BigDecimal closePrice : closePrices) {
            if (closePrice.compareTo(peak) > 0) {
                peak = closePrice;
                continue;
            }
            if (peak.compareTo(BigDecimal.ZERO) == 0) {
                continue;
            }

            BigDecimal drawdown = peak.subtract(closePrice)
                    .divide(peak, CALCULATION_SCALE, RoundingMode.HALF_UP)
                    .multiply(PERCENT)
                    .setScale(RATE_SCALE, RoundingMode.HALF_UP);
            if (drawdown.compareTo(maxDrawdown) > 0) {
                maxDrawdown = drawdown;
            }
        }

        return maxDrawdown;
    }

    private Long calculateAvgHoldingSeconds(List<Position> positions) {
        List<Long> holdingSeconds = positions.stream()
                .filter(position -> position.getOpenedAt() != null && position.getClosedAt() != null)
                .map(position -> ChronoUnit.SECONDS.between(position.getOpenedAt(), position.getClosedAt()))
                .toList();
        if (holdingSeconds.isEmpty()) {
            return null;
        }

        long totalSeconds = holdingSeconds.stream()
                .mapToLong(Long::longValue)
                .sum();
        return BigDecimal.valueOf(totalSeconds)
                .divide(BigDecimal.valueOf(holdingSeconds.size()), 0, RoundingMode.HALF_UP)
                .longValue();
    }

    private BigDecimal toMoneyScale(BigDecimal value) {
        return value.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    }
}
