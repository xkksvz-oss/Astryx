package com.sirius.event;

public abstract class SiriusEvent {
    private final long createdAtNanos = System.nanoTime();

    public final long getCreatedAtNanos() {
        return createdAtNanos;
    }
}
