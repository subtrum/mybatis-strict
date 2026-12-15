package io.github.subtrum.mybatisstrict.annotation;

/** Logical SQL string column kind for {@link DbString}. */
public enum StringKind {
    /** Variable-length character string (e.g. VARCHAR / VARCHAR2 / NVARCHAR). */
    VARCHAR,

    /** Fixed-length character string (e.g. CHAR / NCHAR). */
    CHAR
}
