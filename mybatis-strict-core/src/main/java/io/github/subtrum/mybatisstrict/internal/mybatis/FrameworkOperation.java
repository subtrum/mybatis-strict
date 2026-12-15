package io.github.subtrum.mybatisstrict.internal.mybatis;

import io.github.subtrum.mybatisstrict.internal.error.StrictErrorCode;
import java.util.HashMap;
import java.util.Map;
import org.apache.ibatis.mapping.SqlCommandType;

/** Typed registry of all framework-generated Mapper operations, eliminating string dispatch. */
enum FrameworkOperation {
    SELECT_ONE_BY("selectOneBy", SqlCommandType.SELECT, null),
    SELECT_REQUIRED_ONE_BY("selectRequiredOneBy", SqlCommandType.SELECT, null),
    SELECT_LIST_BY("selectListBy", SqlCommandType.SELECT, null),
    SELECT_PAGE_BY("selectPageBy", SqlCommandType.SELECT, null),
    EXISTS_BY("existsBy", SqlCommandType.SELECT, null),
    COUNT_BY("countBy", SqlCommandType.SELECT, null),
    INSERT("insert", SqlCommandType.INSERT, null),
    INSERT_LIST_MAX_200("insertListMax200", SqlCommandType.INSERT, null),
    INSERT_LIST_SPLIT("insertListSplit", SqlCommandType.INSERT, INSERT_LIST_MAX_200),
    UPDATE_BY("updateBy", SqlCommandType.UPDATE, null),
    SELECT_BY_ID("selectById", SqlCommandType.SELECT, null),
    SELECT_REQUIRED_BY_ID("selectRequiredById", SqlCommandType.SELECT, null),
    SELECT_BY_IDS_MAX_200("selectByIdsMax200", SqlCommandType.SELECT, null),
    SELECT_BY_IDS_SPLIT("selectByIdsSplit", SqlCommandType.SELECT, SELECT_BY_IDS_MAX_200),
    DELETE_BY_ID("deleteById", SqlCommandType.DELETE, null),
    DELETE_BY_IDS_MAX_200("deleteByIdsMax200", SqlCommandType.DELETE, null),
    DELETE_BY_IDS_SPLIT("deleteByIdsSplit", SqlCommandType.DELETE, DELETE_BY_IDS_MAX_200);

    private static final Map<String, FrameworkOperation> BY_METHOD_NAME;

    static {
        Map<String, FrameworkOperation> map = new HashMap<>();
        for (FrameworkOperation operation : values()) {
            map.put(operation.methodName, operation);
        }
        BY_METHOD_NAME = Map.copyOf(map);
    }

    private final String methodName;
    private final SqlCommandType commandType;
    private final FrameworkOperation batchTarget;

    FrameworkOperation(String methodName, SqlCommandType commandType, FrameworkOperation batchTarget) {
        this.methodName = methodName;
        this.commandType = commandType;
        this.batchTarget = batchTarget;
    }

    static FrameworkOperation fromMethodName(String methodName) {
        FrameworkOperation operation = BY_METHOD_NAME.get(methodName);
        if (operation == null) {
            throw StrictErrorCode.MS_R_0009.illegalState("Unsupported framework operation: " + methodName);
        }
        return operation;
    }

    String getMethodName() {
        return methodName;
    }

    SqlCommandType getCommandType() {
        return commandType;
    }

    FrameworkOperation getBatchTarget() {
        if (batchTarget == null) {
            throw StrictErrorCode.MS_R_0009.illegalState("Not a split operation: " + methodName);
        }
        return batchTarget;
    }
}
