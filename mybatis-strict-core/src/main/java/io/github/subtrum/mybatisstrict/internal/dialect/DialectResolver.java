package io.github.subtrum.mybatisstrict.internal.dialect;

import io.github.subtrum.mybatisstrict.internal.error.StrictErrorCode;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Map;

/** Resolves the built-in {@link Dialect} by exact JDBC database product name. */
public final class DialectResolver {
    private static final Map<String, Dialect> BUILT_IN = Map.of(
            "MySQL", new MySqlDialect(),
            "PostgreSQL", new PostgreSqlDialect(),
            "H2", new H2Dialect());

    private DialectResolver() {}

    public static Dialect detect(Connection connection) throws SQLException {
        String product = connection.getMetaData().getDatabaseProductName();
        if (product == null || product.isBlank()) {
            throw StrictErrorCode.MS_B_0004.illegalArgument("Database product name must not be blank");
        }
        Dialect match = BUILT_IN.get(product);
        if (match == null) {
            throw StrictErrorCode.MS_B_0004.illegalArgument(
                    "Only MySQL, PostgreSQL and H2 have built-in support; unsupported database product: " + product);
        }
        return match;
    }
}
