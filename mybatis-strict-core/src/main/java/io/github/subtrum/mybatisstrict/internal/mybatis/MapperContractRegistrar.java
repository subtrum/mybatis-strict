package io.github.subtrum.mybatisstrict.internal.mybatis;

import io.github.subtrum.mybatisstrict.annotation.IdStrategy;
import io.github.subtrum.mybatisstrict.internal.error.StrictErrorCode;
import io.github.subtrum.mybatisstrict.internal.metadata.EntityMetadata;
import io.github.subtrum.mybatisstrict.internal.query.RowMapping;
import io.github.subtrum.mybatisstrict.internal.validation.BoundaryValidator;
import io.github.subtrum.mybatisstrict.mapper.EntityMapper;
import io.github.subtrum.mybatisstrict.mapper.IdMapper;
import io.github.subtrum.mybatisstrict.mapper.PartitionMapper;
import io.github.subtrum.mybatisstrict.page.Page;
import io.github.subtrum.mybatisstrict.page.Paging;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Parameter;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.DeleteProvider;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.InsertProvider;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.SelectProvider;
import org.apache.ibatis.annotations.Update;
import org.apache.ibatis.annotations.UpdateProvider;
import org.apache.ibatis.cache.Cache;
import org.apache.ibatis.executor.keygen.Jdbc3KeyGenerator;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.ResultMap;
import org.apache.ibatis.mapping.SqlCommandType;
import org.apache.ibatis.mapping.SqlSource;
import org.apache.ibatis.mapping.StatementType;
import org.apache.ibatis.reflection.ParamNameResolver;
import org.apache.ibatis.reflection.TypeParameterResolver;
import org.apache.ibatis.session.Configuration;

/** Validates Mapper interfaces and registers framework-generated MappedStatements. */
final class MapperContractRegistrar {
    private final StrictContext context;
    private final Configuration configuration;

    MapperContractRegistrar(StrictContext context) {
        this.context = context;
        this.configuration = context.getConfiguration();
    }

    void register(Class<?> mapper) {
        if (!mapper.isInterface()) {
            throw StrictErrorCode.MS_B_0011.illegalArgument("Mapper must be an interface: " + mapper);
        }
        boolean partition = PartitionMapper.class.isAssignableFrom(mapper);
        boolean simple = IdMapper.class.isAssignableFrom(mapper);
        if (EntityMapper.class.isAssignableFrom(mapper) && !simple && !partition) {
            throw StrictErrorCode.MS_B_0011.illegalArgument(
                    "Business Mapper must extend IdMapper or PartitionMapper, not EntityMapper directly: "
                            + mapper.getName());
        }
        validateMethods(mapper);
        if (!simple && !partition) {
            registerXmlMethods(mapper, Set.of());
            return;
        }
        if (simple && partition) {
            throw StrictErrorCode.MS_B_0011.illegalArgument("Cannot combine IdMapper and PartitionMapper: " + mapper);
        }
        Class<?> mapperContract = IdMapper.class;
        if (partition) {
            mapperContract = PartitionMapper.class;
        }
        Method byId = requireSelectById(mapperContract, partition);
        EntityMetadata meta = resolveEntityMetadata(mapper, byId, partition);
        List<Method> frameworkMethods = new ArrayList<>(List.of(EntityMapper.class.getDeclaredMethods()));
        frameworkMethods.addAll(List.of(mapperContract.getDeclaredMethods()));
        Set<String> reserved = new HashSet<>();
        for (Method method : frameworkMethods) {
            reserved.add(method.getName());
        }
        registerXmlMethods(mapper, reserved);
        for (Method method : frameworkMethods) {
            registerFrameworkStatement(mapper.getName(), meta, method);
        }
    }

    private Method requireSelectById(Class<?> mapperContract, boolean partition) {
        try {
            if (partition) {
                return mapperContract.getMethod("selectById", Object.class, Long.class);
            }
            return mapperContract.getMethod("selectById", Long.class);
        } catch (NoSuchMethodException e) {
            throw StrictErrorCode.MS_B_0011.illegalState("Missing selectById contract method", e);
        }
    }

