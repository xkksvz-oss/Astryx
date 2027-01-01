package com.sirius.settings;

public final class ColorSetting extends Setting<Integer> {
    public ColorSetting(String id, String name, int argbDefault) {
        super(id, name, argbDefault);
    }

    @Override protected Integer normalize(Integer candidate) { return candidate; }
    @Override public Object toJsonValue() { return getValue(); }

    @Override
    public void applyJsonValue(Object value) {
        if (!(value instanceof Number)) throw new IllegalArgumentException("Expected ARGB integer");
        setValue(((Number) value).intValue());
    }
}
