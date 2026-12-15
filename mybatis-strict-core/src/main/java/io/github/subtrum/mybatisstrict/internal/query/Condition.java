package io.github.subtrum.mybatisstrict.internal.query;

import java.util.List;
import java.util.Objects;

public final class Condition {
    private final String property;
    private final Operator operator;
    private final List<Object> values;

    public Condition(String property, Operator operator, List<Object> values) {
        this.property = property;
        this.operator = operator;
        this.values = List.copyOf(values);
    }

    public String getProperty() {
        return property;
    }

    public Operator getOperator() {
        return operator;
    }

    public List<Object> getValues() {
        return values;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (other == null || getClass() != other.getClass()) {
            return false;
        }
        Condition that = (Condition) other;
        return Objects.equals(property, that.getProperty())
                && Objects.equals(operator, that.getOperator())
                && Objects.equals(values, that.getValues());
    }

    @Override
    public int hashCode() {
        return Objects.hash(property, operator, values);
    }

    @Override
    public String toString() {
        return "Condition[property=" + property + ", operator=" + operator + ", values=" + values + "]";
    }

    public enum Operator {
        EQ,
        NE,
        GT,
        GE,
        LT,
        LE,
        BETWEEN,
        IN,
        NOT_IN,
        IS_NULL,
        IS_NOT_NULL,
        LIKE
    }
}
