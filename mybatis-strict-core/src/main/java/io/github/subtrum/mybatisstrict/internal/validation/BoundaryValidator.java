package io.github.subtrum.mybatisstrict.internal.validation;

import io.github.subtrum.mybatisstrict.internal.error.StrictErrorCode;
import io.github.subtrum.mybatisstrict.internal.metadata.FieldMetadata;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.lang.annotation.Annotation;
import java.lang.reflect.AnnotatedParameterizedType;
import java.lang.reflect.AnnotatedType;
import java.lang.reflect.GenericArrayType;
import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;
import java.lang.reflect.WildcardType;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.binding.MapperMethod;
import org.apache.ibatis.reflection.ParamNameResolver;
import org.apache.ibatis.reflection.TypeParameterResolver;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.ResultHandler;
import org.apache.ibatis.session.RowBounds;

/**
 * Lock-free Mapper boundary parameter validator scoped to a single MyBatis {@link Configuration}.
 */
public final class BoundaryValidator {
    private static final String JAKARTA_CONSTRAINTS_PACKAGE = "jakarta.validation.constraints";
    private static final Set<Class<? extends Annotation>> SUPPORTED_CONSTRAINTS =
            Set.of(NotNull.class, NotEmpty.class, Size.class, Min.class, Max.class);
    private static final Annotation[] NO_ANNOTATIONS = new Annotation[0];

    private final Configuration configuration;
    private final Map<Method, List<ParamContract>> contracts = new ConcurrentHashMap<>();

    public BoundaryValidator(Configuration configuration) {
        if (configuration == null) {
            throw StrictErrorCode.MS_B_0002.illegalArgument("configuration must not be null");
        }
        this.configuration = configuration;
    }

    public static void validateSupportedAnnotations(Method method) {
        validateSupportedAnnotations(method.getDeclaringClass(), method);
    }

    public static void validateSupportedAnnotations(Class<?> mapper, Method method) {
        Parameter[] parameters = method.getParameters();
        Type[] resolvedTypes = TypeParameterResolver.resolveParamTypes(method, mapper);
        for (int i = 0; i < parameters.length; i++) {
            Parameter parameter = parameters[i];
            if (isSpecialParameter(parameter.getType())) {
                continue;
            }
            Type declaredType = parameter.getParameterizedType();
            Type resolvedType = resolvedTypes[i];
            validateConstraintAnnotations(
                    method, parameter.getName(), declaredType, resolvedType, parameter.getAnnotations());
            validateContainerElementAnnotations(method, parameter, resolvedType);
        }
    }

    private static void validateContainerElementAnnotations(
            Method method, Parameter parameter, Type resolvedParameterType) {
        if (!(parameter.getAnnotatedType() instanceof AnnotatedParameterizedType generic)) {
            return;
        }
        AnnotatedType[] annotatedArgs = generic.getAnnotatedActualTypeArguments();
        if (annotatedArgs.length == 0) {
            return;
        }
        boolean supportedCollection =
                Collection.class.isAssignableFrom(parameter.getType()) && annotatedArgs.length == 1;
        if (!supportedCollection) {
            for (AnnotatedType argument : annotatedArgs) {
                if (hasJakartaConstraint(argument.getAnnotations())) {
                    throw StrictErrorCode.MS_B_0010.illegalArgument(String.format(
                            "Container element validation annotations are only supported on single-type-argument"
                                    + " Collection parameters: %s parameter %s",
                            method, parameter.getName()));
                }
            }
            return;
        }
        Type declaredElementType = annotatedArgs[0].getType();
        Type resolvedElementType = declaredElementType;
        if (resolvedParameterType instanceof ParameterizedType resolved
                && resolved.getActualTypeArguments().length == 1) {
            resolvedElementType = resolved.getActualTypeArguments()[0];
        }
        validateConstraintAnnotations(
                method,
                parameter.getName() + " element",
                declaredElementType,
                resolvedElementType,
                annotatedArgs[0].getAnnotations());
    }

