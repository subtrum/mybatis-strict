package io.github.subtrum.mybatisstrict.wrapper;

import io.github.subtrum.mybatisstrict.internal.error.StrictErrorCode;
import io.github.subtrum.mybatisstrict.internal.query.RowMapping;
import io.github.subtrum.mybatisstrict.page.Paging;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * Single-use query terminator obtained by explicitly acknowledging no {@code WHERE} clause via
 * {@link SelectBuilder#noWhere()} or {@link RowSelectBuilder#noWhere()}.
 *
 * <p>Predicates cannot be appended after {@code noWhere()}, and {@code one()}, {@code count()}, and
 * {@code exists()} are intentionally not exposed. Every result-set query remains strictly bounded
 * ({@code list} up to 2000 rows, {@code page} up to 200 rows per page).
 *
 * @param <E> persistent entity type annotated with {@code @DbTable}
 * @param <R> projected result type ({@code E}, a read-only Row JavaBean, or {@link Part})
 */
public final class NoWhereSelectBuilder<E, R> {
    private final BuilderState<E> state;
    private final RowMapping<E, R> rowMapping;

    NoWhereSelectBuilder(BuilderState<E> state, RowMapping<E, R> rowMapping) {
        this.state = state;
        this.rowMapping = rowMapping;
    }

    /**
     * Builds an explicitly unfiltered list query capped at {@code limit} rows (1..2000).
     *
     * @param limit maximum number of rows to return (1..2000)
     * @param sorts optional ordering specifications
     * @return immutable bounded list query token
     */
    @SafeVarargs
    public final ListSelect<E, R> list(@Min(1) @Max(2000) int limit, @NotNull Sort<E>... sorts) {
        return new ListSelect<>(AbstractSelectBuilder.buildNoWhereSpec(state, rowMapping, null, limit, sorts));
    }

    /**
     * Builds an explicitly unfiltered page query from validated {@link Paging} coordinates with
     * stable key ordering appended where needed.
     *
     * @param paging non-null pagination coordinates
     * @param sorts optional ordering specifications
     * @return immutable paginated query token
     */
    @SafeVarargs
    public final PageSelect<E, R> page(@NotNull Paging paging, @NotNull Sort<E>... sorts) {
        if (paging == null) {
            throw StrictErrorCode.MS_Q_0008.illegalArgument("paging must not be null");
        }
        return new PageSelect<>(AbstractSelectBuilder.buildNoWhereSpec(state, rowMapping, paging, null, sorts));
    }
}
