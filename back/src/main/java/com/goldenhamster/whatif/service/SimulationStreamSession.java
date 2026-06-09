package com.goldenhamster.whatif.service;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

class SimulationStreamSession {

    private final Long userId;
    private final SseEmitter emitter;
    private final AtomicInteger speed = new AtomicInteger(SimulationPlaybackSpeed.DEFAULT_VALUE);
    private final AtomicBoolean running = new AtomicBoolean(true);
    private final AtomicLong lastAdvancedAtMillis;

    SimulationStreamSession(Long userId, SseEmitter emitter) {
        this(userId, emitter, System.currentTimeMillis());
    }

    SimulationStreamSession(Long userId, SseEmitter emitter, long startedAtMillis) {
        this.userId = userId;
        this.emitter = emitter;
        this.lastAdvancedAtMillis = new AtomicLong(startedAtMillis);
    }

    Long getUserId() {
        return userId;
    }

    SseEmitter getEmitter() {
        return emitter;
    }

    int getSpeed() {
        return speed.get();
    }

    void changeSpeed(int speed) {
        this.speed.set(speed);
    }

    boolean canAdvance(long nowMillis) {
        long elapsedMillis = nowMillis - lastAdvancedAtMillis.get();
        return elapsedMillis >= SimulationPlaybackSpeed.intervalMillisOf(getSpeed());
    }

    void markAdvanced(long nowMillis) {
        lastAdvancedAtMillis.set(nowMillis);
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
