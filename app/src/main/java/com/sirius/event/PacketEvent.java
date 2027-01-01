package com.sirius.event;

/**
 * Adapter-level packet notification. The companion app cannot inspect or
 * intercept Minecraft Bedrock's private network traffic.
 */
public final class PacketEvent extends SiriusEvent {
    public enum Direction { SEND, RECEIVE }

    private final Direction direction;
    private final Object payload;

    public PacketEvent(Direction direction, Object payload) {
        if (direction == null) throw new IllegalArgumentException("direction cannot be null");
        this.direction = direction;
        this.payload = payload;
    }

    public Direction getDirection() { return direction; }
    public Object getPayload() { return payload; }
}