    private static void validateConstraintAnnotations(
            Method method, String label, Type declaredType, Type resolvedType, Annotation[] annotations) {
        for (Annotation annotation : annotations) {
            Class<? extends Annotation> type = annotation.annotationType();
            if (!JAKARTA_CONSTRAINTS_PACKAGE.equals(type.getPackageName())) {
                continue;
            }
            if (!SUPPORTED_CONSTRAINTS.contains(type)) {
                throw StrictErrorCode.MS_B_0010.illegalArgument(String.format(
                        "Unsupported validation annotation @%s on %s parameter %s",
                        type.getSimpleName(), method, label));
            }
            validateConstraintTargetType(method, label, declaredType, resolvedType, type);
        }
    }

    private static void validateConstraintTargetType(
            Method method, String label, Type declaredType, Type resolvedType, Class<? extends Annotation> constraint) {
        if (constraint == NotNull.class) {
            return;
        }
        if (constraint == NotEmpty.class || constraint == Size.class) {
            boolean sized = matchesType(declaredType, BoundaryValidator::isSizedClass)
                    || matchesType(resolvedType, BoundaryValidator::isSizedClass);
            if (!sized) {
                throw StrictErrorCode.MS_B_0010.illegalArgument(String.format(
                        "@%s requires a CharSequence, Collection, Map, or array on %s parameter %s (found %s)",
                        constraint.getSimpleName(), method, label, resolvedType.getTypeName()));
            }
            return;
        }
        if (constraint == Min.class || constraint == Max.class) {
            boolean numeric = matchesType(declaredType, BoundaryValidator::isNumericClass)
                    || matchesType(resolvedType, BoundaryValidator::isNumericClass);
            if (!numeric) {
                throw StrictErrorCode.MS_B_0010.illegalArgument(String.format(
                        "@%s requires a Number on %s parameter %s (found %s)",
                        constraint.getSimpleName(), method, label, resolvedType.getTypeName()));
            }
        }
    }

    private static boolean matchesType(Type type, Predicate<Class<?>> predicate) {
        if (type instanceof Class<?> clazz) {
            return predicate.test(FieldMetadata.box(clazz));
        }
        if (type instanceof ParameterizedType parameterized && parameterized.getRawType() instanceof Class<?> raw) {
            return predicate.test(FieldMetadata.box(raw));
        }
        if (type instanceof GenericArrayType) {
            return predicate.test(Object[].class);
        }
        if (type instanceof WildcardType wildcard) {
            for (Type bound : wildcard.getUpperBounds()) {
                if (matchesType(bound, predicate)) {
                    return true;
                }
            }
            return false;
        }
        if (type instanceof TypeVariable<?> variable) {
            for (Type bound : variable.getBounds()) {
                if (matchesType(bound, predicate)) {
                    return true;
                }
            }
            return false;
        }
        return false;
    }

    private static boolean isSizedClass(Class<?> boxed) {
        return CharSequence.class.isAssignableFrom(boxed)
                || Collection.class.isAssignableFrom(boxed)
                || Map.class.isAssignableFrom(boxed)
                || boxed.isArray();
    }

    private static boolean isNumericClass(Class<?> boxed) {
        return Number.class.isAssignableFrom(boxed);
    }

    private static boolean hasJakartaConstraint(Annotation[] annotations) {
        for (Annotation annotation : annotations) {
            if (JAKARTA_CONSTRAINTS_PACKAGE.equals(annotation.annotationType().getPackageName())) {
                return true;
            }
        }
        return false;
    }

    public void validate(Method method, Object sqlParameter) {
        List<ParamContract> methodContracts = contracts.computeIfAbsent(method, this::buildContracts);
        for (ParamContract contract : methodContracts) {
            Object value = resolveValue(sqlParameter, contract.getSqlName(), contract.isNamed());
            validateValue(value, contract.getAnnotations(), contract.getLabel());
            validateCollectionElements(contract, value);
        }
    }

    private List<ParamContract> buildContracts(Method method) {
        String[] names = new ParamNameResolver(configuration, method, method.getDeclaringClass()).getNames();
        List<ParamContract> resolved = new ArrayList<>();
        int index = 0;
        for (Parameter parameter : method.getParameters()) {
            if (isSpecialParameter(parameter.getType())) {
                continue;
            }
            String sqlName = names[index];
            index++;
            boolean named = names.length > 1 || parameter.isAnnotationPresent(Param.class);
            Annotation[] elementAnnotations = NO_ANNOTATIONS;
            if (Collection.class.isAssignableFrom(parameter.getType())
                    && parameter.getAnnotatedType() instanceof AnnotatedParameterizedType generic
                    && generic.getAnnotatedActualTypeArguments().length == 1) {
                elementAnnotations = generic.getAnnotatedActualTypeArguments()[0].getAnnotations();
            }
            resolved.add(new ParamContract(
                    sqlName, named, parameter.getName(), parameter.getAnnotations(), elementAnnotations));
        }
        return List.copyOf(resolved);
    }

