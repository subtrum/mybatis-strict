package io.github.subtrum.mybatisstrict.wrapper;

import io.github.subtrum.mybatisstrict.internal.error.StrictErrorCode;
import io.github.subtrum.mybatisstrict.internal.query.QueryAccess;
import io.github.subtrum.mybatisstrict.internal.query.QuerySpec;

/**
 * Immutable bounded list query token produced by {@link AbstractSelectBuilder#list(int, Sort[])}
 * or {@link NoWhereSelectBuilder#list(int, Sort[])}.
 *
 * @param <E> persistent entity type
 * @param <R> projected result type ({@code E}, Row JavaBean, or {@link Part})
 */
public final class ListSelect<E, R> extends AbstractRequest<QuerySpec<E, R>> {
    static {
        QueryAccess.registerQuery(ListSelect.class, request -> ((ListSelect<?, ?>) request).payload());
    }

    ListSelect(QuerySpec<E, R> query) {
        super(query, "query");
        if (query.getPage() != null) {
            throw StrictErrorCode.MS_Q_0003.illegalArgument("list() cannot carry pagination");
        }
        if (query.getLimit() == null) {
            throw StrictErrorCode.MS_Q_0003.illegalArgument("list() requires a limit");
        }
    }
}
