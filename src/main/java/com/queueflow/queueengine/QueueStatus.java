package com.queueflow.queueengine;

public enum QueueStatus {
    BOOKED,
    ARRIVED,
    IN_CONSULT,
    DONE,
    NO_SHOW,
    SKIPPED,
    CANCELLED;

    public boolean isPending() {
        return this == BOOKED || this == ARRIVED;
    }

    public boolean isTerminal() {
        return this == DONE || this == NO_SHOW || this == SKIPPED || this == CANCELLED;
    }
}