    private EntityMetadata resolveEntityMetadata(Class<?> mapper, Method byId, boolean partition) {
        Type type = TypeParameterResolver.resolveReturnType(byId, mapper);
        if (!(type instanceof Class<?> entityClass) || entityClass == Object.class) {
            throw StrictErrorCode.MS_B_0011.illegalArgument("Concrete entity generic required: " + mapper);
        }
        EntityMetadata meta = context.validateEntity(entityClass);
        if (partition != (meta.getPartition() != null)) {
            String expectedMapper = "IdMapper";
            if (meta.getPartition() != null) {
                expectedMapper = "PartitionMapper";
            }
            throw StrictErrorCode.MS_B_0011.illegalArgument(String.format(
                    "Mapper %s must extend %s for entity %s",
                    mapper.getName(), expectedMapper, meta.getType().getName()));
        }
        if (partition) {
            verifyPartitionKeyGeneric(mapper, byId, meta);
        }
        return meta;
    }

    private static void verifyPartitionKeyGeneric(Class<?> mapper, Method byId, EntityMetadata meta) {
        Type partitionType = TypeParameterResolver.resolveParamTypes(byId, mapper)[0];
        if (!(partitionType instanceof Class<?>) || partitionType == Object.class) {
            throw StrictErrorCode.MS_B_0011.illegalArgument("Concrete partition generic required");
        }
        if (partitionType != meta.getPartition().getType()) {
            throw StrictErrorCode.MS_B_0011.illegalArgument(String.format(
                    "PartitionMapper %s generic must match %s.%s (%s)",
                    mapper.getName(),
                    meta.getType().getName(),
                    meta.getPartition().getProperty(),
                    meta.getPartition().getType().getName()));
        }
    }

    private static void validateMethods(Class<?> mapper) {
        Map<String, Method> names = new HashMap<>();
        for (Method method : mapper.getMethods()) {
            if (isGeneratedMethod(method)) {
                continue;
            }
            if (!Modifier.isAbstract(method.getModifiers())) {
                throw StrictErrorCode.MS_B_0011.illegalArgument("Mapper methods must be abstract contracts: " + method);
            }
            Method previous = names.putIfAbsent(method.getName(), method);
            if (previous != null && !Arrays.equals(previous.getParameterTypes(), method.getParameterTypes())) {
                throw StrictErrorCode.MS_B_0011.illegalArgument("Mapper methods cannot be overloaded: " + method);
            }
        }
    }

    private void registerXmlMethods(Class<?> mapper, Set<String> reserved) {
        for (Method method : mapper.getMethods()) {
            if (isFrameworkMethod(method) || isGeneratedMethod(method)) {
                continue;
            }
            if (reserved.contains(method.getName())) {
                throw StrictErrorCode.MS_B_0011.illegalArgument(
                        "Framework methods cannot be overridden or overloaded: " + method);
            }
            if (hasSqlAnnotation(method)) {
                throw StrictErrorCode.MS_B_0011.illegalArgument(
                        "SQL annotations are not supported; use XML: " + method);
            }
            validateXmlMethod(mapper, method);
        }
        if (!configuration.hasMapper(mapper)) {
            configuration.addMapper(mapper);
        }
    }

    private void validateXmlMethod(Class<?> mapper, Method method) {
        boolean hasPageParam = hasValidPageParam(method);
        validateParameterNames(mapper, method, hasPageParam);
        BoundaryValidator.validateSupportedAnnotations(mapper, method);
        if (method.getReturnType() == Page.class) {
            if (!hasPageParam) {
                throw StrictErrorCode.MS_B_0012.illegalArgument(
                        "Page return type requires @Param(\"_page\") Paging: " + method);
            }
            Class<?> result = resolvePageElementType(mapper, method);
            context.recordDeclaredPageType(mapper, method, result);
        }
        context.recordXmlMethod(mapper.getName() + "." + method.getName(), method);
    }

    private static boolean hasValidPageParam(Method method) {
        boolean found = false;
        for (Parameter parameter : method.getParameters()) {
            Param param = parameter.getAnnotation(Param.class);
            if (param == null || !param.value().equals("_page")) {
                continue;
            }
            if (parameter.getType() != Paging.class) {
                throw StrictErrorCode.MS_B_0011.illegalArgument("Reserved framework parameter: _page");
            }
            found = true;
        }
        return found;
    }

