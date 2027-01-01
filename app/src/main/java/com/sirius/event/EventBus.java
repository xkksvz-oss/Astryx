package com.sirius.event;

import java.util.concurrent.CopyOnWriteArrayList;

public final class EventBus {
    public interface Listener {
        void onEvent(SiriusEvent event);
    }

    private final CopyOnWriteArrayList<Listener> listeners = new CopyOnWriteArrayList<>();

    public void register(Listener listener) {
        if (listener == null) throw new IllegalArgumentException("listener cannot be null");
        if (!listeners.contains(listener)) listeners.add(listener);
    }

    public void unregister(Listener listener) {
        if (listener != null) listeners.remove(listener);
    }

    public void post(SiriusEvent event) {
        if (event == null) return;
        for (Listener listener : listeners) listener.onEvent(event);
    }

    public int getListenerCount() { return listeners.size(); }
    public void clear() { listeners.clear(); }
}
