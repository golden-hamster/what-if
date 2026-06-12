package com.goldenhamster.whatif.service;

import com.goldenhamster.whatif.dto.ApiResponse;
import com.goldenhamster.whatif.dto.simulation.response.SimulationStreamResponse;
import com.goldenhamster.whatif.exception.SimulationPlaybackSessionNotFoundException;
import java.io.IOException;
import java.time.LocalDateTime;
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
    private static final long HEARTBEAT_INTERVAL_MILLIS = 15_000L;
    private static final String HEARTBEAT_COMMENT = "heartbeat";
    private static final String CONNECTED_EVENT_NAME = "connected";
    private static final String CANDLES_EVENT_NAME = "candles";

    private final TaskExecutor taskExecutor;
    private final SimulationTickService simulationTickService;
    private final ConcurrentMap<Long, SimulationStreamSession> sessions = new ConcurrentHashMap<>();

    public SseEmitter streamMySimulation(Long userId) {
        SimulationStreamClockSnapshot snapshot = simulationTickService.getStreamClockSnapshot(userId);

        SseEmitter emitter = new SseEmitter(NEVER_TIMEOUT);
        SimulationStreamSession session = new SimulationStreamSession(
                userId,
                emitter,
                snapshot,
                System.currentTimeMillis()
        );
        replaceSession(userId, session);
        registerEmitterCallbacks(session);
        if (!sendConnected(session)) {
            removeIfCurrent(session);
            return emitter;
        }

        taskExecutor.execute(() -> run(session));
        return emitter;
    }

    public void changePlaybackSpeed(Long userId, int speed) {
        SimulationPlaybackSpeed.validate(speed);
        simulationTickService.validateSimulationExists(userId);

        SimulationStreamSession session = sessions.get(userId);
        if (session == null || !session.isRunning()) {
            throw new SimulationPlaybackSessionNotFoundException();
        }
        session.changeSpeed(speed, System.currentTimeMillis());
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
        long lastEventSentAtMillis = System.currentTimeMillis();
        try {
            while (isCurrentAndRunning(session)) {
                long nowMillis = System.currentTimeMillis();
                if (!session.hasNextCandle()) {
                    completeCurrent(session);
                    return;
                }
                if (!session.canSendNextCandle(nowMillis)) {
                    if (shouldSendHeartbeat(nowMillis, lastEventSentAtMillis)) {
                        if (!sendHeartbeat(session)) {
                            return;
                        }
                        lastEventSentAtMillis = nowMillis;
                    }
                    if (!sleepUntilNextPoll()) {
                        session.stop();
                    }
                    continue;
                }

                Optional<SimulationTickResult> optionalTickResult = simulationTickService.prepareNextTick(
                        session.getUserId()
                );
                if (optionalTickResult.isEmpty()) {
                    completeCurrent(session);
                    return;
                }

                SimulationTickResult tickResult = optionalTickResult.get();
                if (!isCurrentAndRunning(session)) {
                    return;
                }

                send(session, tickResult);
                if (!isCurrentAndRunning(session)) {
                    return;
                }
                lastEventSentAtMillis = nowMillis;

                simulationTickService.completeTick(session.getUserId(), tickResult.checkpointTime());
                Optional<LocalDateTime> nextCandleAvailableTime = simulationTickService.findNextCandleAvailableTime(
                        session.getUserId()
                );
                session.updateNextCandleAvailableTime(nextCandleAvailableTime);
                if (nextCandleAvailableTime.isEmpty()) {
                    completeCurrent(session);
                    return;
                }
                if (!sleepUntilNextPoll()) {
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

    private boolean shouldSendHeartbeat(long nowMillis, long lastEventSentAtMillis) {
        return nowMillis - lastEventSentAtMillis >= HEARTBEAT_INTERVAL_MILLIS;
    }

    private void send(SimulationStreamSession session, SimulationTickResult tickResult) {
        SimulationStreamResponse response = SimulationStreamResponse.of(
                tickResult.timeframe(),
                session.getSpeed(),
                tickResult.firstSequence(),
                tickResult.candles()
        );
        try {
            session.getEmitter().send(
                    SseEmitter.event()
                            .name(CANDLES_EVENT_NAME)
                            .data(ApiResponse.ok(response), MediaType.APPLICATION_JSON)
            );
        } catch (IOException | IllegalStateException exception) {
            session.stop();
        }
    }

    private boolean sendHeartbeat(SimulationStreamSession session) {
        try {
            session.getEmitter().send(
                    SseEmitter.event()
                            .comment(HEARTBEAT_COMMENT)
            );
            return true;
        } catch (IOException | IllegalStateException exception) {
            session.stop();
            return false;
        }
    }

    private boolean sendConnected(SimulationStreamSession session) {
        try {
            session.getEmitter().send(
                    SseEmitter.event()
                            .name(CONNECTED_EVENT_NAME)
                            .data(ApiResponse.ok(null), MediaType.APPLICATION_JSON)
            );
            return true;
        } catch (IOException | IllegalStateException exception) {
            session.stop();
            session.getEmitter().completeWithError(exception);
            return false;
        }
    }

    private boolean sleepUntilNextPoll() {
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
