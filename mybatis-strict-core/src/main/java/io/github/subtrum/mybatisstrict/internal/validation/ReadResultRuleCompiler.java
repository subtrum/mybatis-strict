package io.github.subtrum.mybatisstrict.internal.validation;

import io.github.subtrum.mybatisstrict.internal.error.StrictErrorCode;
import io.github.subtrum.mybatisstrict.internal.metadata.EntityMetadata;
import io.github.subtrum.mybatisstrict.internal.metadata.FieldMetadata;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Negative;
import jakarta.validation.constraints.NegativeOrZero;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.lang.annotation.Annotation;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/** Validates startup Jakarta constraint declarations and compiles runtime read-result rules. */
final class ReadResultRuleCompiler {
    private static final String JAKARTA_CONSTRAINTS_PACKAGE = "jakarta.validation.constraints";
    private static final Set<Class<? extends Annotation>> SUPPORTED_CONSTRAINTS = Set.of(
            NotNull.class,
            NotEmpty.class,
            NotBlank.class,
            Size.class,
            Pattern.class,
            Min.class,
            Max.class,
            Positive.class,
            PositiveOrZero.class,
            Negative.class,
            NegativeOrZero.class,
            DecimalMin.class,
            DecimalMax.class,
            Digits.class);

    private ReadResultRuleCompiler() {}

    static void validateSupportedAnnotations(EntityMetadata entity) {
        for (FieldMetadata field : entity.getFields()) {
            Class<?> boxed = FieldMetadata.box(field.getType());
            for (Annotation annotation : field.getAnnotations()) {
                Class<? extends Annotation> type = annotation.annotationType();
                if (!JAKARTA_CONSTRAINTS_PACKAGE.equals(type.getPackageName())) {
                    continue;
                }
                if (!SUPPORTED_CONSTRAINTS.contains(type)) {
                    throw StrictErrorCode.MS_B_0010.illegalArgument(String.format(
                            "Unsupported Jakarta validation annotation @%s on %s.%s",
                            type.getSimpleName(), entity.getType().getName(), field.getProperty()));
                }
                validateAnnotationTargetType(entity, field, boxed, type);
            }
        }
    }

    static List<Rule> compile(EntityMetadata entity) {
        List<Rule> rules = new ArrayList<>();
        for (FieldMetadata field : entity.getFields()) {
            addPresenceRules(field, rules);
            addSizeRules(field, rules);
            addPatternRules(field, rules);
            addNumericBoundRules(field, rules);
        }
        return List.copyOf(rules);
    }

    private static void validateAnnotationTargetType(
            EntityMetadata entity, FieldMetadata field, Class<?> boxed, Class<? extends Annotation> type) {
        boolean isNumber = Number.class.isAssignableFrom(boxed);
        boolean isText = CharSequence.class.isAssignableFrom(boxed);
        if ((type == NotBlank.class || type == Pattern.class) && !isText) {
            throw StrictErrorCode.MS_B_0010.illegalArgument(String.format(
                    "@%s requires a CharSequence field on %s.%s",
                    type.getSimpleName(), entity.getType().getName(), field.getProperty()));
        }
        if ((type == NotEmpty.class || type == Size.class) && !isText && boxed != byte[].class) {
            throw StrictErrorCode.MS_B_0010.illegalArgument(String.format(
                    "@%s requires a CharSequence or byte[] field on %s.%s",
                    type.getSimpleName(), entity.getType().getName(), field.getProperty()));
        }
        if ((type == Min.class
                        || type == Max.class
                        || type == Positive.class
                        || type == PositiveOrZero.class
                        || type == Negative.class
                        || type == NegativeOrZero.class)
                && !isNumber) {
            throw StrictErrorCode.MS_B_0010.illegalArgument(String.format(
                    "@%s requires a Number field on %s.%s",
                    type.getSimpleName(), entity.getType().getName(), field.getProperty()));
        }
        if ((type == DecimalMin.class || type == DecimalMax.class || type == Digits.class) && !isNumber && !isText) {
            throw StrictErrorCode.MS_B_0010.illegalArgument(String.format(
                    "@%s requires a Number or CharSequence field on %s.%s",
                    type.getSimpleName(), entity.getType().getName(), field.getProperty()));
        }
    }

    private static void addPresenceRules(FieldMetadata field, List<Rule> rules) {
        if (field.annotations(NotNull.class).length > 0) {
            rules.add(new Rule(field, "NotNull", value -> value != null));
        }
        if (field.annotations(NotEmpty.class).length > 0) {
            rules.add(new Rule(field, "NotEmpty", value -> ValidationSupport.sizeOrNegativeOne(value) > 0));
        }
        if (field.annotations(NotBlank.class).length > 0) {
            Predicate<Object> notBlank = value ->
                    value instanceof CharSequence text && !text.toString().isBlank();
            rules.add(new Rule(field, "NotBlank", notBlank));
        }
    }

