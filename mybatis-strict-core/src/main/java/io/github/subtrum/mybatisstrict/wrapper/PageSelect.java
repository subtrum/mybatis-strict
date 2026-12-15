package io.github.subtrum.mybatisstrict.wrapper;

import io.github.subtrum.mybatisstrict.internal.error.StrictErrorCode;
import io.github.subtrum.mybatisstrict.internal.query.QueryAccess;
import io.github.subtrum.mybatisstrict.internal.query.QuerySpec;

/**
 * Immutable page query token produced by {@link AbstractSelectBuilder#page(io.github.subtrum.mybatisstrict.page.Paging, Sort[])}
 * or {@link NoWhereSelectBuilder#page(io.github.subtrum.mybatisstrict.page.Paging, Sort[])}.
 *
 * @param <E> persistent entity type
 * @param <R> projected result type ({@code E}, Row JavaBean, or {@link Part})
 */
public final class PageSelect<E, R> extends AbstractRequest<QuerySpec<E, R>> {
    static {
        QueryAccess.registerQuery(PageSelect.class, request -> ((PageSelect<?, ?>) request).payload());
    }

    PageSelect(QuerySpec<E, R> query) {
        super(query, "query");
        if (query.getPage() == null) {
            throw StrictErrorCode.MS_Q_0003.illegalArgument("page() requires pagination");
        }
    }
}
