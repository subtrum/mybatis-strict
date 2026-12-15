package io.github.subtrum.mybatisstrict.annotation;

/** Logical SQL integer width for {@link DbInt}. */
public enum IntSize {
    /** 8-bit signed integer ({@code TINYINT}, range {@code -128..127}; widened to {@code SMALLINT} on PostgreSQL). */
    TINY,
    /** 16-bit signed integer ({@code SMALLINT}, range {@code -32768..32767}). */
    SMALL,
    /** 32-bit signed integer ({@code INT} / {@code INTEGER}). */
    INT,
    /** 64-bit signed integer ({@code BIGINT}). */
    BIG
}
