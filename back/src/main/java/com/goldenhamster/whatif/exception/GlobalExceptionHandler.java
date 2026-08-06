package com.goldenhamster.whatif.exception;

import static net.logstash.logback.argument.StructuredArguments.kv;

import com.goldenhamster.whatif.dto.ApiResponse;
import com.goldenhamster.whatif.exception.ai.AiReportClientException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(BadRequestException.class)
    public ResponseEntity<ApiResponse<Void>> handleBadRequest(BadRequestException exception) {
        logHandledException(HttpStatus.BAD_REQUEST, exception);
        return errorResponse(HttpStatus.BAD_REQUEST, exception.getMessage());
    }

    @ExceptionHandler(UnauthorizedException.class)
    public ResponseEntity<ApiResponse<Void>> handleUnauthorized(UnauthorizedException exception) {
        logHandledException(HttpStatus.UNAUTHORIZED, exception);
        return errorResponse(HttpStatus.UNAUTHORIZED, exception.getMessage());
    }

    @ExceptionHandler(ForbiddenException.class)
    public ResponseEntity<ApiResponse<Void>> handleForbidden(ForbiddenException exception) {
        logHandledException(HttpStatus.FORBIDDEN, exception);
        return errorResponse(HttpStatus.FORBIDDEN, exception.getMessage());
    }

    @ExceptionHandler(NotFoundException.class)
    public ResponseEntity<ApiResponse<Void>> handleNotFound(NotFoundException exception) {
        logHandledException(HttpStatus.NOT_FOUND, exception);
        return errorResponse(HttpStatus.NOT_FOUND, exception.getMessage());
    }

    @ExceptionHandler(ConflictException.class)
    public ResponseEntity<ApiResponse<Void>> handleConflict(ConflictException exception) {
        logHandledException(HttpStatus.CONFLICT, exception);
        return errorResponse(HttpStatus.CONFLICT, exception.getMessage());
    }

    @ExceptionHandler(AiReportClientException.class)
    public ResponseEntity<ApiResponse<Void>> handleAiReportClient(AiReportClientException exception) {
        logHandledException(HttpStatus.BAD_GATEWAY, exception);
        return errorResponse(HttpStatus.BAD_GATEWAY, exception.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Void>> handleMethodArgumentNotValid(
            MethodArgumentNotValidException exception
    ) {
        log.warn(
                "Validation failed",
                kv("status", HttpStatus.BAD_REQUEST.value()),
                kv("field_error_count", exception.getFieldErrorCount())
        );
        return errorResponse(HttpStatus.BAD_REQUEST, "요청 값이 올바르지 않습니다.");
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiResponse<Void>> handleMissingServletRequestParameter(
            MissingServletRequestParameterException exception
    ) {
        log.warn(
                "Request parameter missing",
                kv("status", HttpStatus.BAD_REQUEST.value()),
                kv("parameter", exception.getParameterName())
        );
        return errorResponse(
                HttpStatus.BAD_REQUEST,
                "필수 요청 파라미터가 누락되었습니다: " + exception.getParameterName()
        );
    }

    private void logHandledException(HttpStatus status, RuntimeException exception) {
        log.warn(
                "Handled exception",
                kv("status", status.value()),
                kv("exception", exception.getClass().getSimpleName()),
                kv("message", exception.getMessage())
        );
    }

    private ResponseEntity<ApiResponse<Void>> errorResponse(HttpStatus status, String message) {
        return ResponseEntity
                .status(status)
                .body(ApiResponse.error(status, message));
    }
}
