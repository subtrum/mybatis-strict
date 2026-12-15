package io.github.subtrum.mybatisstrict.spi;

/**
 * Strategy interface for generating ordered 64-bit primary key values for
 * {@code @DbId(IdStrategy.SNOWFLAKE)} entities.
 */
public interface IdGenerator {
    /**
     * Generates the next positive primary key identifier.
     *
     * @return a generated 64-bit identifier
     */
    long nextId();
}
