package com.sirius.settings;

public final class BooleanSetting extends Setting<Boolean> {
    public BooleanSetting(String id, String name, boolean defaultValue) {
        super(id, name, defaultValue);
    }

    @Override protected Boolean normalize(Boolean candidate) { return candidate; }
    @Override public Object toJsonValue() { return getValue(); }

    @Override
    public void applyJsonValue(Object value) {
        if (!(value instanceof Boolean)) throw new IllegalArgumentException("Expected boolean for " + getId());
        setValue((Boolean) value);
    }
}
