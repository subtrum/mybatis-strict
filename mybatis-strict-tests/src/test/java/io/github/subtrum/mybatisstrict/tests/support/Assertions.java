package io.github.subtrum.mybatisstrict.tests.support;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.subtrum.mybatisstrict.exception.UnexpectedRowCountException;
import org.junit.jupiter.api.function.Executable;

public final class Assertions {
    private Assertions() {}

    public static UnexpectedRowCountException rowCountFailure(
            Class<?> mapper, String method, int expected, int actual, Executable code) {
        var error = failure(UnexpectedRowCountException.class, code);
        assertEquals("MS-R-0002", error.getErrorCode());
        assertEquals(expected, error.getExpectedRows());
        assertEquals(actual, error.getActualRows());
        String detail = String.format(
                "[MS-R-0002] %s.%s: expected %s row(s), JDBC returned %s", mapper.getName(), method, expected, actual);
        assertTrue(error.getMessage().contains(detail), error.getMessage());
        return error;
    }

    public static <T extends Throwable> T failure(Class<T> type, Executable code) {
        Throwable thrown = assertThrows(Throwable.class, code);
        for (Throwable t = thrown; t != null; t = t.getCause()) {
            if (type.isInstance(t)) {
                return type.cast(t);
            }
        }
        throw new AssertionError("Expected cause " + type.getName(), thrown);
    }
}