    private static boolean isSpecialParameter(Class<?> type) {
        // MyBatis skips these parameters when resolving SQL parameter names.
        return RowBounds.class.isAssignableFrom(type) || ResultHandler.class.isAssignableFrom(type);
    }

    private static Object resolveValue(Object parameter, String name, boolean named) {
        if (!(parameter instanceof Map<?, ?> map)) {
            return parameter;
        }
        if (named) {
            return map.get(name);
        }
        if (!(parameter instanceof MapperMethod.ParamMap<?>)) {
            return parameter;
        }
        // MyBatis wraps one unannotated collection or array in a ParamMap.
        if (map.containsKey("collection")) {
            return map.get("collection");
        }
        return map.get("array");
    }

    private static void validateCollectionElements(ParamContract contract, Object value) {
        Annotation[] elementAnnotations = contract.getElementAnnotations();
        if (elementAnnotations.length == 0 || !(value instanceof Collection<?> items)) {
            return;
        }
        String elementLabel = contract.getLabel() + " element";
        for (Object element : items) {
            validateValue(element, elementAnnotations, elementLabel);
        }
    }

    private static void validateValue(Object value, Annotation[] annotations, String name) {
        for (Annotation annotation : annotations) {
            validateAnnotation(value, annotation, name);
        }
    }

    private static void validateAnnotation(Object value, Annotation annotation, String name) {
        if (value == null) {
            if (annotation instanceof NotNull || annotation instanceof NotEmpty) {
                throw StrictErrorCode.MS_Q_0008.illegalArgument(name + " must not be null");
            }
            return;
        }
        if (annotation instanceof NotEmpty) {
            if (requireSize(value) <= 0) {
                throw StrictErrorCode.MS_Q_0008.illegalArgument(name + " must not be empty");
            }
            return;
        }
        if (annotation instanceof Size size) {
            int length = requireSize(value);
            if (length < size.min() || length > size.max()) {
                throw StrictErrorCode.MS_Q_0008.illegalArgument(
                        String.format("%s size must be %s..%s", name, size.min(), size.max()));
            }
            return;
        }
        if (annotation instanceof Min min) {
            BigDecimal limit = BigDecimal.valueOf(min.value());
            if (!ValidationSupport.withinBound(value, limit, true)) {
                throw StrictErrorCode.MS_Q_0008.illegalArgument(name + " must be >= " + min.value());
            }
            return;
        }
        if (annotation instanceof Max max) {
            BigDecimal limit = BigDecimal.valueOf(max.value());
            if (!ValidationSupport.withinBound(value, limit, false)) {
                throw StrictErrorCode.MS_Q_0008.illegalArgument(name + " must be <= " + max.value());
            }
        }
    }

    private static int requireSize(Object value) {
        int size = ValidationSupport.sizeOrNegativeOne(value);
        if (size < 0) {
            throw StrictErrorCode.MS_Q_0008.illegalArgument("Unsupported size constraint: " + value.getClass());
        }
        return size;
    }

    private static final class ParamContract {
        private final String sqlName;
        private final boolean named;
        private final String label;
        private final Annotation[] annotations;
        private final Annotation[] elementAnnotations;

        private ParamContract(
                String sqlName,
                boolean named,
                String label,
                Annotation[] annotations,
                Annotation[] elementAnnotations) {
            this.sqlName = sqlName;
            this.named = named;
            this.label = label;
            this.annotations = annotations;
            this.elementAnnotations = elementAnnotations;
        }

        private String getSqlName() {
            return sqlName;
        }

        private boolean isNamed() {
            return named;
        }

        private String getLabel() {
            return label;
        }

        private Annotation[] getAnnotations() {
            return annotations;
        }

        private Annotation[] getElementAnnotations() {
            return elementAnnotations;
        }
    }
}
