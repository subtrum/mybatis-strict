package io.github.subtrum.mybatisstrict.internal.metadata;

import io.github.subtrum.mybatisstrict.annotation.BinaryKind;
import io.github.subtrum.mybatisstrict.annotation.FloatSize;
import io.github.subtrum.mybatisstrict.annotation.IdStrategy;
import io.github.subtrum.mybatisstrict.annotation.IntSize;
import io.github.subtrum.mybatisstrict.annotation.StringKind;
import io.github.subtrum.mybatisstrict.annotation.TextSize;

/** Immutable column contract resolved from {@code @DbId} or one {@code @Db*} column annotation. */
final class ColumnSpec {
    private final FieldMetadata.ColumnKind kind;
    private final String columnOverride;
    private final int length;
    private final int precision;
    private final int scale;
    private final StringKind stringKind;
    private final TextSize textSize;
    private final IntSize intSize;
    private final FloatSize floatSize;
    private final BinaryKind binaryKind;
    private final boolean nullable;
    private final boolean dbDefault;
    private final boolean readOnly;
    private final IdStrategy strategy;

    private ColumnSpec(Builder builder) {
        this.kind = builder.kind;
        this.columnOverride = builder.columnOverride;
        this.length = builder.length;
        this.precision = builder.precision;
        this.scale = builder.scale;
        this.stringKind = builder.stringKind;
        this.textSize = builder.textSize;
        this.intSize = builder.intSize;
        this.floatSize = builder.floatSize;
        this.binaryKind = builder.binaryKind;
        this.nullable = builder.nullable;
        this.dbDefault = builder.dbDefault;
        this.readOnly = builder.readOnly;
        this.strategy = builder.strategy;
    }

    static ColumnSpec ofId(String columnOverride, IdStrategy strategy) {
        return builder(FieldMetadata.ColumnKind.ID, columnOverride, false, false, false)
                .intSize(IntSize.BIG)
                .strategy(strategy)
                .build();
    }

    static Builder builder(
            FieldMetadata.ColumnKind kind,
            String columnOverride,
            boolean nullable,
            boolean dbDefault,
            boolean readOnly) {
        return new Builder(kind, columnOverride, nullable, dbDefault, readOnly);
    }

    FieldMetadata.ColumnKind getKind() {
        return kind;
    }

    String getColumnOverride() {
        return columnOverride;
    }

    int getLength() {
        return length;
    }

    int getPrecision() {
        return precision;
    }

    int getScale() {
        return scale;
    }

    StringKind getStringKind() {
        return stringKind;
    }

    TextSize getTextSize() {
        return textSize;
    }

    IntSize getIntSize() {
        return intSize;
    }

    FloatSize getFloatSize() {
        return floatSize;
    }

    BinaryKind getBinaryKind() {
        return binaryKind;
    }

    boolean isNullable() {
        return nullable;
    }

    boolean isDbDefault() {
        return dbDefault;
    }

    boolean isReadOnly() {
        return readOnly;
    }

    IdStrategy getStrategy() {
        return strategy;
    }

    static final class Builder {
        private final FieldMetadata.ColumnKind kind;
        private final String columnOverride;
        private final boolean nullable;
        private final boolean dbDefault;
        private final boolean readOnly;
        private int length = -1;
        private int precision = -1;
        private int scale = -1;
        private StringKind stringKind;
        private TextSize textSize;
        private IntSize intSize;
        private FloatSize floatSize;
        private BinaryKind binaryKind;
        private IdStrategy strategy;

        private Builder(
                FieldMetadata.ColumnKind kind,
                String columnOverride,
                boolean nullable,
                boolean dbDefault,
                boolean readOnly) {
            this.kind = kind;
            this.columnOverride = columnOverride;
            this.nullable = nullable;
            this.dbDefault = dbDefault;
            this.readOnly = readOnly;
        }

        Builder length(int value) {
            this.length = value;
            return this;
        }

        Builder precisionAndScale(int precisionValue, int scaleValue) {
            this.precision = precisionValue;
            this.scale = scaleValue;
            return this;
        }

        Builder scale(int value) {
            this.scale = value;
            return this;
        }

        Builder stringKind(StringKind value) {
            this.stringKind = value;
            return this;
        }

        Builder textSize(TextSize value) {
            this.textSize = value;
            return this;
        }

        Builder intSize(IntSize value) {
            this.intSize = value;
            return this;
        }

        Builder floatSize(FloatSize value) {
            this.floatSize = value;
            return this;
        }

        Builder binaryKind(BinaryKind value) {
            this.binaryKind = value;
            return this;
        }

        Builder strategy(IdStrategy value) {
            this.strategy = value;
            return this;
        }

        ColumnSpec build() {
            return new ColumnSpec(this);
        }
    }
}
