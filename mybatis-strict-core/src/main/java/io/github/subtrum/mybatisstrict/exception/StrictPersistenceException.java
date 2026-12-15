package io.github.subtrum.mybatisstrict.exception;

import org.apache.ibatis.exceptions.PersistenceException;

/**
 * Base runtime persistence exception for framework-enforced data contract failures carrying a
 * stable {@code MS-X-NNNN} error code.
 *
 * <p>When thrown from the MyBatis {@code Executor} interceptor, native MyBatis wraps this exception
 * in {@link PersistenceException} and Spring {@code SqlSessionTemplate} wraps it in
 * {@code MyBatisSystemException}; walk {@link Throwable#getCause()} to inspect the semantic
 * exception and {@link #getErrorCode()}.
 */
public class StrictPersistenceException extends PersistenceException {
    private static final long serialVersionUID = 1L;
    /** Stable 9-character framework error code. */
    private final String errorCode;

    /**
     * Creates an exception with a stable error code and formatted message.
     *
     * @param errorCode stable framework error code
     * @param message formatted diagnostic message
     */
    public StrictPersistenceException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    /**
     * Creates an exception with a stable error code, formatted message, and root cause.
     *
     * @param errorCode stable framework error code
     * @param message formatted diagnostic message
     * @param cause underlying failure cause
     */
    public StrictPersistenceException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    /**
     * Returns the stable 9-character framework error code (for example {@code MS-R-0001}).
     *
     * @return stable framework error code
     */
    public String getErrorCode() {
        return errorCode;
    }
}
