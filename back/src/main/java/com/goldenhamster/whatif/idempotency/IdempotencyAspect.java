package com.goldenhamster.whatif.idempotency;

import com.goldenhamster.whatif.dto.ApiResponse;
import com.goldenhamster.whatif.exception.idempotency.IdempotencyResponseReadException;
import com.goldenhamster.whatif.exception.idempotency.MissingIdempotencyKeyException;
import com.goldenhamster.whatif.exception.UnauthorizedException;
import com.goldenhamster.whatif.security.AuthUser;
import com.goldenhamster.whatif.service.IdempotencyService;
import jakarta.servlet.http.HttpServletRequest;
import java.lang.reflect.Parameter;
import java.util.Map;
import java.util.TreeMap;
import lombok.RequiredArgsConstructor;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@Aspect
@Component
@RequiredArgsConstructor
public class IdempotencyAspect {

    private static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";

    private final IdempotencyService idempotencyService;

    @Around("@annotation(idempotent)")
    public Object handle(
            ProceedingJoinPoint joinPoint,
            Idempotent idempotent
    ) {
        Long userId = findUserId(joinPoint.getArgs());
        String idempotencyKey = getIdempotencyKey();
        Map<String, Object> payload = extractPayload(joinPoint);

        return idempotencyService.execute(
                userId,
                idempotencyKey,
                idempotent.operation(),
                payload,
                () -> proceed(joinPoint)
        );
    }

    private Long findUserId(Object[] args) {
        for (Object arg : args) {
            if (arg instanceof AuthUser authUser) {
                return authUser.id();
            }
        }
        throw new UnauthorizedException();
    }

    private String getIdempotencyKey() {
        ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attributes == null) {
            throw new MissingIdempotencyKeyException();
        }

        HttpServletRequest request = attributes.getRequest();
        return request.getHeader(IDEMPOTENCY_KEY_HEADER);
    }

    private Map<String, Object> extractPayload(ProceedingJoinPoint joinPoint) {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        Parameter[] parameters = signature.getMethod().getParameters();
        Object[] args = joinPoint.getArgs();
        Map<String, Object> payload = new TreeMap<>();

        for (int index = 0; index < parameters.length; index++) {
            Parameter parameter = parameters[index];
            Object arg = args[index];
            if (arg instanceof AuthUser) {
                continue;
            }
            if (parameter.isAnnotationPresent(RequestBody.class)) {
                payload.put("body", arg);
                continue;
            }
            PathVariable pathVariable = parameter.getAnnotation(PathVariable.class);
            if (pathVariable != null) {
                payload.put("path:" + annotationName(pathVariable, parameter, index), arg);
                continue;
            }
            RequestParam requestParam = parameter.getAnnotation(RequestParam.class);
            if (requestParam != null) {
                payload.put("query:" + annotationName(requestParam, parameter, index), arg);
            }
        }

        return payload;
    }

    private String annotationName(PathVariable annotation, Parameter parameter, int index) {
        if (!annotation.name().isBlank()) {
            return annotation.name();
        }
        if (!annotation.value().isBlank()) {
            return annotation.value();
        }
        if (parameter.isNamePresent()) {
            return parameter.getName();
        }
        return "arg" + index;
    }

    private String annotationName(RequestParam annotation, Parameter parameter, int index) {
        if (!annotation.name().isBlank()) {
            return annotation.name();
        }
        if (!annotation.value().isBlank()) {
            return annotation.value();
        }
        if (parameter.isNamePresent()) {
            return parameter.getName();
        }
        return "arg" + index;
    }

    @SuppressWarnings("unchecked")
    private ResponseEntity<ApiResponse<Object>> proceed(ProceedingJoinPoint joinPoint) {
        try {
            Object result = joinPoint.proceed();
            if (result instanceof ResponseEntity<?> response
                    && response.getBody() instanceof ApiResponse<?>) {
                return (ResponseEntity<ApiResponse<Object>>) response;
            }
            throw new IdempotencyResponseReadException(
                    new IllegalStateException("@Idempotent requires ResponseEntity<ApiResponse<?>>.")
            );
        } catch (RuntimeException exception) {
            throw exception;
        } catch (Throwable throwable) {
            throw new IllegalStateException("Failed to execute idempotent command.", throwable);
        }
    }
}
