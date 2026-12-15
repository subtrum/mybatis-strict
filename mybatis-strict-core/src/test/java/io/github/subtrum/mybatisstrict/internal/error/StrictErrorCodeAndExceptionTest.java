package io.github.subtrum.mybatisstrict.internal.error;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.subtrum.mybatisstrict.exception.RecordNotFoundException;
import io.github.subtrum.mybatisstrict.exception.StrictExceptions;
import io.github.subtrum.mybatisstrict.exception.StrictPersistenceException;
import io.github.subtrum.mybatisstrict.exception.UnexpectedRowCountException;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;
import org.apache.ibatis.exceptions.PersistenceException;
import org.apache.ibatis.exceptions.TooManyResultsException;
import org.apache.ibatis.transaction.TransactionException;
import org.junit.jupiter.api.Test;

class StrictErrorCodeAndExceptionTest {
    private static final Pattern CODE_PATTERN = Pattern.compile("^MS-([BSQR])-(\\d{4})$");

    @Test
    void errorCodesFollowFixedFormatStageAndSeverityRanges() {
        Set<String> seen = new HashSet<>();
        for (StrictErrorCode code : StrictErrorCode.values()) {
            String value = code.getCode();
            assertEquals(9, value.length(), value);
            var matcher = CODE_PATTERN.matcher(value);
            assertTrue(matcher.matches(), value);
            assertEquals(code.getStage().getSymbol(), matcher.group(1), value);
            int num = Integer.parseInt(matcher.group(2));
            if (code.getLevel() == StrictErrorCode.Level.ERROR) {
                assertTrue(num >= 1 && num <= 8999, value);
            } else {
                assertTrue(num >= 9001 && num <= 9999, value);
            }
            assertTrue(seen.add(value), "Duplicate code: " + value);
            assertEquals("[" + value + "] sample", code.format("sample"));
        }
    }

    @Test
    void exceptionHierarchyPreservesErrorCodeAndCounts() {
        var notFound = new RecordNotFoundException(
                StrictErrorCode.MS_R_0001.getCode(), StrictErrorCode.MS_R_0001.format("missing id=1"));
        assertInstanceOf(StrictPersistenceException.class, notFound);
        assertInstanceOf(PersistenceException.class, notFound);
        assertEquals("MS-R-0001", notFound.getErrorCode());
        assertEquals("[MS-R-0001] missing id=1", notFound.getMessage());

        var mismatch = new UnexpectedRowCountException(
                StrictErrorCode.MS_R_0002.getCode(), StrictErrorCode.MS_R_0002.format("mismatch"), 1, 0);
        assertInstanceOf(StrictPersistenceException.class, mismatch);
        assertInstanceOf(PersistenceException.class, mismatch);
        assertEquals("MS-R-0002", mismatch.getErrorCode());
        assertEquals(1, mismatch.getExpectedRows());
        assertEquals(0, mismatch.getActualRows());
    }

    @Test
    void strictExceptionsFindsCausesAndExtractsErrorCodesAcrossWrapperChains() {
        var notFound = new RecordNotFoundException(
                StrictErrorCode.MS_R_0001.getCode(), StrictErrorCode.MS_R_0001.format("missing id=1"));
        var wrappedNotFound = new RuntimeException("spring wrapper", new PersistenceException("mybatis", notFound));
        assertSame(notFound, StrictExceptions.find(wrappedNotFound, RecordNotFoundException.class));
        assertSame(notFound, StrictExceptions.find(wrappedNotFound, StrictPersistenceException.class));
        assertNull(StrictExceptions.find(wrappedNotFound, UnexpectedRowCountException.class));
        assertEquals("MS-R-0001", StrictExceptions.errorCode(wrappedNotFound));

        var tooMany = new TooManyResultsException(StrictErrorCode.MS_R_0005.format("Mapper.selectOneBy: found: 2"));
        var wrappedTooMany = new PersistenceException("outer", tooMany);
        assertSame(tooMany, StrictExceptions.find(wrappedTooMany, TooManyResultsException.class));
        assertEquals("MS-R-0005", StrictExceptions.errorCode(wrappedTooMany));

        var noTx = new TransactionException(StrictErrorCode.MS_R_0003.format("Mapper.insert: autoCommit=true"));
        assertEquals("MS-R-0003", StrictExceptions.errorCode(new PersistenceException(noTx)));

        var inputErr = StrictErrorCode.MS_Q_0008.illegalArgument("bad arg");
        assertEquals("MS-Q-0008", StrictExceptions.errorCode(inputErr));

        // Null inputs and non-framework exceptions return null cleanly
        assertNull(StrictExceptions.find(null, RecordNotFoundException.class));
        assertNull(StrictExceptions.errorCode(null));
        assertNull(StrictExceptions.errorCode(new RuntimeException("plain error without code")));
        var nullType = assertThrows(IllegalArgumentException.class, () -> StrictExceptions.find(wrappedNotFound, null));
        assertEquals("MS-Q-0008", StrictExceptions.errorCode(nullType));

        // Cyclic cause chain does not loop infinitely
        RuntimeException a = new RuntimeException("a");
        RuntimeException b = new RuntimeException("b", a);
        a.initCause(b);
        assertNull(StrictExceptions.find(a, RecordNotFoundException.class));
        assertNull(StrictExceptions.errorCode(a));
    }
}
