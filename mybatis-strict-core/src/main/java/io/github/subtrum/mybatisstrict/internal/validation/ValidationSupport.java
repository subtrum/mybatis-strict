package io.github.subtrum.mybatisstrict.internal.validation;

import java.lang.reflect.Array;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.Map;

final class ValidationSupport {
    private ValidationSupport() {}

    static int sizeOrNegativeOne(Object value) {
        if (value instanceof CharSequence text) {
            return text.length();
        }
        if (value instanceof Collection<?> collection) {
            return collection.size();
        }
        if (value instanceof Map<?, ?> map) {
            return map.size();
        }
        if (value != null && value.getClass().isArray()) {
            return Array.getLength(value);
        }
        return -1;
    }

    static BigDecimal toBigDecimalOrNull(Object value) {
        if (value instanceof BigDecimal decimal) {
            return decimal;
        }
        if (value instanceof Number) {
            try {
                return new BigDecimal(value.toString());
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        if (value instanceof CharSequence text) {
            try {
                return new BigDecimal(text.toString().trim());
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    static boolean withinBound(Object value, BigDecimal limit, boolean minimum) {
        if (value == null) {
            return true;
        }
        BigDecimal number = toBigDecimalOrNull(value);
        if (number == null) {
            return false;
        }
        int comparison = number.compareTo(limit);
        if (minimum) {
            return comparison >= 0;
        }
        return comparison <= 0;
    }
}
