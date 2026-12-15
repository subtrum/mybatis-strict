package io.github.subtrum.mybatisstrict.wrapper;

import io.github.subtrum.mybatisstrict.internal.query.QueryAccess;
import io.github.subtrum.mybatisstrict.internal.query.UpdateSpec;

/**
 * Immutable conditional update token carrying an explicit expected affected row count, produced by
 * {@link ConditionalUpdateBuilder#expect(int)} or {@link ConditionalUpdateBuilder#expectOne()}.
 *
 * @param <E> persistent entity type
 */
public final class ExpectedUpdate<E> extends AbstractRequest<UpdateSpec<E>> {
    static {
        QueryAccess.registerUpdate(ExpectedUpdate.class, request -> ((ExpectedUpdate<?>) request).payload());
    }

    ExpectedUpdate(UpdateSpec<E> spec) {
        super(spec, "spec");
    }
}
