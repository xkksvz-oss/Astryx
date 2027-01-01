package com.sirius.settings;

import java.util.concurrent.CopyOnWriteArrayList;

public abstract class Setting<T> {
    public interface Listener<T> {
        void onChanged(Setting<T> setting, T oldValue, T newValue);
    }

    private final String id;
    private final String displayName;
    private final T defaultValue;
    private final CopyOnWriteArrayList<Listener<T>> listeners = new CopyOnWriteArrayList<>();
    private volatile T value;

    protected Setting(String id, String displayName, T defaultValue) {
        if (id == null || !id.matches("[A-Za-z0-9_.-]{1,64}")) {
            throw new IllegalArgumentException("Invalid setting id");
        }
        if (displayName == null || displayName.trim().isEmpty() || defaultValue == null) {
            throw new IllegalArgumentException("Invalid setting metadata");
        }
        this.id = id;
        this.displayName = displayName.trim();
        this.defaultValue = defaultValue;
        this.value = defaultValue;
    }

    public final synchronized void setValue(T candidate) {
        if (candidate == null) throw new IllegalArgumentException("Setting value cannot be null");
        T normalized = normalize(candidate);
        T previous = value;
        if (previous.equals(normalized)) return;
        value = normalized;
        for (Listener<T> listener : listeners) {
            listener.onChanged(this, previous, normalized);
        }
    }

    protected abstract T normalize(T candidate);
    public abstract Object toJsonValue();
    public abstract void applyJsonValue(Object value);

    public final void addListener(Listener<T> listener) {
        if (listener != null) listeners.addIfAbsent(listener);
    }

    public final void removeListener(Listener<T> listener) { listeners.remove(listener); }
    public final String getId() { return id; }
    public final String getDisplayName() { return displayName; }
    public final T getDefaultValue() { return defaultValue; }
    public final T getValue() { return value; }
    public final void reset() { setValue(defaultValue); }
}
