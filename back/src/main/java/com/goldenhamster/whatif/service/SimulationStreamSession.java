package com.goldenhamster.whatif.service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

class SimulationStreamSession {

    private final Long userId;
    private final SseEmitter emitter;
    private final AtomicBoolean running = new AtomicBoolean(true);
    private LocalDateTime baseSimulationTime;
    private long baseRealTimeMillis;
    private int speed;
    private LocalDateTime nextCandleOpenTime;

    SimulationStreamSession(
            Long userId,
            SseEmitter emitter,
            SimulationStreamClockSnapshot snapshot,
            long startedAtMillis
    ) {
        this(userId, emitter, snapshot.currentTime(), snapshot.nextCandleOpenTime(), startedAtMillis);
    }

    SimulationStreamSession(
            Long userId,
            SseEmitter emitter,
            LocalDateTime baseSimulationTime,
            Optional<LocalDateTime> nextCandleOpenTime,
            long baseRealTimeMillis
    ) {
        this.userId = userId;
        this.emitter = emitter;
        this.baseSimulationTime = baseSimulationTime;
        this.baseRealTimeMillis = baseRealTimeMillis;
        this.speed = SimulationPlaybackSpeed.DEFAULT_VALUE;
        this.nextCandleOpenTime = nextCandleOpenTime.orElse(null);
    }

    Long getUserId() {
        return userId;
    }

    SseEmitter getEmitter() {
        return emitter;
    }

    synchronized int getSpeed() {
        return speed;
    }

    synchronized void changeSpeed(int speed, long nowMillis) {
        SimulationPlaybackSpeed.validate(speed);
        this.baseSimulationTime = getTargetSimulationTime(nowMillis);
        this.baseRealTimeMillis = nowMillis;
        this.speed = speed;
    }

    synchronized boolean canAdvance(long nowMillis) {
        if (nextCandleOpenTime == null) {
            return false;
        }
        return !getTargetSimulationTime(nowMillis).isBefore(nextCandleOpenTime);
    }

    synchronized void updateNextCandleOpenTime(Optional<LocalDateTime> nextCandleOpenTime) {
        this.nextCandleOpenTime = nextCandleOpenTime.orElse(null);
    }

    synchronized boolean hasNextCandle() {
        return nextCandleOpenTime != null;
    }

    private LocalDateTime getTargetSimulationTime(long nowMillis) {
        long elapsedMillis = Math.max(0L, nowMillis - baseRealTimeMillis);
        return baseSimulationTime.plus(Duration.ofMillis(elapsedMillis).multipliedBy(speed));
    }

    boolean isRunning() {
        return running.get();
    }

    void stop() {
        running.set(false);
    }

    void complete() {
        stop();
        emitter.complete();
    }
}
