package io.github.subtrum.mybatisstrict.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Marks the single Long primary key of an entity and defines its generation strategy. */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface DbId {
    /**
     * Primary key generation strategy (defaults to {@link IdStrategy#SNOWFLAKE}).
     *
     * @return the ID generation strategy
     */
    IdStrategy value() default IdStrategy.SNOWFLAKE;

    /**
     * Overrides the column name. An empty value uses the active MyBatis naming rule.
     *
     * @return explicit column name, or empty string for naming-rule inference
     */
    String column() default "";
}
