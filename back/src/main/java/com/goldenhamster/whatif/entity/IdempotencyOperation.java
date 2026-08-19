package com.goldenhamster.whatif.entity;

public enum IdempotencyOperation {
    CREATE_MARKET_ORDER,
    CREATE_LIMIT_ORDER,
    CANCEL_LIMIT_ORDER,
    CLOSE_ALL_POSITION,
    ADVANCE_SIMULATION,
    FINISH_SIMULATION,
    CREATE_AI_REPORT,
    CREATE_SIMULATION
}

