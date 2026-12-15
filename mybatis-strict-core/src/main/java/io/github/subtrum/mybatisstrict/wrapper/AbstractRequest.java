package io.github.subtrum.mybatisstrict.wrapper;

import io.github.subtrum.mybatisstrict.internal.error.StrictErrorCode;
import java.util.Objects;

/** Package-private base class for sealed immutable wrapper request tokens. */
abstract class AbstractRequest<P> {
    private final P payload;
    private final String payloadName;

    AbstractRequest(P payload, String payloadName) {
        if (payload == null) {
            throw StrictErrorCode.MS_Q_0003.illegalArgument(payloadName + " must not be null");
        }
        this.payload = payload;
        this.payloadName = payloadName;
    }

    final P payload() {
        return payload;
    }

    @Override
    public final boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (other == null || getClass() != other.getClass()) {
            return false;
        }
        AbstractRequest<?> that = (AbstractRequest<?>) other;
        return Objects.equals(payload, that.payload);
    }

    @Override
    public final int hashCode() {
        return Objects.hash(payload);
    }

    @Override
    public final String toString() {
        return getClass().getSimpleName() + "[" + payloadName + "=" + payload + "]";
    }
}
