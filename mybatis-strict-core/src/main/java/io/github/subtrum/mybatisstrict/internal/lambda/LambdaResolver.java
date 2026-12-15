package io.github.subtrum.mybatisstrict.internal.lambda;

import io.github.subtrum.mybatisstrict.internal.error.StrictErrorCode;
import java.io.Serializable;
import java.lang.invoke.MethodHandleInfo;
import java.lang.invoke.MethodType;
import java.lang.invoke.SerializedLambda;
import java.lang.reflect.Method;
import org.apache.ibatis.reflection.property.PropertyNamer;

public final class LambdaResolver {
    private static final ClassValue<GetterMetadata> GETTERS = new ClassValue<>() {
        @Override
        protected GetterMetadata computeValue(Class<?> type) {
            return new GetterMetadata(findWriteReplace(type));
        }
    };

    private LambdaResolver() {}

    private static Method findWriteReplace(Class<?> type) {
        try {
            Method method = type.getDeclaredMethod("writeReplace");
            if (!method.trySetAccessible()) {
                throw StrictErrorCode.MS_Q_0001.illegalArgument("Cannot access Java method reference metadata");
            }
            return method;
        } catch (NoSuchMethodException e) {
            throw StrictErrorCode.MS_Q_0001.illegalArgument("Use a Serializable Java getter method reference", e);
        }
    }

    public static String property(Class<?> entity, Serializable getter) {
        if (getter == null) {
            throw StrictErrorCode.MS_Q_0001.illegalArgument("getter must not be null");
        }
        ResolvedGetter resolved = GETTERS.get(getter.getClass()).resolveGetter(getter);
        if (!resolved.getReceiver().isAssignableFrom(entity)) {
            throw StrictErrorCode.MS_Q_0001.illegalArgument("Getter does not belong to " + entity.getName());
        }
        return resolved.getProperty();
    }

    private static ResolvedGetter resolve(Serializable getter, Method writeReplace) {
        try {
            SerializedLambda lambda = (SerializedLambda) writeReplace.invoke(getter);
            String name = lambda.getImplMethodName();
            validateLambdaShape(lambda, name);
            ClassLoader loader = getter.getClass().getClassLoader();
            MethodType type = MethodType.fromMethodDescriptorString(lambda.getInstantiatedMethodType(), loader);
            MethodType impl = MethodType.fromMethodDescriptorString(lambda.getImplMethodSignature(), loader);
            validateGetterSignature(name, type, impl);
            return new ResolvedGetter(type.parameterType(0), PropertyNamer.methodToProperty(name));
        } catch (ReflectiveOperationException | ClassCastException e) {
            throw StrictErrorCode.MS_Q_0001.illegalArgument("Cannot resolve Java getter method reference", e);
        }
    }

    private static void validateLambdaShape(SerializedLambda lambda, String name) {
        int kind = lambda.getImplMethodKind();
        boolean virtualOrInterface =
                kind == MethodHandleInfo.REF_invokeVirtual || kind == MethodHandleInfo.REF_invokeInterface;
        boolean getterPrefix = name.startsWith("get") || name.startsWith("is");
        if (lambda.getCapturedArgCount() != 0 || !virtualOrInterface || !getterPrefix) {
            throw StrictErrorCode.MS_Q_0001.illegalArgument(
                    "Only unbound JavaBean getter method references are supported");
        }
    }

    private static void validateGetterSignature(String name, MethodType type, MethodType impl) {
        if (type.parameterCount() != 1 || impl.parameterCount() != 0) {
            throw StrictErrorCode.MS_Q_0001.illegalArgument("Not a JavaBean getter: " + name);
        }
        Class<?> returnType = impl.returnType();
        if (returnType == void.class) {
            throw StrictErrorCode.MS_Q_0001.illegalArgument("Not a JavaBean getter: " + name);
        }
        if (name.startsWith("is") && returnType != boolean.class && returnType != Boolean.class) {
            throw StrictErrorCode.MS_Q_0001.illegalArgument("Not a JavaBean getter: " + name);
        }
    }

    private static final class GetterMetadata {
        private final Method writeReplace;
        private volatile ResolvedGetter resolved;

        private GetterMetadata(Method writeReplace) {
            this.writeReplace = writeReplace;
        }

        private ResolvedGetter resolveGetter(Serializable getter) {
            ResolvedGetter result = resolved;
            if (result == null) {
                result = resolve(getter, writeReplace);
                // JVM-generated method reference metadata is constant for each hidden class.
                if (getter.getClass().isHidden()) {
                    resolved = result;
                }
            }
            return result;
        }
    }

    private static final class ResolvedGetter {
        private final Class<?> receiver;
        private final String property;

        private ResolvedGetter(Class<?> receiver, String property) {
            this.receiver = receiver;
            this.property = property;
        }

        private Class<?> getReceiver() {
            return receiver;
        }

        private String getProperty() {
            return property;
        }
    }
}
