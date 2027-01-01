package com.sirius.settings;

public final class StringSetting extends Setting<String> {
    private final int maxLength;

    public StringSetting(String id, String name, String defaultValue, int maxLength) {
        super(id, name, validateDefault(defaultValue, maxLength));
        this.maxLength = maxLength;
    }

    private static String validateDefault(String value, int maxLength) {
        if (maxLength < 1 || maxLength > 4096 || value == null || value.length() > maxLength) {
            throw new IllegalArgumentException("Invalid string setting");
        }
        return value;
    }

    @Override
    protected String normalize(String candidate) {
        return candidate.length() > maxLength ? candidate.substring(0, maxLength) : candidate;
    }

    @Override public Object toJsonValue() { return getValue(); }

    @Override
    public void applyJsonValue(Object value) {
        if (!(value instanceof String)) throw new IllegalArgumentException("Expected string for " + getId());
        setValue((String) value);
    }

    public int getMaxLength() { return maxLength; }
}
