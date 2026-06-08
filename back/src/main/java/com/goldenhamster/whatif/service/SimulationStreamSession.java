package com.goldenhamster.whatif.service;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

class SimulationStreamSession {

    private final Long userId;
    private final SseEmitter emitter;
    private final AtomicInteger speed = new AtomicInteger(SimulationPlaybackSpeed.DEFAULT_VALUE);
    private final AtomicBoolean running = new AtomicBoolean(true);

    SimulationStreamSession(Long userId, SseEmitter emitter) {
        this.userId = userId;
        this.emitter = emitter;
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