    private static void addSizeRules(FieldMetadata field, List<Rule> rules) {
        for (Size constraint : field.annotations(Size.class)) {
            int min = constraint.min();
            int max = constraint.max();
            Predicate<Object> validSize = value -> {
                if (value == null) {
                    return true;
                }
                int length = ValidationSupport.sizeOrNegativeOne(value);
                return length >= min && length <= max;
            };
            rules.add(new Rule(field, "Size", validSize));
        }
    }

    private static void addPatternRules(FieldMetadata field, List<Rule> rules) {
        for (Pattern constraint : field.annotations(Pattern.class)) {
            int flags = 0;
            for (Pattern.Flag flag : constraint.flags()) {
                flags |= flag.getValue();
            }
            var regex = java.util.regex.Pattern.compile(constraint.regexp(), flags);
            Predicate<Object> matches = value -> {
                if (value == null) {
                    return true;
                }
                return value instanceof CharSequence text && regex.matcher(text).matches();
            };
            rules.add(new Rule(field, "Pattern", matches));
        }
    }

    private static void addNumericBoundRules(FieldMetadata field, List<Rule> rules) {
        for (Min constraint : field.annotations(Min.class)) {
            BigDecimal limit = BigDecimal.valueOf(constraint.value());
            rules.add(new Rule(field, "Min", value -> ValidationSupport.withinBound(value, limit, true)));
        }
        for (Max constraint : field.annotations(Max.class)) {
            BigDecimal limit = BigDecimal.valueOf(constraint.value());
            rules.add(new Rule(field, "Max", value -> ValidationSupport.withinBound(value, limit, false)));
        }
        if (field.annotations(Positive.class).length > 0) {
            rules.add(new Rule(field, "Positive", value -> compareZero(value, 1, false)));
        }
        if (field.annotations(PositiveOrZero.class).length > 0) {
            rules.add(new Rule(field, "PositiveOrZero", value -> compareZero(value, 1, true)));
        }
        if (field.annotations(Negative.class).length > 0) {
            rules.add(new Rule(field, "Negative", value -> compareZero(value, -1, false)));
        }
        if (field.annotations(NegativeOrZero.class).length > 0) {
            rules.add(new Rule(field, "NegativeOrZero", value -> compareZero(value, -1, true)));
        }
        for (DecimalMin constraint : field.annotations(DecimalMin.class)) {
            BigDecimal limit = new BigDecimal(constraint.value());
            boolean inclusive = constraint.inclusive();
            rules.add(new Rule(field, "DecimalMin", value -> compareBound(value, limit, true, inclusive)));
        }
        for (DecimalMax constraint : field.annotations(DecimalMax.class)) {
            BigDecimal limit = new BigDecimal(constraint.value());
            boolean inclusive = constraint.inclusive();
            rules.add(new Rule(field, "DecimalMax", value -> compareBound(value, limit, false, inclusive)));
        }
        for (Digits constraint : field.annotations(Digits.class)) {
            int maxInteger = constraint.integer();
            int maxFraction = constraint.fraction();
            rules.add(new Rule(field, "Digits", value -> validDigits(value, maxInteger, maxFraction)));
        }
    }

    private static boolean compareZero(Object value, int expectedSign, boolean allowZero) {
        if (value == null) {
            return true;
        }
        BigDecimal number = ValidationSupport.toBigDecimalOrNull(value);
        if (number == null) {
            return false;
        }
        int sign = number.signum();
        if (allowZero && sign == 0) {
            return true;
        }
        return sign == expectedSign;
    }

    private static boolean compareBound(Object value, BigDecimal limit, boolean minimum, boolean inclusive) {
        if (value == null) {
            return true;
        }
        BigDecimal number = ValidationSupport.toBigDecimalOrNull(value);
        if (number == null) {
            return false;
        }
        int comparison = number.compareTo(limit);
        if (inclusive && comparison == 0) {
            return true;
        }
        if (minimum) {
            return comparison > 0;
        }
        return comparison < 0;
    }

    private static boolean validDigits(Object value, int maxInteger, int maxFraction) {
        if (value == null) {
            return true;
        }
        BigDecimal number = ValidationSupport.toBigDecimalOrNull(value);
        if (number == null) {
            return false;
        }
        int fractionDigits = Math.max(0, number.scale());
        int integerDigits = Math.max(0, number.precision() - number.scale());
        return integerDigits <= maxInteger && fractionDigits <= maxFraction;
    }

    record Rule(FieldMetadata field, String name, Predicate<Object> valid) {
        boolean isValid(Object value) {
            return valid.test(value);
        }
    }
}
