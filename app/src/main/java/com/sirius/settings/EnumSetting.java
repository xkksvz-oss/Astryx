package com.sirius.settings;

public final class EnumSetting<E extends Enum<E>> extends Setting<E> {
    private final Class<E> enumClass;
    private final E[] values;

    public EnumSetting(String id, String name, Class<E> enumClass, E defaultValue) {
        super(id, name, validate(enumClass, defaultValue));
        this.enumClass = enumClass;
        this.values = enumClass.getEnumConstants();
    }

    private static <T extends Enum<T>> T validate(Class<T> type, T value) {
        if (type == null || value == null || !type.isInstance(value)) {
            throw new IllegalArgumentException("Invalid enum setting");
        }
        return value;
    }

    @Override
    protected E normalize(E candidate) {
        if (!enumClass.isInstance(candidate)) throw new IllegalArgumentException("Wrong enum type");
        return candidate;
    }

    @Override public Object toJsonValue() { return getValue().name(); }

    @Override
    public void applyJsonValue(Object value) {
        if (!(value instanceof String)) throw new IllegalArgumentException("Expected enum name");
        setValue(Enum.valueOf(enumClass, (String) value));
    }

    public E[] getValues() { return values.clone(); }

    public void selectNext() {
        setValue(values[(getValue().ordinal() + 1) % values.length]);
    }
}
