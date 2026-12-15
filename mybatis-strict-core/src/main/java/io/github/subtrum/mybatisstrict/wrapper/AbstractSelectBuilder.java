package io.github.subtrum.mybatisstrict.wrapper;

import io.github.subtrum.mybatisstrict.internal.error.StrictErrorCode;
import io.github.subtrum.mybatisstrict.internal.lambda.LambdaResolver;
import io.github.subtrum.mybatisstrict.internal.metadata.EntityMetadata;
import io.github.subtrum.mybatisstrict.internal.query.OrderSpec;
import io.github.subtrum.mybatisstrict.internal.query.QuerySpec;
import io.github.subtrum.mybatisstrict.internal.query.RowMapping;
import io.github.subtrum.mybatisstrict.page.Paging;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Shared base class for conditional select builders exposing {@link #one()}, {@link #list(int, Sort[])},
 * and {@link #page(Paging, Sort[])} terminal operations.
 *
 * @param <E> persistent entity type annotated with {@code @DbTable}
 * @param <R> projected result type ({@code E}, a read-only Row JavaBean, or {@link Part})
 * @param <S> self builder type for fluent predicate chaining
 */
public abstract class AbstractSelectBuilder<E, R, S extends AbstractSelectBuilder<E, R, S>>
        extends AbstractConditions<E, S> {
    private final RowMapping<E, R> rowMapping;

    AbstractSelectBuilder(BuilderState<E> state, RowMapping<E, R> rowMapping) {
        super(state);
        this.rowMapping = rowMapping;
    }

    @Override
    @SuppressWarnings("unchecked")
    final S next() {
        return (S) this;
    }

    final QuerySpec<E, R> finish(Paging page, Integer limit, Sort<E>[] sorts) {
        return buildSpec(getState(), rowMapping, page, limit, sorts);
    }

    static <E, R> QuerySpec<E, R> buildSpec(
            BuilderState<E> state, RowMapping<E, R> rowMapping, Paging page, Integer limit, Sort<E>[] sorts) {
        state.mutable();
        if (rowMapping == null) {
            throw StrictErrorCode.MS_Q_0007.illegalArgument("Select at least one projection field");
        }
        List<OrderSpec> order = resolveOrdering(state.getEntityType(), state.getMetadata(), page, sorts);
        QuerySpec<E, R> spec =
                QuerySpec.conditional(state.getEntityType(), rowMapping, state.getConditions(), order, page, limit);
        state.freeze();
        return spec;
    }

    static <E, R> QuerySpec<E, R> buildNoWhereSpec(
            BuilderState<E> state, RowMapping<E, R> rowMapping, Paging page, Integer limit, Sort<E>[] sorts) {
        state.mutable();
        if (rowMapping == null) {
            throw StrictErrorCode.MS_Q_0007.illegalArgument("Select at least one projection field");
        }
        List<OrderSpec> order = resolveOrdering(state.getEntityType(), state.getMetadata(), page, sorts);
        QuerySpec<E, R> spec = QuerySpec.unfiltered(state.getEntityType(), rowMapping, order, page, limit);
        state.freeze();
        return spec;
    }

    private static <E> List<OrderSpec> resolveOrdering(
            Class<E> entityType, EntityMetadata metadata, Paging page, Sort<E>[] sorts) {
        if (sorts == null) {
            throw StrictErrorCode.MS_Q_0003.illegalArgument("sorts must not be null");
        }
        List<OrderSpec> order = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Sort<E> sort : sorts) {
            if (sort == null) {
                throw StrictErrorCode.MS_Q_0003.illegalArgument("sort must not be null");
            }
            for (var getter : sort.getFields()) {
                String property = LambdaResolver.property(entityType, getter);
                metadata.requireField(property);
                if (!seen.add(property)) {
                    throw StrictErrorCode.MS_Q_0003.illegalArgument("Duplicate sort field: " + property);
                }
                OrderSpec.Direction direction = OrderSpec.Direction.DESC;
                if (sort.isAscending()) {
                    direction = OrderSpec.Direction.ASC;
                }
                order.add(new OrderSpec(property, direction));
            }
        }
        // Append missing key fields as tie-breakers and preserve explicitly requested directions.
        if (page == null) {
            return order;
        }
        String id = metadata.getId().getProperty();
        if (seen.add(id)) {
            order.add(new OrderSpec(id, OrderSpec.Direction.DESC));
        }
        var partition = metadata.getPartition();
        if (partition != null && seen.add(partition.getProperty())) {
            order.add(new OrderSpec(partition.getProperty(), OrderSpec.Direction.DESC));
        }
        return order;
    }

    /**
     * Builds a conditional single-row query capped at two rows so non-unique matches fail fast.
     *
     * @return immutable single-row query token
     */
    @SuppressWarnings("unchecked")
    public final OneSelect<E, R> one() {
        return new OneSelect<>(finish(null, null, (Sort<E>[]) new Sort<?>[0]));
    }

    /**
     * Builds a conditional list query capped at {@code limit} rows (1..2000).
     *
     * @param limit maximum number of rows to return (1..2000)
     * @param sorts optional ordering specifications
     * @return immutable bounded list query token
     */
    @SafeVarargs
    public final ListSelect<E, R> list(@Min(1) @Max(2000) int limit, @NotNull Sort<E>... sorts) {
        return new ListSelect<>(finish(null, limit, sorts));
    }

    /**
     * Builds a page request from validated {@link Paging} coordinates with stable key ordering
     * appended where needed.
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
        return new PageSelect<>(finish(paging, null, sorts));
    }
}
