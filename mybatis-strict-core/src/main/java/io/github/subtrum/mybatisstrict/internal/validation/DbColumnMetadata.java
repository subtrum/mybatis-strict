package io.github.subtrum.mybatisstrict.internal.validation;

import java.sql.DatabaseMetaData;

/** Immutable JDBC column metadata snapshot read from {@link DatabaseMetaData}. */
final class DbColumnMetadata {
    private final int dataType;
    private final String typeName;
    private final int columnSize;
    private final Integer decimalDigits;
    private final int nullable;
    private final String columnDef;
    private final boolean autoIncrement;
    private final boolean generated;

    DbColumnMetadata(
            int dataType,
            String typeName,
            int columnSize,
            Integer decimalDigits,
            int nullable,
            String columnDef,
            boolean autoIncrement,
            boolean generated) {
        this.dataType = dataType;
        this.typeName = typeName;
        this.columnSize = columnSize;
        this.decimalDigits = decimalDigits;
        this.nullable = nullable;
        this.columnDef = columnDef;
        this.autoIncrement = autoIncrement;
        this.generated = generated;
    }

    int getDataType() {
        return dataType;
    }

    String getTypeName() {
        return typeName;
    }

    int getColumnSize() {
        return columnSize;
    }

    Integer getDecimalDigits() {
        return decimalDigits;
    }

    int getNullable() {
        return nullable;
    }

    String getColumnDef() {
        return columnDef;
    }

    boolean hasDefault() {
        return columnDef != null;
    }

    boolean isAutoIncrement() {
        return autoIncrement;
    }

    boolean isDbGeneratableOrNullable() {
        return hasDefault() || autoIncrement || generated || nullable == DatabaseMetaData.columnNullable;
    }
}
