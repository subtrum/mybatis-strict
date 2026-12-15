package io.github.subtrum.mybatisstrict.exception;

import io.github.subtrum.mybatisstrict.internal.error.StrictErrorCode;
import jakarta.annotation.Nullable;
import jakarta.validation.constraints.NotNull;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Convenience helpers for inspecting {@code mybatis-strict} exceptions across MyBatis
 * ({@code PersistenceException}) and Spring ({@code MyBatisSystemException}) wrapper chains.
 */
public final class StrictExceptions {
    private static final Pattern CODE_PATTERN = Pattern.compile("\\[(MS-[BSQR]-\\d{4})\\]");

    private StrictExceptions() {}

    /**
     * Walks the {@link Throwable#getCause()} chain starting at {@code thrown} and returns the first
     * instance assignable to {@code type}, or {@code null} if none is present.
     *
     * @param <T> target throwable type
     * @param thrown caught outer exception (may be {@code null})
     * @param type expected semantic exception type
     * @return matching exception from the cause chain, or {@code null}
     */
    @Nullable
    public static <T extends Throwable> T find(@Nullable Throwable thrown, @NotNull Class<T> type) {
        if (type == null) {
            throw StrictErrorCode.MS_Q_0008.illegalArgument("type must not be null");
        }
        if (thrown == null) {
            return null;
        }
        Set<Throwable> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Throwable current = thrown; current != null && visited.add(current); current = current.getCause()) {
            if (type.isInstance(current)) {
                return type.cast(current);
            }
        }
        return null;
    }

    /**
     * Extracts the stable 9-character {@code MS-<Stage>-<NNNN>} framework error code from
     * {@code thrown} or its cause chain, preferring {@link StrictPersistenceException#getErrorCode()}
     * and falling back to the {@code [MS-X-NNNN]} diagnostic prefix on other framework exceptions.
     *
     * @param thrown caught exception (may be {@code null})
     * @return stable framework error code (for example {@code MS-R-0001}), or {@code null} if absent
     */
    @Nullable
    public static String errorCode(@Nullable Throwable thrown) {
        if (thrown == null) {
            return null;
        }
        Set<Throwable> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        String messageCode = null;
        for (Throwable current = thrown; current != null && visited.add(current); current = current.getCause()) {
            if (current instanceof StrictPersistenceException strict) {
                String code = strict.getErrorCode();
                if (code != null && !code.isEmpty()) {
                    return code;
                }
            }
            if (messageCode == null) {
                messageCode = extractMessageCode(current.getMessage());
            }
        }
        return messageCode;
    }

    @Nullable
    private static String extractMessageCode(@Nullable String message) {
        if (message == null || message.isEmpty()) {
            return null;
        }
        Matcher matcher = CODE_PATTERN.matcher(message);
        if (matcher.find()) {
            return matcher.group(1);
        }
        return null;
    }
}