    private void validateParameterNames(Class<?> mapper, Method method, boolean hasPageParam) {
        Set<String> names = new HashSet<>();
        for (String name : new ParamNameResolver(configuration, method, mapper).getNames()) {
            if (name.isBlank() || !names.add(name)) {
                throw StrictErrorCode.MS_B_0011.illegalArgument(
                        String.format("Empty or duplicate Mapper parameter name: %s in %s", name, method));
            }
            if (name.startsWith("_") && (!name.equals("_page") || !hasPageParam)) {
                throw StrictErrorCode.MS_B_0011.illegalArgument("Reserved framework parameter: " + name);
            }
        }
    }

    private static Class<?> resolvePageElementType(Class<?> mapper, Method method) {
        Type returnType = TypeParameterResolver.resolveReturnType(method, mapper);
        if (!(returnType instanceof ParameterizedType parameterized)) {
            throw StrictErrorCode.MS_B_0012.illegalArgument("Page must declare a concrete result type");
        }
        Type result = parameterized.getActualTypeArguments()[0];
        if (!(result instanceof Class<?> elementClass)) {
            throw StrictErrorCode.MS_B_0012.illegalArgument("Page requires a concrete result model: " + method);
        }
        return elementClass;
    }

    private void registerFrameworkStatement(String namespace, EntityMetadata meta, Method method) {
        FrameworkOperation operation = FrameworkOperation.fromMethodName(method.getName());
        String id = namespace + "." + operation.getMethodName();
        if (context.hasEntry(id)) {
            return;
        }
        if (configuration.hasStatement(id, false)) {
            throw StrictErrorCode.MS_B_0012.illegalArgument("Framework statement cannot be overridden in XML: " + id);
        }
        SqlCommandType command = operation.getCommandType();
        Cache cache = null;
        if (configuration.hasCache(namespace)) {
            cache = configuration.getCache(namespace);
        }
        Class<?> entityType = meta.getType();
        var rowMapping = new RowMapping<>(entityType, entityType, RowMapping.Mode.ENTITY, List.of());
        ResultMap resultMap = context.getResults().forSelect(meta, rowMapping);
        SqlSource generatedSql = parameter -> {
            throw StrictErrorCode.MS_R_0009.illegalState("Strict interceptor was not installed");
        };

        MappedStatement.Builder builder = new MappedStatement.Builder(configuration, id, generatedSql, command)
                .resource("mybatis-strict")
                .cache(cache)
                .statementType(StatementType.PREPARED)
                .useCache(false)
                .flushCacheRequired(command != SqlCommandType.SELECT)
                .resultMaps(List.of(resultMap));
        if (command == SqlCommandType.INSERT && meta.getId().getStrategy() == IdStrategy.AUTO) {
            builder.keyGenerator(Jdbc3KeyGenerator.INSTANCE)
                    .keyProperty(meta.getId().getProperty())
                    .keyColumn(meta.getId().getColumn());
        }
        configuration.addMappedStatement(builder.build());
        context.recordEntry(id, new StrictContext.Entry(meta, operation, method));
    }

    static boolean isGeneratedMethod(Method method) {
        return method.isBridge() || method.isSynthetic();
    }

    static boolean isFrameworkMethod(Method method) {
        Class<?> owner = method.getDeclaringClass();
        return owner == EntityMapper.class || owner == IdMapper.class || owner == PartitionMapper.class;
    }

    private static boolean hasSqlAnnotation(Method m) {
        return m.getAnnotationsByType(Select.class).length > 0
                || m.getAnnotationsByType(Insert.class).length > 0
                || m.getAnnotationsByType(Update.class).length > 0
                || m.getAnnotationsByType(Delete.class).length > 0
                || m.getAnnotationsByType(SelectProvider.class).length > 0
                || m.getAnnotationsByType(InsertProvider.class).length > 0
                || m.getAnnotationsByType(UpdateProvider.class).length > 0
                || m.getAnnotationsByType(DeleteProvider.class).length > 0;
    }
}
