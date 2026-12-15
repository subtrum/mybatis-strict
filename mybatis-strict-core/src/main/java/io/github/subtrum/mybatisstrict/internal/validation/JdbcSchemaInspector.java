package io.github.subtrum.mybatisstrict.internal.validation;

import io.github.subtrum.mybatisstrict.internal.dialect.Dialect;
import io.github.subtrum.mybatisstrict.internal.error.StrictErrorCode;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Reads table column metadata from JDBC {@link DatabaseMetaData} with batch schema prefetch and fallback handling. */
final class JdbcSchemaInspector {
    private JdbcSchemaInspector() {}

    static List<String> resolveSearchSchemas(Connection connection, Dialect dialect, String currentSchema) {
        return dialect.resolveSearchSchemas(connection, currentSchema);
    }

    static Map<String, DbTableMetadata> prefetchCurrentSchema(
            DatabaseMetaData metaData, Dialect dialect, String catalog, String currentSchema) {
        if (!dialect.usesCatalogAsSchema() && (currentSchema == null || currentSchema.isBlank())) {
            return Map.of();
        }
        boolean caseSensitive = dialect.isIdentifierCaseSensitive();
        try {
            String escape = metaData.getSearchStringEscape();
            String schemaPattern = escapePattern(currentSchema, escape);
            Map<String, DbTableMetadata> tables = new HashMap<>();
            try (ResultSet rs = metaData.getColumns(catalog, schemaPattern, "%", "%")) {
                while (rs.next()) {
                    String actualTable = rs.getString("TABLE_NAME");
                    if (actualTable == null || actualTable.isBlank()) {
                        continue;
                    }
                    String tableKey = normalizeKey(actualTable, caseSensitive);
                    DbTableMetadata table = tables.get(tableKey);
                    if (table == null) {
                        table = new DbTableMetadata(
                                rs.getString("TABLE_CAT"), rs.getString("TABLE_SCHEM"), actualTable, new HashMap<>());
                        tables.put(tableKey, table);
                    }
                    putColumn(rs, table.getColumns(), caseSensitive);
                }
            }
            return tables;
        } catch (SQLException ignored) {
            // Fall back to per-table inspection if the driver rejects wildcard table metadata.
            return Map.of();
        }
    }

    static DbTableMetadata readTableMetadata(
            DatabaseMetaData metaData,
            Dialect dialect,
            String catalog,
            List<String> searchSchemas,
            String rawTable,
            Map<String, DbTableMetadata> prefetched) {
        boolean caseSensitive = dialect.isIdentifierCaseSensitive();
        try {
            int dot = rawTable.indexOf('.');
            if (dot <= 0) {
                DbTableMetadata cached = prefetched.get(normalizeKey(rawTable, caseSensitive));
                if (cached != null && !cached.getColumns().isEmpty()) {
                    return cached;
                }
            }
            return loadTable(metaData, dialect, catalog, searchSchemas, rawTable, caseSensitive);
        } catch (SQLException e) {
            throw StrictErrorCode.MS_S_0001.illegalState("Cannot read metadata for table " + rawTable, e);
        }
    }

    static boolean hasUniqueKeyCovering(
            Connection connection,
            DatabaseMetaData metaData,
            Dialect dialect,
            DbTableMetadata table,
            Set<String> expectedKeyColumns) {
        try {
            return dialect.hasUniqueKeyCovering(
                    connection,
                    metaData,
                    table.getCatalog(),
                    table.getSchema(),
                    table.getTableName(),
                    expectedKeyColumns);
        } catch (SQLException e) {
            throw StrictErrorCode.MS_S_0001.illegalState(
                    "Cannot inspect primary/unique keys for table " + table.getTableName(), e);
        }
    }

    private static DbTableMetadata loadTable(
            DatabaseMetaData metaData,
            Dialect dialect,
            String catalog,
            List<String> searchSchemas,
            String rawTable,
            boolean caseSensitive)
            throws SQLException {
        String escape = metaData.getSearchStringEscape();
        String explicitSchema = null;
        String tableName = rawTable;
        int dot = rawTable.indexOf('.');
        if (dot > 0) {
            explicitSchema = rawTable.substring(0, dot);
            tableName = rawTable.substring(dot + 1);
        }
        if (explicitSchema != null) {
            if (dialect.usesCatalogAsSchema()) {
                return queryTable(metaData, explicitSchema, null, tableName, escape, caseSensitive);
            }
            return queryTable(metaData, catalog, explicitSchema, tableName, escape, caseSensitive);
        }
        if (dialect.usesCatalogAsSchema()) {
            return queryTable(metaData, catalog, null, tableName, escape, caseSensitive);
        }
        if (searchSchemas.isEmpty()) {
            return null;
        }
        for (String schema : searchSchemas) {
            DbTableMetadata table = queryTable(metaData, catalog, schema, tableName, escape, caseSensitive);
            if (table != null && !table.getColumns().isEmpty()) {
                return table;
            }
        }
        return null;
    }

