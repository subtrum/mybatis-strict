package io.github.subtrum.mybatisstrict.internal.query;

import io.github.subtrum.mybatisstrict.internal.error.StrictErrorCode;
import io.github.subtrum.mybatisstrict.internal.metadata.EntityMetadata;
import java.util.List;

public final class PartitionPolicy {
    private PartitionPolicy() {}

    public static void requirePartition(EntityMetadata meta, List<Condition> conditions) {
        var partition = meta.getPartition();
        if (partition == null) {
            return;
        }
        String property = partition.getProperty();
        for (Condition condition : conditions) {
            if (!condition.getProperty().equals(property)) {
                continue;
            }
            Condition.Operator operator = condition.getOperator();
            if (operator == Condition.Operator.EQ || operator == Condition.Operator.IN) {
                return;
            }
        }
        throw StrictErrorCode.MS_Q_0006.illegalArgument("Missing partition-key eq/in condition: " + property);
    }
}
