package com.goldenhamster.whatif.logging;

import static net.logstash.logback.argument.StructuredArguments.kv;

import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;

@Slf4j
@Aspect
@Component
public class ServiceLogAspect {

    private static final long SLOW_SERVICE_THRESHOLD_MS = 500L;

    @Around("@within(org.springframework.stereotype.Service)")
    public Object logService(ProceedingJoinPoint joinPoint) throws Throwable {
        long startTime = System.currentTimeMillis();

        try {
            return joinPoint.proceed();
        } finally {
            long durationMs = System.currentTimeMillis() - startTime;
            String serviceName = joinPoint.getSignature().getDeclaringType().getSimpleName();
            String methodName = joinPoint.getSignature().getName();

            if (durationMs >= SLOW_SERVICE_THRESHOLD_MS) {
                log.warn(
                        "Slow Service",
                        kv("service", serviceName),
                        kv("method", methodName),
                        kv("duration_ms", durationMs)
                );
            } else if (log.isDebugEnabled()) {
                log.debug(
                        "Service duration",
                        kv("service", serviceName),
                        kv("method", methodName),
                        kv("duration_ms", durationMs)
                );
            }
        }
    }
}
