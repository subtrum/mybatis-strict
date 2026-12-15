package io.github.subtrum.mybatisstrict.annotation;

/** Primary key generation strategy for an entity {@link DbId} field. */
public enum IdStrategy {
    /** Assigns a positive 64-bit Snowflake ID before inserting. */
    SNOWFLAKE,

    /** Uses database-generated keys and reads back the assigned ID. */
    AUTO
}
