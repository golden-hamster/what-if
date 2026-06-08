package com.goldenhamster.whatif.service;

import com.goldenhamster.whatif.dto.ApiResponse;
import com.goldenhamster.whatif.exception.SimulationPlaybackSessionNotFoundException;
import java.io.IOException;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import lombok.RequiredArgsConstructor;
import org.springframework.core.task.TaskExecutor;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Service
@RequiredArgsConstructor
public class SimulationStreamService {

    private static final long NEVER_TIMEOUT = 0L;
    private static final long STREAM_INTERVAL_MILLIS = 1_000L;

    private final TaskExecutor taskExecutor;
    private final SimulationProgressService simulationProgressService;
    private final ConcurrentMap<Long, SimulationStreamSession> sessions = new ConcurrentHashMap<>();

    public SseEmitter streamMySimulation(Long userId) {
        simulationProgressService.ensureSimulationExists(userId);

        SseEmitter emitter = new SseEmitter(NEVER_TIMEOUT);
        SimulationStreamSession session = new SimulationStreamSession(userId, emitter);
        replaceSession(userId, session);
        registerEmitterCallbacks(session);
        taskExecutor.execute(() -> run(session));
        return emitter;
    }

    public void changePlaybackSpeed(Long userId, int speed) {
        SimulationPlaybackSpeed.validate(speed);
        simulationProgressService.ensureSimulationExists(userId);

        SimulationStreamSession session = sessions.get(userId);
        if (session == null || !session.isRunning()) {
            throw new SimulationPlaybackSessionNotFoundException();
        }
        session.changeSpeed(speed);
    }

    private void replaceSession(Long userId, SimulationStreamSession session) {
        SimulationStreamSession previous = sessions.put(userId, session);
        if (previous != null) {
            previous.complete();
        }
    }

    private void registerEmitterCallbacks(SimulationStreamSession session) {
        SseEmitter emitter = session.getEmitter();
        emitter.onCompletion(() -> removeIfCurrent(session));
        emitter.onTimeout(() -> {
            session.stop();
            removeIfCurrent(session);
        });
        emitter.onError(error -> {
            session.stop();
            removeIfCurrent(session);
        });
    }

    private void run(SimulationStreamSession session) {
        try {
            while (isCurrentAndRunning(session)) {
                Optional<SimulationStreamBatch> optionalBatch = simulationProgressService.prepareNextBatch(
                        session.getUserId(),
                        session.getSpeed()
                );
                if (optionalBatch.isEmpty()) {
                    completeCurrent(session);
                    return;
                }

                SimulationStreamBatch batch = optionalBatch.get();
                if (!isCurrentAndRunning(session)) {
                    return;
                }

                send(session, batch);
                if (!isCurrentAndRunning(session)) {
                    return;
                }

                simulationProgressService.updateCurrentTime(session.getUserId(), batch.lastOpenTime());
                if (!sleepUntilNextTick()) {
                    session.stop();
                }
            }
        } catch (RuntimeException exception) {
            session.stop();
            completeWithErrorIfCurrent(session, exception);
        } finally {
            removeIfCurrent(session);
        }
    }

    private void send(SimulationStreamSession session, SimulationStreamBatch batch) {
        try {
            session.getEmitter().send(
                    SseEmitter.event()
                            .name("candles")
                            .data(ApiResponse.ok(batch.response()), MediaType.APPLICATION_JSON)
            );
        } catch (IOException | IllegalStateException exception) {
            session.stop();
        }
    }

    private boolean sleepUntilNextTick() {
        try {
            Thread.sleep(STREAM_INTERVAL_MILLIS);
            return true;
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private boolean isCurrentAndRunning(SimulationStreamSession session) {
        return session.isRunning() && sessions.get(session.getUserId()) == session;
    }

    private void completeCurrent(SimulationStreamSession session) {
        if (isCurrentAndRunning(session)) {
            session.complete();
        }
    }

    private void completeWithErrorIfCurrent(SimulationStreamSession session, RuntimeException exception) {
        if (sessions.get(session.getUserId()) == session) {
            session.getEmitter().completeWithError(exception);
        }
    }

    private void removeIfCurrent(SimulationStreamSession session) {
        sessions.remove(session.getUserId(), session);
    }
}
