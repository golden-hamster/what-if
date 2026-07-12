package com.goldenhamster.whatif.service;

public enum OutboxFailureTransition {
    RETRY_SCHEDULED,
    FAILED,
    STALE
}
