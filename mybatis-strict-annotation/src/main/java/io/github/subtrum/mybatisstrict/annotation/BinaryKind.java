package io.github.subtrum.mybatisstrict.annotation;

/**
 * Cross-database logical binary column kind for {@link DbBinary}.
 *
 * <table>
 *   <caption>Physical SQL type mapping across built-in databases</caption>
 *   <thead>
 *     <tr><th>Kind</th><th>MySQL</th><th>PostgreSQL</th><th>H2</th></tr>
 *   </thead>
 *   <tbody>
 *     <tr><td>{@link #VARBINARY}</td><td>{@code VARBINARY(n)} / {@code BINARY(n)}</td><td>{@code BYTEA}</td><td>{@code VARBINARY(n)} / {@code BINARY(n)}</td></tr>
 *     <tr><td>{@link #SMALL_BLOB}</td><td>{@code BLOB} (64 KiB)</td><td>{@code BYTEA}</td><td>{@code BLOB} (&gt;= 65,535)</td></tr>
 *     <tr><td>{@link #MEDIUM_BLOB}</td><td>{@code MEDIUMBLOB} (16 MiB)</td><td>{@code BYTEA}</td><td>{@code BLOB} (&gt;= 16,777,215)</td></tr>
 *     <tr><td>{@link #LARGE_BLOB}</td><td>{@code LONGBLOB} (4 GiB)</td><td>{@code BYTEA}</td><td>{@code BLOB} (unbounded)</td></tr>
 *   </tbody>
 * </table>
 */
public enum BinaryKind {
    /** Bounded binary column requiring positive {@link DbBinary#length()}. */
    VARBINARY,
    /** Standard small BLOB tier (minimum capacity 65,535 bytes). */
    SMALL_BLOB,
    /** Medium BLOB tier (minimum capacity 16,777,215 bytes). */
    MEDIUM_BLOB,
    /** Large unbounded BLOB tier. */
    LARGE_BLOB
}
