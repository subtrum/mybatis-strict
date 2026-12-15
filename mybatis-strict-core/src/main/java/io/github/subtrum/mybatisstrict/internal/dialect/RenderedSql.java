package io.github.subtrum.mybatisstrict.internal.dialect;

import io.github.subtrum.mybatisstrict.internal.error.StrictErrorCode;
import java.util.List;
import java.util.Objects;

/** Immutable rendered SQL snippet paired with ordered parameter bindings. */
public final class RenderedSql {
    private final String sql;
    private final List<Parameter> parameters;

    public RenderedSql(String sql, List<Parameter> parameters) {
        if (sql == null) {
            throw StrictErrorCode.MS_B_0013.illegalArgument("sql must not be null");
        }
        this.sql = sql;
        this.parameters = List.copyOf(parameters);
    }

    public String getSql() {
        return sql;
    }

    public List<Parameter> getParameters() {
        return parameters;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (other == null || getClass() != other.getClass()) {
            return false;
        }
        RenderedSql that = (RenderedSql) other;
        return Objects.equals(sql, that.getSql()) && Objects.equals(parameters, that.getParameters());
    }

    @Override
    public int hashCode() {
        return Objects.hash(sql, parameters);
    }

    @Override
    public String toString() {
        return "RenderedSql[sql=" + sql + ", parameters=" + parameters + "]";
    }

    /** Immutable parameter value paired with its MyBatis binding Java type. */
    public static final class Parameter {
        private final Object value;
        private final Class<?> javaType;

        public Parameter(Object value, Class<?> javaType) {
            if (javaType == null) {
                throw StrictErrorCode.MS_B_0013.illegalArgument("javaType must not be null");
            }
            this.value = value;
            this.javaType = javaType;
        }

        public Object getValue() {
            return value;
        }

        public Class<?> getJavaType() {
            return javaType;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (other == null || getClass() != other.getClass()) {
                return false;
            }
            Parameter that = (Parameter) other;
            return Objects.equals(value, that.getValue()) && Objects.equals(javaType, that.getJavaType());
        }

        @Override
        public int hashCode() {
            return Objects.hash(value, javaType);
        }

        @Override
        public String toString() {
            return "Parameter[value=" + value + ", javaType=" + javaType + "]";
        }
    }
}