    private static DbTableMetadata queryTable(
            DatabaseMetaData metaData,
            String catalog,
            String schema,
            String tableName,
            String escape,
            boolean caseSensitive)
            throws SQLException {
        DbTableMetadata table = readTable(metaData, catalog, schema, tableName, escape, caseSensitive);
        if ((table != null && !table.getColumns().isEmpty()) || caseSensitive) {
            return table;
        }
        String lower = tableName.toLowerCase(Locale.ROOT);
        if (!lower.equals(tableName)) {
            table = readTable(metaData, catalog, schema, lower, escape, false);
            if (table != null && !table.getColumns().isEmpty()) {
                return table;
            }
        }
        String upper = tableName.toUpperCase(Locale.ROOT);
        if (!upper.equals(tableName)) {
            table = readTable(metaData, catalog, schema, upper, escape, false);
        }
        return table;
    }

    private static DbTableMetadata readTable(
            DatabaseMetaData metaData,
            String catalog,
            String schema,
            String tableName,
            String escape,
            boolean caseSensitive)
            throws SQLException {
        String schemaPattern = escapePattern(schema, escape);
        String tablePattern = escapePattern(tableName, escape);
        Map<String, DbColumnMetadata> result = new HashMap<>();
        String matchedCatalog = catalog;
        String matchedSchema = null;
        String matchedTable = null;
        try (ResultSet rs = metaData.getColumns(catalog, schemaPattern, tablePattern, "%")) {
            while (rs.next()) {
                String actualTable = rs.getString("TABLE_NAME");
                if (!matchesTableName(actualTable, tableName, caseSensitive)) {
                    continue;
                }
                String actualSchema = rs.getString("TABLE_SCHEM");
                if (matchedTable == null) {
                    matchedCatalog = rs.getString("TABLE_CAT");
                    matchedSchema = actualSchema;
                    matchedTable = actualTable;
                } else if (actualSchema != null && !actualSchema.equalsIgnoreCase(matchedSchema)) {
                    continue;
                }
                putColumn(rs, result, caseSensitive);
            }
        }
        if (matchedTable == null) {
            return null;
        }
        return new DbTableMetadata(matchedCatalog, matchedSchema, matchedTable, result);
    }

    static final class DbTableMetadata {
        private final String catalog;
        private final String schema;
        private final String tableName;
        private final Map<String, DbColumnMetadata> columns;

        DbTableMetadata(String catalog, String schema, String tableName, Map<String, DbColumnMetadata> columns) {
            this.catalog = catalog;
            this.schema = schema;
            this.tableName = tableName;
            this.columns = columns;
        }

        String getCatalog() {
            return catalog;
        }

        String getSchema() {
            return schema;
        }

        String getTableName() {
            return tableName;
        }

        Map<String, DbColumnMetadata> getColumns() {
            return columns;
        }
    }

    private static boolean matchesTableName(String actualTable, String expectedTable, boolean caseSensitive) {
        if (actualTable == null) {
            return false;
        }
        if (caseSensitive) {
            return actualTable.equals(expectedTable);
        }
        return actualTable.equalsIgnoreCase(expectedTable);
    }

    private static void putColumn(ResultSet rs, Map<String, DbColumnMetadata> result, boolean caseSensitive)
            throws SQLException {
        String name = rs.getString("COLUMN_NAME");
        int dataType = rs.getInt("DATA_TYPE");
        String typeName = rs.getString("TYPE_NAME");
        if (typeName == null) {
            typeName = "";
        }
        int columnSize = rs.getInt("COLUMN_SIZE");
        int rawDecimalDigits = rs.getInt("DECIMAL_DIGITS");
        Integer decimalDigits;
        if (rs.wasNull()) {
            decimalDigits = null;
        } else {
            decimalDigits = rawDecimalDigits;
        }
        int nullable = rs.getInt("NULLABLE");
        String columnDef = rs.getString("COLUMN_DEF");
        boolean autoIncrement = "YES".equalsIgnoreCase(safeString(rs, "IS_AUTOINCREMENT"));
        boolean generated = "YES".equalsIgnoreCase(safeString(rs, "IS_GENERATEDCOLUMN"));
        result.putIfAbsent(
                normalizeKey(name, caseSensitive),
                new DbColumnMetadata(
                        dataType, typeName, columnSize, decimalDigits, nullable, columnDef, autoIncrement, generated));
    }

    private static String normalizeKey(String name, boolean caseSensitive) {
        if (caseSensitive) {
            return name;
        }
        return name.toLowerCase(Locale.ROOT);
    }

    private static String escapePattern(String value, String escape) {
        if (value == null || escape == null || escape.isEmpty()) {
            return value;
        }
        return value.replace(escape, escape + escape).replace("%", escape + "%").replace("_", escape + "_");
    }

    private static String safeString(ResultSet rs, String column) {
        try {
            return rs.getString(column);
        } catch (SQLException ignored) {
            return null;
        }
    }
}
