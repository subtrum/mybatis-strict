package io.github.subtrum.mybatisstrict.internal.mybatis;

/** Shared package-private constants for generated MyBatis statements, parameter names, and batch limits. */
final class MybatisConstants {
    static final int MAX_BATCH_SIZE = 200;

    static final String PARAM_FIRST = "param1";
    static final String PARAM_SECOND = "param2";
    static final String PARAM_THIRD = "param3";
    static final String PARAM_COLLECTION = "collection";

    static final String STRICT_PARAM_PREFIX = "_strict_p";
    static final String PAGE_PARAM_PREFIX = "_strict_page_";

    static final String SUFFIX_INSERT = ":insert";
    static final String SUFFIX_KEYS = ":keys";
    static final String SUFFIX_COUNT = ":count";
    static final String SUFFIX_AGGREGATE = ":aggregate";
    static final String SUFFIX_PROJECTION = ":projection:";
    static final String SUFFIX_TOTAL = ":total";
    static final String SUFFIX_PAGE = ":page";
    static final String SUFFIX_ELEMENT = ":element";

    private MybatisConstants() {}
}
