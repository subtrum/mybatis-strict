package io.github.subtrum.mybatisstrict.internal.validation;

import io.github.subtrum.mybatisstrict.exception.StrictPersistenceException;
import io.github.subtrum.mybatisstrict.internal.error.StrictErrorCode;
import io.github.subtrum.mybatisstrict.internal.metadata.EntityMetadata;
import io.github.subtrum.mybatisstrict.internal.metadata.FieldMetadata;
import io.github.subtrum.mybatisstrict.internal.query.RowMapping;
import io.github.subtrum.mybatisstrict.internal.validation.ReadResultRuleCompiler.Rule;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.apache.ibatis.reflection.MetaObject;
import org.apache.ibatis.session.Configuration;

/** Checks annotated entity properties after a generated query maps its JDBC result. */
public final class ReadResultValidator {
    private final Configuration configuration;
    private final Map<Class<?>, List<Rule>> byEntity = new ConcurrentHashMap<>();

    public ReadResultValidator(Configuration configuration) {
        this.configuration = configuration;
    }

    public static void validateSupportedAnnotations(EntityMetadata entity) {
        ReadResultRuleCompiler.validateSupportedAnnotations(entity);
    }

    public void validate(String mapper, EntityMetadata entity, RowMapping<?, ?> rowMapping, List<?> rows) {
        if (rows.isEmpty()) {
            return;
        }
        RowMapping.Mode mode = resolveMode(rowMapping);
        List<Rule> rules = selectRules(entity, rowMapping, mode);
        if (rules.isEmpty()) {
            return;
        }
        // Part results are still maps here. Row results have the same property names as the entity.
        for (Object row : rows) {
            validateRow(mapper, entity, mode, rules, row);
        }
    }

    private RowMapping.Mode resolveMode(RowMapping<?, ?> rowMapping) {
        if (rowMapping == null) {
            return RowMapping.Mode.ENTITY;
        }
        return rowMapping.getMode();
    }

    private List<Rule> selectRules(EntityMetadata entity, RowMapping<?, ?> rowMapping, RowMapping.Mode mode) {
        List<Rule> all = byEntity.computeIfAbsent(entity.getType(), type -> ReadResultRuleCompiler.compile(entity));
        if (mode == RowMapping.Mode.ENTITY || all.isEmpty()) {
            return all;
        }
        Set<String> selected = new HashSet<>(rowMapping.getProperties());
        List<Rule> filtered = new ArrayList<>();
        for (Rule rule : all) {
            if (selected.contains(rule.field().getProperty())) {
                filtered.add(rule);
            }
        }
        return filtered;
    }

    private void validateRow(String mapper, EntityMetadata entity, RowMapping.Mode mode, List<Rule> rules, Object row) {
        MetaObject rowObject = null;
        if (mode == RowMapping.Mode.ROW) {
            rowObject = configuration.newMetaObject(row);
        }
        for (Rule rule : rules) {
            FieldMetadata field = rule.field();
            Object value = read(row, field, mode, rowObject);
            if (rule.isValid(value)) {
                continue;
            }
            String detail = String.format(
                    "%s: query result violates @%s on %s.%s",
                    mapper, rule.name(), entity.getType().getName(), field.getProperty());
            throw new StrictPersistenceException(
                    StrictErrorCode.MS_R_0006.getCode(), StrictErrorCode.MS_R_0006.format(detail));
        }
    }

    private static Object read(Object row, FieldMetadata field, RowMapping.Mode mode, MetaObject rowObject) {
        if (mode == RowMapping.Mode.PART) {
            return ((Map<?, ?>) row).get(field.getProperty());
        }
        if (mode == RowMapping.Mode.ROW) {
            return rowObject.getValue(field.getProperty());
        }
        return field.read(row);
    }
}
