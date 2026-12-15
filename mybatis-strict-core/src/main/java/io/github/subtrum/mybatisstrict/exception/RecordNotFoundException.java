package io.github.subtrum.mybatisstrict.exception;

/**
 * Thrown when a required single-row query ({@code selectRequiredById} or {@code selectRequiredOneBy})
 * matches no database record ({@code MS-R-0001}).
 *
 * <p>At the Mapper call boundary, native MyBatis wraps this exception in {@code PersistenceException}
 * and Spring {@code SqlSessionTemplate} wraps it in {@code MyBatisSystemException}; inspect the
 * cause chain to catch or extract {@code RecordNotFoundException}.
 */
public final class RecordNotFoundException extends StrictPersistenceException {
    private static final long serialVersionUID = 1L;

    /**
     * Creates a not-found exception with the framework error code and diagnostic message.
     *
     * @param errorCode stable framework error code (for example {@code MS-R-0001})
     * @param message diagnostic failure message
     */
    public RecordNotFoundException(String errorCode, String message) {
        super(errorCode, message);
    }
}
