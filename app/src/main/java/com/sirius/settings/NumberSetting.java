package com.sirius.settings;

public final class NumberSetting extends Setting<Double> {
    private final double min;
    private final double max;
    private final double step;

    public NumberSetting(String id, String name, double defaultValue,
                         double min, double max, double step) {
        super(id, name, validateDefault(defaultValue, min, max, step));
        this.min = min;
        this.max = max;
        this.step = step;
        setValue(defaultValue);
    }

    private static double validateDefault(double value, double min, double max, double step) {
        if (!Double.isFinite(min) || !Double.isFinite(max) || !Double.isFinite(step)
                || !Double.isFinite(value) || min > max || step <= 0.0
                || value < min || value > max) {
            throw new IllegalArgumentException("Invalid number setting range");
        }
        return value;
    }

    @Override
    protected Double normalize(Double candidate) {
        if (!Double.isFinite(candidate)) throw new IllegalArgumentException("Number must be finite");
        double clamped = Math.max(min, Math.min(max, candidate));
        double snapped = min + Math.rint((clamped - min) / step) * step;
        return Math.max(min, Math.min(max, snapped));
    }

    @Override public Object toJsonValue() { return getValue(); }

    @Override
    public void applyJsonValue(Object value) {
        if (!(value instanceof Number)) throw new IllegalArgumentException("Expected number for " + getId());
        setValue(((Number) value).doubleValue());
    }

    public double getMin() { return min; }
    public double getMax() { return max; }
    public double getStep() { return step; }
}
