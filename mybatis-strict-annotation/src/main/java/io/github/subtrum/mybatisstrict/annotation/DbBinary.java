package io.github.subtrum.mybatisstrict.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Declares a SQL binary column ({@code VARBINARY} or tiered {@code BLOB}). */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface DbBinary {
    /**
     * Maximum byte length for {@link BinaryKind#VARBINARY}; must be {@code -1} for BLOB kinds.
     *
     * @return positive byte length for {@code VARBINARY}, or {@code -1} for BLOB kinds
     */
    int length() default -1;

    /**
     * Logical binary column kind. Defaults to {@link BinaryKind#VARBINARY}.
     *
     * @return the logical binary kind
     */
    BinaryKind kind() default BinaryKind.VARBINARY;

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
