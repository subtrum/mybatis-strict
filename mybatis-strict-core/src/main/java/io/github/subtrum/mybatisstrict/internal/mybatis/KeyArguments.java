package io.github.subtrum.mybatisstrict.internal.mybatis;

import io.github.subtrum.mybatisstrict.internal.error.StrictErrorCode;
import io.github.subtrum.mybatisstrict.internal.metadata.EntityMetadata;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.apache.ibatis.binding.MapperMethod.ParamMap;

/**
 * Normalizes MyBatis positional parameter binding across all key-based Mapper operations
 * (standard/partitioned x single/batch x select/delete) in one place.
 */
record KeyArguments(Object partitionKey, List<?> ids, Object deleteCondition) {
    static KeyArguments from(FrameworkOperation op, EntityMetadata meta, Object parameter) {
        boolean partitioned = meta.getPartition() != null;
        boolean deleteOp = isDelete(op);
        Object partitionKey = null;
        Object rawIds = parameter;
        Object deleteCondition = null;
        if (partitioned) {
            ParamMap<?> map = requireParamMap(op, parameter);
            partitionKey = map.get(MybatisConstants.PARAM_FIRST);
            rawIds = map.get(MybatisConstants.PARAM_SECOND);
            if (deleteOp) {
                deleteCondition = map.get(MybatisConstants.PARAM_THIRD);
            }
        } else if (deleteOp) {
            ParamMap<?> map = requireParamMap(op, parameter);
            rawIds = map.get(MybatisConstants.PARAM_FIRST);
            deleteCondition = map.get(MybatisConstants.PARAM_SECOND);
        }
        return new KeyArguments(partitionKey, extractIds(op, rawIds), deleteCondition);
    }

    Object toBatchParameter(FrameworkOperation op, EntityMetadata meta, List<?> batch) {
        boolean partitioned = meta.getPartition() != null;
        boolean deleteOp = isDelete(op);
        Set<Object> batchSet = new LinkedHashSet<>(batch);
        if (!partitioned && !deleteOp) {
            return batchSet;
        }
        ParamMap<Object> params = new ParamMap<>();
        if (partitioned) {
            params.put(MybatisConstants.PARAM_FIRST, partitionKey);
            params.put(MybatisConstants.PARAM_SECOND, batchSet);
            if (deleteOp) {
                params.put(MybatisConstants.PARAM_THIRD, deleteCondition);
            }
            return params;
        }
        params.put(MybatisConstants.PARAM_FIRST, batchSet);
        params.put(MybatisConstants.PARAM_SECOND, deleteCondition);
        return params;
    }

    private static boolean isDelete(FrameworkOperation op) {
        return op == FrameworkOperation.DELETE_BY_ID
                || op == FrameworkOperation.DELETE_BY_IDS_MAX_200
                || op == FrameworkOperation.DELETE_BY_IDS_SPLIT;
    }

    private static boolean isSingleKey(FrameworkOperation op) {
        return op == FrameworkOperation.SELECT_BY_ID
                || op == FrameworkOperation.SELECT_REQUIRED_BY_ID
                || op == FrameworkOperation.DELETE_BY_ID;
    }

    private static List<?> extractIds(FrameworkOperation op, Object rawIds) {
        if (isSingleKey(op)) {
            return List.of(rawIds);
        }
        if (!(rawIds instanceof Set<?> idSet)) {
            throw StrictErrorCode.MS_Q_0008.illegalArgument("Key collection must be a Set");
        }
        return new ArrayList<>(idSet);
    }

    private static ParamMap<?> requireParamMap(FrameworkOperation op, Object parameter) {
        if (!(parameter instanceof ParamMap<?> map)) {
            throw StrictErrorCode.MS_R_0009.illegalState("Expected MyBatis ParamMap for " + op.getMethodName());
        }
        return map;
    }
}
