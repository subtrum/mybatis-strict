package io.github.subtrum.mybatisstrict.wrapper;

import io.github.subtrum.mybatisstrict.internal.error.StrictErrorCode;
import io.github.subtrum.mybatisstrict.internal.query.QueryAccess;
import io.github.subtrum.mybatisstrict.internal.query.QuerySpec;
import io.github.subtrum.mybatisstrict.internal.query.RowMapping;

/**
 * Immutable conditional existence check token produced by
 * {@link ConditionalSelectBuilder#exists()}.
 *
 * @param <E> persistent entity type
 */
public final class ExistsSelect<E> extends AbstractRequest<QuerySpec<E, E>> {
    static {
        QueryAccess.registerQuery(ExistsSelect.class, request -> ((ExistsSelect<?>) request).payload());
    }

    ExistsSelect(QuerySpec<E, E> query) {
        super(query, "query");
        if (query.getPage() != null
                || query.getLimit() != null
                || query.getConditions().isEmpty()
                || query.getRowMapping().getMode() != RowMapping.Mode.ENTITY) {
            throw StrictErrorCode.MS_Q_0003.illegalArgument("exists() requires a non-paged entity condition");
        }
    }
}
