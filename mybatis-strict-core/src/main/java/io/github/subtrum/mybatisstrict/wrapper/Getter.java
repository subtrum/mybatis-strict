package io.github.subtrum.mybatisstrict.wrapper;

import java.io.Serializable;
import java.util.function.Function;

/**
 * Serializable unbound JavaBean getter method reference (such as {@code UserEntity::getUserName} or
 * {@code UserEntity::isEnabled}) used to reference persistent entity properties without string literals.
 *
 * @param <E> persistent entity type
 * @param <V> property value type
 */
@FunctionalInterface
public interface Getter<E, V> extends Function<E, V>, Serializable {}
