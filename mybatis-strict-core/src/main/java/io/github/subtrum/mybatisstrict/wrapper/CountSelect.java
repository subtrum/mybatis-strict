package io.github.subtrum.mybatisstrict.wrapper;

import io.github.subtrum.mybatisstrict.internal.error.StrictErrorCode;
import io.github.subtrum.mybatisstrict.internal.query.QueryAccess;
import io.github.subtrum.mybatisstrict.internal.query.QuerySpec;
import io.github.subtrum.mybatisstrict.internal.query.RowMapping;

/**
 * Immutable conditional count query token produced by {@link ConditionalSelectBuilder#count()}.
 *
 * @param <E> persistent entity type
 */
public final class CountSelect<E> extends AbstractRequest<QuerySpec<E, E>> {
    static {
        QueryAccess.registerQuery(CountSelect.class, request -> ((CountSelect<?>) request).payload());
    }

    CountSelect(QuerySpec<E, E> query) {
        super(query, "query");
        if (query.getPage() != null
                || query.getLimit() != null
                || query.getConditions().isEmpty()
                || query.getRowMapping().getMode() != RowMapping.Mode.ENTITY) {
            throw StrictErrorCode.MS_Q_0003.illegalArgument("count() requires a non-paged entity condition");
        }
    }
}
