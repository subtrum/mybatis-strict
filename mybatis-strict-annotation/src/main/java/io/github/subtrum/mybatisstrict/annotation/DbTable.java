package io.github.subtrum.mybatisstrict.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Declares the database table mapped by an entity. The value may include a schema name. */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface DbTable {
    /**
     * Table name (optionally schema-qualified as {@code schema.table}).
     *
     * @return the database table name
     */
    String value();
}
