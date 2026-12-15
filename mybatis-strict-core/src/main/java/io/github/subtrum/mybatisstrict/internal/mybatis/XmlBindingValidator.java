package io.github.subtrum.mybatisstrict.internal.mybatis;

import io.github.subtrum.mybatisstrict.internal.error.StrictErrorCode;
import io.github.subtrum.mybatisstrict.internal.metadata.FieldMetadata;
import io.github.subtrum.mybatisstrict.internal.validation.StartupErrors;
import io.github.subtrum.mybatisstrict.page.Page;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Set;
import org.apache.ibatis.binding.BindingException;
import org.apache.ibatis.binding.MapperMethod;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.ResultMap;
import org.apache.ibatis.mapping.SqlCommandType;
import org.apache.ibatis.mapping.StatementType;
import org.apache.ibatis.session.Configuration;

/** Validates XML statement bindings and automatic paging ResultMaps during final validation. */
final class XmlBindingValidator {
    private final StrictContext context;
    private final Configuration configuration;

    XmlBindingValidator(StrictContext context) {
        this.context = context;
        this.configuration = context.getConfiguration();
    }

    void validate(Set<Class<?>> registeredMappers, StartupErrors errors) {
        // Resolve deferred XML references before checking individual method bindings.
        if (!errors.check("MyBatis XML references", () -> configuration.getMappedStatementNames())) {
            return;
        }
        var mappers = new ArrayList<>(registeredMappers);
        mappers.sort(Comparator.comparing(Class::getName));
        for (Class<?> mapper : mappers) {
            for (Method method : mapper.getMethods()) {
                if (MapperContractRegistrar.isFrameworkMethod(method)
                        || MapperContractRegistrar.isGeneratedMethod(method)) {
                    continue;
                }
                String location = "Mapper " + mapper.getName() + "." + method.getName();
                errors.check(location, () -> validateBinding(mapper, method));
            }
        }
    }

    private void validateBinding(Class<?> mapper, Method method) {
        MapperMethod.SqlCommand command;
        try {
            command = new MapperMethod.SqlCommand(configuration, mapper, method);
        } catch (BindingException e) {
            throw StrictErrorCode.MS_B_0012.illegalArgument(
                    String.format(
                            "Missing XML statement for mapper method %s.%s: %s",
                            mapper.getName(), method.getName(), e.getMessage()),
                    e);
        }
        if (command.getName() == null) {
            throw StrictErrorCode.MS_B_0012.illegalArgument(
                    "XML statement for " + mapper.getName() + "." + method.getName() + " must not be null");
        }
        MappedStatement statement = configuration.getMappedStatement(command.getName());
        if (method.getReturnType() == Page.class) {
            validatePageBinding(mapper, method, statement);
        }
        context.recordXmlMethod(statement.getId(), method);
    }

    private void validatePageBinding(Class<?> mapper, Method method, MappedStatement statement) {
        if (statement.getSqlCommandType() != SqlCommandType.SELECT || statement.isDirtySelect()) {
            throw StrictErrorCode.MS_B_0012.illegalArgument(
                    "Automatic paging requires a non-mutating SELECT: " + statement.getId());
        }
        if (statement.getStatementType() != StatementType.PREPARED) {
            throw StrictErrorCode.MS_B_0012.illegalArgument(
                    "Automatic paging requires statementType=PREPARED: " + statement.getId());
        }
        Class<?> result = context.getDeclaredPageType(mapper, method);
        var maps = statement.getResultMaps();
        // The interceptor replaces an inferred Page map with an element map.
        if (!maps.isEmpty() && maps.get(0).getType() != Page.class) {
            Set<String> visited = new HashSet<>();
            for (ResultMap map : maps) {
                validatePageResultMap(statement.getId(), result, map, visited);
            }
        }
        context.bindStatementPageType(statement.getId(), result);
    }

    private void validatePageResultMap(String statementId, Class<?> result, ResultMap map, Set<String> visited) {
        if (!visited.add(map.getId())) {
            return;
        }
        Class<?> mappedType = FieldMetadata.box(map.getType());
        if (!result.isAssignableFrom(mappedType)) {
            throw StrictErrorCode.MS_B_0012.illegalArgument(String.format(
                    "XML result type %s is incompatible with Page<%s>: %s (resultMap %s)",
                    mappedType.getName(), result.getName(), statementId, map.getId()));
        }
        var discriminator = map.getDiscriminator();
        if (discriminator == null) {
            return;
        }
        for (String branch : discriminator.getDiscriminatorMap().values()) {
            if (!configuration.hasResultMap(branch)) {
                throw StrictErrorCode.MS_B_0012.illegalArgument(
                        String.format("Unknown discriminator resultMap %s: %s", branch, statementId));
            }
            validatePageResultMap(statementId, result, configuration.getResultMap(branch), visited);
        }
    }
}
