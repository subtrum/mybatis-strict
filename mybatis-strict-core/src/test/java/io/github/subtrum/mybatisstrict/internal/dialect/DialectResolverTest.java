package io.github.subtrum.mybatisstrict.internal.dialect;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;
import org.junit.jupiter.api.Test;

class DialectResolverTest {
    @Test
    void detectsBuiltInDialectsRegardlessOfContextClassLoader() throws SQLException {
        Thread thread = Thread.currentThread();
        ClassLoader original = thread.getContextClassLoader();
        try {
            thread.setContextClassLoader(ClassLoader.getPlatformClassLoader());
            Dialect mysql = DialectResolver.detect(connection("MySQL"));
            Dialect postgres = DialectResolver.detect(connection("PostgreSQL"));
            Dialect h2 = DialectResolver.detect(connection("H2"));

            assertInstanceOf(MySqlDialect.class, mysql);
            assertInstanceOf(PostgreSqlDialect.class, postgres);
            assertInstanceOf(H2Dialect.class, h2);

            assertFalse(mysql.isIdentifierCaseSensitive());
            assertTrue(mysql.usesCatalogAsSchema());
            assertTrue(postgres.isIdentifierCaseSensitive());
            assertFalse(postgres.usesCatalogAsSchema());
            assertTrue(h2.isIdentifierCaseSensitive());
            assertFalse(h2.usesCatalogAsSchema());
        } finally {
            thread.setContextClassLoader(original);
        }
    }

    @Test
    void rejectsBlankOrUnsupportedDatabaseProductWithErrorCode() {
        var blank = assertThrows(IllegalArgumentException.class, () -> DialectResolver.detect(connection("  ")));
        assertTrue(blank.getMessage().startsWith("[MS-B-0004] "), blank.getMessage());

        var unsupported =
                assertThrows(IllegalArgumentException.class, () -> DialectResolver.detect(connection("Oracle")));
        assertTrue(unsupported.getMessage().startsWith("[MS-B-0004] "), unsupported.getMessage());
        assertEquals(true, unsupported.getMessage().contains("Oracle"));
    }

    private static Connection connection(String productName) {
        ClassLoader loader = DialectResolverTest.class.getClassLoader();
        DatabaseMetaData metadata = (DatabaseMetaData)
                Proxy.newProxyInstance(loader, new Class<?>[] {DatabaseMetaData.class}, (proxy, method, args) -> {
                    if (method.getName().equals("getDatabaseProductName")) {
                        return productName;
                    }
                    throw new UnsupportedOperationException(method.getName());
                });
        return (Connection) Proxy.newProxyInstance(loader, new Class<?>[] {Connection.class}, (proxy, method, args) -> {
            if (method.getName().equals("getMetaData")) {
                return metadata;
            }
            throw new UnsupportedOperationException(method.getName());
        });
    }
}
