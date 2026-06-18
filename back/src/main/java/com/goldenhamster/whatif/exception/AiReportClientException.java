package com.goldenhamster.whatif.exception;

public class AiReportClientException extends RuntimeException {

    public AiReportClientException(String message) {
        super(message);
    }

    public AiReportClientException(String message, Throwable cause) {
        super(message, cause);
    }
}
