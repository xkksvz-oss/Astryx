package com.sirius.event;

/**
 * Platform adapter event. Bedrock does not expose a public Android 3D-render
 * callback, so no event is emitted until a supported renderer adapter exists.
 */
public final class Render3DEvent extends SiriusEvent {
    private final Object renderContext;

    public Render3DEvent(Object renderContext) {
        this.renderContext = renderContext;
    }

    public Object getRenderContext() { return renderContext; }
}
