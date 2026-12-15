package io.github.subtrum.mybatisstrict.internal.dialect;

import io.github.subtrum.mybatisstrict.annotation.BinaryKind;
import io.github.subtrum.mybatisstrict.annotation.TextSize;
import java.sql.Types;
import java.util.Locale;

public final class MySqlDialect extends AbstractDialect {
    @Override
    public String getDatabaseProductName() {
        return "MySQL";
    }

    @Override
    public String quote(String identifier) {
        return "`" + identifier.replace("`", "``") + "`";
    }

    @Override
    public boolean usesCatalogAsSchema() {
        return true;
    }

    @Override
    public boolean isIdentifierCaseSensitive() {
        return false;
    }

    @Override
    public boolean isBooleanType(int jdbcType, String typeName) {
        return super.isBooleanType(jdbcType, typeName) || jdbcType == Types.TINYINT;
    }

    @Override
    public TextSize resolveTextSize(int jdbcType, String typeName, int columnSize) {
        if (typeName != null) {
            String lower = typeName.toLowerCase(Locale.ROOT);
            if (lower.equals("tinytext")) {
                return TextSize.TINY;
            }
            if (lower.equals("text")) {
                return TextSize.SMALL;
            }
            if (lower.equals("mediumtext")) {
                return TextSize.MEDIUM;
            }
            if (lower.equals("longtext")) {
                return TextSize.LARGE;
            }
        }
        return super.resolveTextSize(jdbcType, typeName, columnSize);
    }

    @Override
    public BinaryKind resolveBlobKind(int jdbcType, String typeName, int columnSize) {
        if (typeName != null) {
            String lower = typeName.toLowerCase(Locale.ROOT);
            if (lower.equals("tinyblob")) {
                return null;
            }
            if (lower.equals("blob")) {
                return BinaryKind.SMALL_BLOB;
            }
            if (lower.equals("mediumblob")) {
                return BinaryKind.MEDIUM_BLOB;
            }
            if (lower.equals("longblob")) {
                return BinaryKind.LARGE_BLOB;
            }
        }
        return super.resolveBlobKind(jdbcType, typeName, columnSize);
    }

    @Override
    public Integer resolveTimeScale(int jdbcType, int columnSize, Integer decimalDigits) {
        if (decimalDigits != null) {
            return decimalDigits;
        }
        // MySQL Connector/J reports NULL DECIMAL_DIGITS for DATETIME/TIMESTAMP/TIME and encodes fsp in COLUMN_SIZE:
        // TIMESTAMP(0) -> 19, TIMESTAMP(1..6) -> 20 + fsp; TIME(0) -> 8 or 10, TIME(1..6) -> 11 + fsp.
        if (jdbcType == Types.TIMESTAMP || jdbcType == Types.TIMESTAMP_WITH_TIMEZONE) {
            if (columnSize == 19) {
                return 0;
            }
            if (columnSize >= 21 && columnSize <= 26) {
                return columnSize - 20;
            }
        }
        if (jdbcType == Types.TIME || jdbcType == Types.TIME_WITH_TIMEZONE) {
            if (columnSize == 8 || columnSize == 10) {
                return 0;
            }
            if (columnSize >= 12 && columnSize <= 17) {
                return columnSize - 11;
            }
        }
        return null;
    }

    @Override
    public String jsonPlaceholder() {
        return "CAST(? AS JSON)";
    }
}
