package io.github.subtrum.mybatisstrict.annotation;

/**
 * Cross-database logical text capacity tier for {@link DbText}.
 *
 * <table>
 *   <caption>Physical SQL type mapping across built-in databases</caption>
 *   <thead>
 *     <tr><th>Tier</th><th>MySQL</th><th>PostgreSQL</th><th>H2</th></tr>
 *   </thead>
 *   <tbody>
 *     <tr><td>{@link #TINY}</td><td>{@code TINYTEXT} (255 B)</td><td>{@code TEXT}</td><td>{@code CLOB} / {@code VARCHAR} (&gt;= 255)</td></tr>
 *     <tr><td>{@link #SMALL}</td><td>{@code TEXT} (64 KiB)</td><td>{@code TEXT}</td><td>{@code CLOB} (&gt;= 65,535)</td></tr>
 *     <tr><td>{@link #MEDIUM}</td><td>{@code MEDIUMTEXT} (16 MiB)</td><td>{@code TEXT}</td><td>{@code CLOB} (&gt;= 16,777,215)</td></tr>
 *     <tr><td>{@link #LARGE}</td><td>{@code LONGTEXT} (4 GiB)</td><td>{@code TEXT}</td><td>{@code CLOB} (unbounded)</td></tr>
 *   </tbody>
 * </table>
 */
public enum TextSize {
    /** Tiny text tier (minimum capacity 255). */
    TINY,
    /** Standard small text tier (minimum capacity 65,535). */
    SMALL,
    /** Medium text tier (minimum capacity 16,777,215). */
    MEDIUM,
    /** Large unbounded text tier. */
    LARGE
}
