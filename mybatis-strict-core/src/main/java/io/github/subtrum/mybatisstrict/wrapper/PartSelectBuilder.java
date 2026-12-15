package io.github.subtrum.mybatisstrict.wrapper;

import io.github.subtrum.mybatisstrict.internal.error.StrictErrorCode;
import io.github.subtrum.mybatisstrict.internal.query.RowMapping;
import jakarta.validation.constraints.NotEmpty;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Entry builder for {@link Part} dynamic partial projections returned by
 * {@link Wrapper#ofPartSelect(Class)}. Enforces calling {@link #select(Getter[])} before adding
 * predicates.
 *
 * @param <E> persistent entity type annotated with {@code @DbTable}
 */
public final class PartSelectBuilder<E> {
    private final BuilderState<E> state;
    private boolean selected;

    PartSelectBuilder(Class<E> type) {
        this.state = new BuilderState<>(type);
    }

    /**
     * Specifies the non-empty set of entity columns to include in each returned {@link Part} row.
     *
     * @param fields entity getter references for the columns to project
     * @return unfiltered projection query builder requiring at least one predicate
     */
    @SafeVarargs
    public final RowSelectBuilder<E, Part<E>> select(@NotEmpty Getter<E, ?>... fields) {
        state.mutable();
        if (fields == null) {
            throw StrictErrorCode.MS_Q_0007.illegalArgument("fields must not be null");
        }
        if (fields.length == 0) {
            throw StrictErrorCode.MS_Q_0007.illegalArgument("Projection cannot be empty");
        }
        if (selected) {
            throw StrictErrorCode.MS_Q_0007.illegalArgument("Projection already specified");
        }
        Set<String> properties = new LinkedHashSet<>();
        for (var getter : fields) {
            if (!properties.add(state.field(getter).getProperty())) {
                throw StrictErrorCode.MS_Q_0007.illegalArgument("Duplicate selected field");
            }
        }
        selected = true;
        @SuppressWarnings("unchecked")
        Class<Part<E>> partType = (Class<Part<E>>) (Class<?>) Part.class;
        RowMapping<E, Part<E>> rowMapping =
                new RowMapping<>(state.getEntityType(), partType, RowMapping.Mode.PART, List.copyOf(properties));
        return new RowSelectBuilder<>(state, rowMapping);
    }
}
