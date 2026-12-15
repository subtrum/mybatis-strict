package io.github.subtrum.mybatisstrict.wrapper;

import io.github.subtrum.mybatisstrict.internal.query.QueryAccess;
import io.github.subtrum.mybatisstrict.internal.query.QuerySpec;
import io.github.subtrum.mybatisstrict.internal.validation.ColumnSchemaCheckerTest.InvoiceEntity;

/** Test helper building sealed wrapper queries for unit tests in {@code mybatis-strict-core}. */
public final class QueryTestBridge {
    private QueryTestBridge() {}

    public static QuerySpec<?, ?> existsById(Class<InvoiceEntity> type, Long id) {
        ExistsSelect<InvoiceEntity> select =
                Wrapper.ofSelect(type).eq(InvoiceEntity::getId, id).exists();
        return QueryAccess.querySpec(select);
    }
}
