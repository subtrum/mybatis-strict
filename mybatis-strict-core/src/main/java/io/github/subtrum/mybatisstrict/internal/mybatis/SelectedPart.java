package io.github.subtrum.mybatisstrict.internal.mybatis;

import io.github.subtrum.mybatisstrict.internal.error.StrictErrorCode;
import io.github.subtrum.mybatisstrict.internal.lambda.LambdaResolver;
import io.github.subtrum.mybatisstrict.wrapper.Getter;
import io.github.subtrum.mybatisstrict.wrapper.Part;
import jakarta.annotation.Nullable;
import jakarta.validation.constraints.NotNull;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** Internal implementation of {@link Part} created only by framework projection queries. */
final class SelectedPart<E> implements Part<E> {
    private final Class<E> entity;
    private final Map<String, Object> values;

    SelectedPart(Class<E> entity, Map<String, Object> values) {
        if (entity == null) {
            throw StrictErrorCode.MS_Q_0007.illegalArgument("entity must not be null");
        }
        if (values == null) {
            throw StrictErrorCode.MS_Q_0007.illegalArgument("values must not be null");
        }
        this.entity = entity;
        this.values = Collections.unmodifiableMap(new LinkedHashMap<>(values));
    }

    @Override
    @SuppressWarnings("unchecked")
    public <V> @Nullable V get(@NotNull Getter<E, V> getter) {
        String property = LambdaResolver.property(entity, getter);
        if (!values.containsKey(property)) {
            throw StrictErrorCode.MS_Q_0007.illegalArgument("Field was not selected: " + property);
        }
        return (V) values.get(property);
    }

    @Override
    public <V> @NotNull V getRequired(@NotNull Getter<E, V> getter) {
        V value = get(getter);
        if (value == null) {
            String property = LambdaResolver.property(entity, getter);
            throw StrictErrorCode.MS_Q_0007.illegalArgument("Selected field is null: " + property);
        }
        return value;
    }
}
