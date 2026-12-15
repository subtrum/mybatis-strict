package io.github.subtrum.mybatisstrict.wrapper;

import io.github.subtrum.mybatisstrict.internal.query.UpdateSpec;
import jakarta.validation.constraints.Min;
import java.util.Map;

/**
 * Conditional update builder obtained after adding at least one {@code WHERE} predicate to
 * {@link AssignedUpdateBuilder}.
 *
 * <p>Additional predicates may be chained, and {@link #expect(int)} or {@link #expectOne()} freezes
 * the builder into an immutable {@link ExpectedUpdate}. Further {@code SET} assignments cannot be
 * added once {@code WHERE} predicates have begun.
 *
 * @param <E> persistent entity type annotated with {@code @DbTable}
 */
public final class ConditionalUpdateBuilder<E> extends AbstractConditions<E, ConditionalUpdateBuilder<E>> {
    private final Map<String, Object> assignments;

    ConditionalUpdateBuilder(BuilderState<E> state, Map<String, Object> assignments) {
        super(state);
        this.assignments = assignments;
    }

    @Override
    ConditionalUpdateBuilder<E> next() {
        return this;
    }

    /**
     * Freezes the builder with a positive expected JDBC row count. The mapper executes the update.
     *
     * @param expectedRows positive expected affected row count
     * @return immutable update request token
     */
    public ExpectedUpdate<E> expect(@Min(1) int expectedRows) {
        mutable();
        var spec = new UpdateSpec<>(getEntityType(), getConditions(), assignments, expectedRows);
        freeze();
        return new ExpectedUpdate<>(spec);
    }

    /**
     * Shorthand for {@link #expect(int) expect(1)} asserting that exactly one row is updated.
     *
     * @return immutable single-row update request token
     */
    public ExpectedUpdate<E> expectOne() {
        return expect(1);
    }
}
