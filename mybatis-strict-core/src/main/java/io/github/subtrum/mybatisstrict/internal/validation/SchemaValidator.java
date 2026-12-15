package io.github.subtrum.mybatisstrict.internal.validation;

import io.github.subtrum.mybatisstrict.internal.dialect.Dialect;
import io.github.subtrum.mybatisstrict.internal.error.StrictErrorCode;
import io.github.subtrum.mybatisstrict.internal.metadata.EntityMetadata;
import io.github.subtrum.mybatisstrict.internal.metadata.FieldMetadata;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.apache.ibatis.logging.Log;
import org.apache.ibatis.logging.LogFactory;
import org.apache.ibatis.session.Configuration;

/**
 * Validates forward-compatible (COMPATIBLE) database schema contracts for registered and scanned
 * {@code @DbTable} entities against JDBC {@link DatabaseMetaData}, delegating database-specific
 * rules to the active built-in {@link Dialect}.
 */
public final class SchemaValidator {
    private static final Log LOG = LogFactory.getLog(SchemaValidator.class);

    private SchemaValidator() {}

    public static void validate(
            Configuration configuration, Dialect dialect, Collection<EntityMetadata> entities, StartupErrors errors) {
        if (entities.isEmpty()) {
            return;
        }
        List<EntityMetadata> ordered = new ArrayList<>(entities);
        ordered.sort(Comparator.comparing(meta -> meta.getType().getName()));
        try (Connection connection =
                configuration.getEnvironment().getDataSource().getConnection()) {
            DatabaseMetaData metaData = connection.getMetaData();
            String catalog = connection.getCatalog();
            String currentSchema = connection.getSchema();
            List<String> searchSchemas = JdbcSchemaInspector.resolveSearchSchemas(connection, dialect, currentSchema);
            Map<String, JdbcSchemaInspector.DbTableMetadata> prefetched =
                    JdbcSchemaInspector.prefetchCurrentSchema(metaData, dialect, catalog, currentSchema);
            for (EntityMetadata entity : ordered) {
                String context =
                        "Schema " + entity.getTable() + " (" + entity.getType().getName() + ")";
                errors.check(
                        context,
                        () -> validateEntity(
                                connection, metaData, dialect, catalog, searchSchemas, prefetched, entity, errors));
            }
        } catch (SQLException e) {
            throw StrictErrorCode.MS_S_0001.illegalState("Cannot inspect database schema metadata", e);
        }
    }

    private static void validateEntity(
            Connection connection,
            DatabaseMetaData metaData,
            Dialect dialect,
            String catalog,
            List<String> searchSchemas,
            Map<String, JdbcSchemaInspector.DbTableMetadata> prefetched,
            EntityMetadata entity,
            StartupErrors errors) {
        JdbcSchemaInspector.DbTableMetadata table = JdbcSchemaInspector.readTableMetadata(
                metaData, dialect, catalog, searchSchemas, entity.getTable(), prefetched);
        if (table == null || table.getColumns().isEmpty()) {
            throw StrictErrorCode.MS_S_0002.illegalArgument(String.format(
                    "Table not found in database: %s (entity %s)",
                    entity.getTable(), entity.getType().getName()));
        }
        Map<String, DbColumnMetadata> columns = table.getColumns();
        Set<String> mappedColumns = new HashSet<>();
        boolean caseSensitive = dialect.isIdentifierCaseSensitive();
        for (FieldMetadata field : entity.getFields()) {
            String key = normalizeColumnKey(field.getColumn(), caseSensitive);
            mappedColumns.add(key);
            String location = entity.getType().getName() + "." + field.getProperty();
            String qualifiedColumn = entity.getTable() + "." + field.getColumn();
            DbColumnMetadata db = columns.get(key);
            errors.check(
                    "Column " + qualifiedColumn + " (" + location + ")",
                    () -> ColumnSchemaChecker.checkField(dialect, field, qualifiedColumn, db, LOG));
        }
        checkUnmappedColumns(entity, columns, mappedColumns, errors);
        checkUniqueKey(connection, metaData, dialect, table, entity, caseSensitive, errors);
    }

    private static void checkUniqueKey(
            Connection connection,
            DatabaseMetaData metaData,
            Dialect dialect,
            JdbcSchemaInspector.DbTableMetadata table,
            EntityMetadata entity,
            boolean caseSensitive,
            StartupErrors errors) {
        Set<String> expectedKeyColumns = new HashSet<>();
        String idColumn = entity.getId().getColumn();
        expectedKeyColumns.add(normalizeColumnKey(idColumn, caseSensitive));
        FieldMetadata partition = entity.getPartition();
        if (partition != null) {
            expectedKeyColumns.add(normalizeColumnKey(partition.getColumn(), caseSensitive));
        }
        if (JdbcSchemaInspector.hasUniqueKeyCovering(connection, metaData, dialect, table, expectedKeyColumns)) {
            return;
        }
        if (partition != null) {
            errors.fail(
                    "Key uniqueness " + entity.getTable(),
                    StrictErrorCode.MS_S_0005.illegalArgument(String.format(
                            "Table %s must have a PRIMARY KEY or UNIQUE index on (%s) or (%s, %s) (entity %s)",
                            entity.getTable(),
                            idColumn,
                            partition.getColumn(),
                            idColumn,
                            entity.getType().getName())));
            return;
        }
        errors.fail(
                "Key uniqueness " + entity.getTable(),
                StrictErrorCode.MS_S_0005.illegalArgument(String.format(
                        "Table %s must have a PRIMARY KEY or UNIQUE index on (%s) (entity %s)",
                        entity.getTable(), idColumn, entity.getType().getName())));
    }

    private static void checkUnmappedColumns(
            EntityMetadata entity,
            Map<String, DbColumnMetadata> dbColumns,
            Set<String> mappedColumns,
            StartupErrors errors) {
        List<String> unmapped = new ArrayList<>();
        for (var entry : dbColumns.entrySet()) {
            String dbColumn = entry.getKey();
            if (mappedColumns.contains(dbColumn)) {
                continue;
            }
            DbColumnMetadata db = entry.getValue();
            if (!db.isDbGeneratableOrNullable()) {
                errors.fail(
                        "Unmapped column " + entity.getTable() + "." + dbColumn,
                        StrictErrorCode.MS_S_0004.illegalArgument(String.format(
                                "Unmapped DB column %s.%s is NOT NULL without database DEFAULT or generated expression (entity %s)",
                                entity.getTable(), dbColumn, entity.getType().getName())));
                continue;
            }
            unmapped.add(dbColumn);
        }
        if (unmapped.isEmpty()) {
            return;
        }
        unmapped.sort(Comparator.naturalOrder());
        LOG.warn(StrictErrorCode.MS_S_9001.format(String.format(
                "Schema drift on %s (%s): unmapped DB columns %s",
                entity.getTable(), entity.getType().getName(), unmapped)));
    }

    private static String normalizeColumnKey(String column, boolean caseSensitive) {
        if (caseSensitive) {
            return column;
        }
        return column.toLowerCase(Locale.ROOT);
    }
}
