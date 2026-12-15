package io.github.subtrum.mybatisstrict.wrapper;

import io.github.subtrum.mybatisstrict.internal.error.StrictErrorCode;
import io.github.subtrum.mybatisstrict.internal.query.QueryAccess;
import io.github.subtrum.mybatisstrict.internal.query.QuerySpec;

/**
 * Immutable conditional single-row query token produced by {@link AbstractSelectBuilder#one()}.
 *
 * @param <E> persistent entity type
 * @param <R> projected result type ({@code E}, Row JavaBean, or {@link Part})
 */
public final class OneSelect<E, R> extends AbstractRequest<QuerySpec<E, R>> {
    static {
        QueryAccess.registerQuery(OneSelect.class, request -> ((OneSelect<?, ?>) request).payload());
    }

    OneSelect(QuerySpec<E, R> query) {
        super(query, "query");
        if (query.getPage() != null || query.getConditions().isEmpty()) {
            throw StrictErrorCode.MS_Q_0003.illegalArgument("one() requires a non-paged conditional query");
        }
    }
}
