package com.sirius.event;

public final class UpdateEvent extends SiriusEvent {
    private final long deltaNanos;

    public UpdateEvent(long deltaNanos) {
        this.deltaNanos = Math.max(0L, deltaNanos);
    }

    public long getDeltaNanos() { return deltaNanos; }
    public float getDeltaSeconds() { return deltaNanos / 1_000_000_000.0f; }
}
