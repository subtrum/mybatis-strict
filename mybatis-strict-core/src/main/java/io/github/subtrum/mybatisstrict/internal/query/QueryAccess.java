package io.github.subtrum.mybatisstrict.internal.query;

import io.github.subtrum.mybatisstrict.internal.error.StrictErrorCode;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

/**
 * Unidirectional bridge allowing sealed request objects in {@code wrapper} to expose their internal
 * {@link QuerySpec}/{@link UpdateSpec}/{@link DeleteSpec} to the execution engine without leaking
 * public getters or creating a package cycle.
 */
public final class QueryAccess {
    private static final String WRAPPER_PACKAGE = "io.github.subtrum.mybatisstrict.wrapper";
    private static final StackWalker CALLER_WALKER = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE);
    private static final ClassValue<AtomicReference<Function<Object, QuerySpec<?, ?>>>> QUERY_READERS =
            new ClassValue<>() {
                @Override
                protected AtomicReference<Function<Object, QuerySpec<?, ?>>> computeValue(Class<?> type) {
                    return new AtomicReference<>();
                }
            };
    private static final ClassValue<AtomicReference<Function<Object, UpdateSpec<?>>>> UPDATE_READERS =
            new ClassValue<>() {
                @Override
                protected AtomicReference<Function<Object, UpdateSpec<?>>> computeValue(Class<?> type) {
                    return new AtomicReference<>();
                }
            };
    private static final ClassValue<AtomicReference<Function<Object, DeleteSpec<?>>>> DELETE_READERS =
            new ClassValue<>() {
                @Override
                protected AtomicReference<Function<Object, DeleteSpec<?>>> computeValue(Class<?> type) {
                    return new AtomicReference<>();
                }
            };

    private QueryAccess() {}

    public static void registerQuery(Class<?> requestType, Function<Object, QuerySpec<?, ?>> reader) {
        validateRegistration(requestType, reader, CALLER_WALKER.getCallerClass());
        if (!QUERY_READERS.get(requestType).compareAndSet(null, reader)) {
            throw StrictErrorCode.MS_B_0013.illegalArgument(
                    "Duplicate query request registration: " + requestType.getName());
        }
    }

    public static void registerUpdate(Class<?> requestType, Function<Object, UpdateSpec<?>> reader) {
        validateRegistration(requestType, reader, CALLER_WALKER.getCallerClass());
        if (!UPDATE_READERS.get(requestType).compareAndSet(null, reader)) {
            throw StrictErrorCode.MS_B_0013.illegalArgument(
                    "Duplicate update request registration: " + requestType.getName());
        }
    }

    public static void registerDelete(Class<?> requestType, Function<Object, DeleteSpec<?>> reader) {
        validateRegistration(requestType, reader, CALLER_WALKER.getCallerClass());
        if (!DELETE_READERS.get(requestType).compareAndSet(null, reader)) {
            throw StrictErrorCode.MS_B_0013.illegalArgument(
                    "Duplicate delete condition registration: " + requestType.getName());
        }
    }

    private static void validateRegistration(Class<?> requestType, Object reader, Class<?> caller) {
        if (requestType == null) {
            throw StrictErrorCode.MS_B_0013.illegalArgument("requestType must not be null");
        }
        if (reader == null) {
            throw StrictErrorCode.MS_B_0013.illegalArgument("reader must not be null");
        }
        if (!WRAPPER_PACKAGE.equals(requestType.getPackageName())) {
            throw StrictErrorCode.MS_B_0013.illegalArgument(
                    "Only framework wrapper request types may register with QueryAccess: " + requestType.getName());
        }
        if (caller != requestType) {
            throw StrictErrorCode.MS_B_0013.illegalArgument("QueryAccess registration must be invoked by "
                    + requestType.getName()
                    + " itself (caller: "
                    + caller.getName()
                    + ")");
        }
    }

    public static QuerySpec<?, ?> querySpec(Object request) {
        if (request == null) {
            throw StrictErrorCode.MS_Q_0003.illegalArgument("Query request must not be null");
        }
        Function<Object, QuerySpec<?, ?>> reader =
                QUERY_READERS.get(request.getClass()).get();
        if (reader == null) {
            throw StrictErrorCode.MS_R_0009.illegalArgument(
                    "Unsupported query request: " + request.getClass().getName());
        }
        return reader.apply(request);
    }

    public static UpdateSpec<?> updateSpec(Object request) {
        if (request == null) {
            throw StrictErrorCode.MS_Q_0003.illegalArgument("Update request must not be null");
        }
        Function<Object, UpdateSpec<?>> reader =
                UPDATE_READERS.get(request.getClass()).get();
        if (reader == null) {
            throw StrictErrorCode.MS_R_0009.illegalArgument(
                    "Unsupported update request: " + request.getClass().getName());
        }
        return reader.apply(request);
    }

    public static DeleteSpec<?> deleteSpec(Object condition) {
        if (condition == null) {
            throw StrictErrorCode.MS_Q_0003.illegalArgument("Delete condition must not be null");
        }
        Function<Object, DeleteSpec<?>> reader =
                DELETE_READERS.get(condition.getClass()).get();
        if (reader == null) {
            throw StrictErrorCode.MS_R_0009.illegalArgument(
                    "Unsupported delete condition: " + condition.getClass().getName());
        }
        return reader.apply(condition);
    }
}
