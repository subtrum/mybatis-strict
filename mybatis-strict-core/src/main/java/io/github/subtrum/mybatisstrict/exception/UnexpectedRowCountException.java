package io.github.subtrum.mybatisstrict.exception;

/**
 * Thrown when a framework write ({@code insert}, {@code insertList*}, {@code updateBy},
 * {@code deleteById}, or {@code deleteByIds*}) affects a different JDBC row count than expected
 * ({@code MS-R-0002}).
 *
 * <p>At the Mapper call boundary, native MyBatis wraps this exception in {@code PersistenceException}
 * and Spring {@code SqlSessionTemplate} wraps it in {@code MyBatisSystemException}; inspect the
 * cause chain to extract {@code UnexpectedRowCountException} along with {@link #getExpectedRows()}
 * and {@link #getActualRows()}.
 */
public final class UnexpectedRowCountException extends StrictPersistenceException {
    private static final long serialVersionUID = 1L;
    /** Expected affected JDBC row count. */
    private final int expectedRows;
    /** Actual affected JDBC row count. */
    private final int actualRows;

    /**
     * Creates a row-count mismatch exception with expected and actual JDBC row counts.
     *
     * @param errorCode stable framework error code (for example {@code MS-R-0002})
     * @param message formatted diagnostic message
     * @param expectedRows expected JDBC affected row count
     * @param actualRows actual JDBC affected row count
     */
    public UnexpectedRowCountException(String errorCode, String message, int expectedRows, int actualRows) {
        super(errorCode, message);
        this.expectedRows = expectedRows;
        this.actualRows = actualRows;
    }

    /**
     * Returns the expected affected row count declared by the write contract.
     *
     * @return expected affected row count
     */
    public int getExpectedRows() {
        return expectedRows;
    }

    /**
     * Returns the actual affected row count reported by JDBC.
     *
     * @return actual JDBC affected row count
     */
    public int getActualRows() {
        return actualRows;
    }
}
