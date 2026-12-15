package io.github.subtrum.mybatisstrict.annotation;

/** Logical SQL floating-point width for {@link DbFloat}. */
public enum FloatSize {
    /** Single-precision 32-bit floating-point ({@code FLOAT} / {@code REAL}). */
    FLOAT,
    /** Double-precision 64-bit floating-point ({@code DOUBLE} / {@code DOUBLE PRECISION}). */
    DOUBLE
}
