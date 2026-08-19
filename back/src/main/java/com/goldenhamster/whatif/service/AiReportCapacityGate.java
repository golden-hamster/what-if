package com.goldenhamster.whatif.service;

import com.goldenhamster.whatif.config.OutboxProperties;
import java.util.Optional;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.stereotype.Component;

@Component
public class AiReportCapacityGate {

    private final Semaphore permits;

    public AiReportCapacityGate(OutboxProperties properties) {
        this.permits = new Semaphore(properties.maxInFlight());
    }

    public Optional<Reservation> tryAcquire() {
        if (!permits.tryAcquire()) {
            return Optional.empty();
        }
        return Optional.of(new Reservation(permits));
    }

    public static final class Reservation {

        private final Semaphore permits;
        private final AtomicBoolean released = new AtomicBoolean();

        private Reservation(Semaphore permits) {
            this.permits = permits;
        }

        public void release() {
            if (released.compareAndSet(false, true)) {
                permits.release();
            }
        }
    }
}
