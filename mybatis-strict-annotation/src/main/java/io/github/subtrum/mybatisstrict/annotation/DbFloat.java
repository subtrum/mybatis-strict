package io.github.subtrum.mybatisstrict.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Declares a SQL floating-point column (FLOAT or DOUBLE). */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface DbFloat {
    /**
     * Floating-point width. Defaults to {@link FloatSize#DOUBLE}.
     *
     * @return logical floating-point width
     */
    FloatSize value() default FloatSize.DOUBLE;

    /**
     * Overrides the column name. An empty value uses the active MyBatis naming rule.
     *
     * @return explicit column name, or empty string for naming-rule inference
     */
    String column() default "";

    /**
     * Whether the database column allows SQL NULL. Defaults to {@code false} ({@code NOT NULL}).
     *
     * @return {@code true} if the column allows SQL NULL
     */
    boolean nullable() default false;

    /**
     * Whether the database column defines a DEFAULT value allowing {@code null} on insert.
     *
     * @return {@code true} if the database supplies a default value on insert
     */
    boolean dbDefault() default false;

    /**
     * Whether the column is database-generated / read-only (omitted on insert, forbidden on
     * update).
     *
     * @return {@code true} if the column is database-managed and read-only
     */
    boolean readOnly() default false;
}
