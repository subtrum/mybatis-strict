package io.github.subtrum.mybatisstrict.internal.error;

/**
 * Centralized catalog of framework error and warning codes using the fixed 9-character format
 * {@code MS-<Stage>-<NNNN>} where {@code 0001..8999} denotes errors and {@code 9001..9999} denotes
 * warnings.
 */
public enum StrictErrorCode {
    // Stage B: Bootstrap (register(), before database schema inspection)
    MS_B_0001("MS-B-0001", Stage.BOOTSTRAP, Level.ERROR, "0.1.0", "-", "mybatis-strict startup validation failed"),
    MS_B_0002("MS-B-0002", Stage.BOOTSTRAP, Level.ERROR, "0.1.0", "-", "Invalid MyBatis Configuration or Environment"),
    MS_B_0003(
            "MS-B-0003",
            Stage.BOOTSTRAP,
            Level.ERROR,
            "0.1.0",
            "-",
            "Inconsistent IdGenerator or TransactionGuard on re-registration"),
    MS_B_0004("MS-B-0004", Stage.BOOTSTRAP, Level.ERROR, "0.1.0", "-", "Unsupported or conflicting SQL dialect"),
    MS_B_0005("MS-B-0005", Stage.BOOTSTRAP, Level.ERROR, "0.1.0", "-", "Invalid @DbTable entity class declaration"),
    MS_B_0006(
            "MS-B-0006",
            Stage.BOOTSTRAP,
            Level.ERROR,
            "0.1.0",
            "-",
            "Invalid entity field modifier, naming, or accessor"),
    MS_B_0007("MS-B-0007", Stage.BOOTSTRAP, Level.ERROR, "0.1.0", "-", "Invalid @DbId or @DbPartitionKey declaration"),
    MS_B_0008(
            "MS-B-0008",
            Stage.BOOTSTRAP,
            Level.ERROR,
            "0.1.0",
            "-",
            "Invalid @Db* column type annotation or Java type mismatch"),
    MS_B_0009("MS-B-0009", Stage.BOOTSTRAP, Level.ERROR, "0.1.0", "-", "Missing or incompatible MyBatis TypeHandler"),
    MS_B_0010(
            "MS-B-0010",
            Stage.BOOTSTRAP,
            Level.ERROR,
            "0.1.0",
            "-",
            "Unsupported Jakarta constraint or incompatible target type"),
    MS_B_0011(
            "MS-B-0011",
            Stage.BOOTSTRAP,
            Level.ERROR,
            "0.1.0",
            "-",
            "Invalid Mapper interface contract, generics, method, or parameter"),
    MS_B_0012(
            "MS-B-0012",
            Stage.BOOTSTRAP,
            Level.ERROR,
            "0.1.0",
            "-",
            "Invalid XML statement binding or automatic pagination declaration"),
    MS_B_0013(
            "MS-B-0013",
            Stage.BOOTSTRAP,
            Level.ERROR,
            "0.1.0",
            "-",
            "Invalid generator, dialect SQL, or internal registry initialization"),
    MS_B_0014(
            "MS-B-0014", Stage.BOOTSTRAP, Level.ERROR, "0.1.0", "-", "Invalid projection model or mapping definition"),

    // Stage S: Schema (validate(), live database metadata inspection)
    MS_S_0001("MS-S-0001", Stage.SCHEMA, Level.ERROR, "0.1.0", "-", "Cannot inspect database schema metadata"),
    MS_S_0002(
            "MS-S-0002",
            Stage.SCHEMA,
            Level.ERROR,
            "0.1.0",
            "-",
            "Table not found in database or active schema search path"),
    MS_S_0003("MS-S-0003", Stage.SCHEMA, Level.ERROR, "0.1.0", "-", "Mapped column not found in database table"),
    MS_S_0004(
            "MS-S-0004",
            Stage.SCHEMA,
            Level.ERROR,
            "0.1.0",
            "-",
            "Unmapped NOT NULL database column without default or generated value"),
    MS_S_0005(
            "MS-S-0005",
            Stage.SCHEMA,
            Level.ERROR,
            "0.1.0",
            "-",
            "Missing valid non-partial PRIMARY KEY or UNIQUE index covering entity key"),
    MS_S_0006(
            "MS-S-0006",
            Stage.SCHEMA,
            Level.ERROR,
            "0.1.0",
            "-",
            "@DbId strategy conflicts with database auto-increment or sequence state"),
    MS_S_0007(
            "MS-S-0007",
            Stage.SCHEMA,
            Level.ERROR,
            "0.1.0",
            "-",
            "Column nullability disagrees between annotation and database"),
    MS_S_0008(
            "MS-S-0008",
            Stage.SCHEMA,
            Level.ERROR,
            "0.1.0",
            "-",
            "dbDefault or readOnly column cannot be populated by database"),
    MS_S_0009(
            "MS-S-0009",
            Stage.SCHEMA,
            Level.ERROR,
            "0.1.0",
            "-",
            "Column SQL type incompatible or capacity/precision narrower than annotation"),
    MS_S_9001("MS-S-9001", Stage.SCHEMA, Level.WARN, "0.1.0", "-", "Forward-compatible database schema drift detected"),
    MS_S_9002(
            "MS-S-9002",
            Stage.SCHEMA,
            Level.WARN,
            "0.1.0",
            "-",
            "Failed to read PostgreSQL current_schemas; fell back to connection schema"),

    // Stage Q: Query / Input (Wrapper and Mapper entry before SQL execution)
    MS_Q_0001(
            "MS-Q-0001",
            Stage.QUERY,
            Level.ERROR,
            "0.1.0",
            "-",
            "Invalid JavaBean getter method reference or unknown entity property"),
    MS_Q_0002("MS-Q-0002", Stage.QUERY, Level.ERROR, "0.1.0", "-", "Wrapper builder already built and frozen"),
    MS_Q_0003(
            "MS-Q-0003", Stage.QUERY, Level.ERROR, "0.1.0", "-", "Invalid query, update, or sort request construction"),
    MS_Q_0004(
            "MS-Q-0004",
            Stage.QUERY,
            Level.ERROR,
            "0.1.0",
            "-",
            "Invalid predicate operand, range, or operator column type"),
    MS_Q_0005("MS-Q-0005", Stage.QUERY, Level.ERROR, "0.1.0", "-", "Invalid update assignment or expected row count"),
    MS_Q_0006(
            "MS-Q-0006",
            Stage.QUERY,
            Level.ERROR,
            "0.1.0",
            "-",
            "Partitioned query or update missing required partition key predicate"),
    MS_Q_0007(
            "MS-Q-0007",
            Stage.QUERY,
            Level.ERROR,
            "0.1.0",
            "-",
            "Invalid partial projection declaration or access to unselected field"),
    MS_Q_0008(
            "MS-Q-0008",
            Stage.QUERY,
            Level.ERROR,
            "0.1.0",
            "-",
            "Mapper or pagination input violates nullability, size, or boundary constraint"),
    MS_Q_0009(
            "MS-Q-0009",
            Stage.QUERY,
            Level.ERROR,
            "0.1.0",
            "-",
            "Insert entity field violates ID, readOnly, partition key, or non-null rule"),

    // Stage R: Runtime (SQL execution, transactions, ID generation, result validation)
    MS_R_0001("MS-R-0001", Stage.RUNTIME, Level.ERROR, "0.1.0", "-", "Required single-row query matched no record"),
    MS_R_0002(
            "MS-R-0002",
            Stage.RUNTIME,
            Level.ERROR,
            "0.1.0",
            "-",
            "JDBC affected row count does not match expectation"),
    MS_R_0003(
            "MS-R-0003",
            Stage.RUNTIME,
            Level.ERROR,
            "0.1.0",
            "-",
            "Write operation requires an active caller-managed transaction"),
    MS_R_0004(
            "MS-R-0004",
            Stage.RUNTIME,
            Level.ERROR,
            "0.1.0",
            "-",
            "Write operation is forbidden under ExecutorType.BATCH"),
    MS_R_0005(
            "MS-R-0005", Stage.RUNTIME, Level.ERROR, "0.1.0", "-", "Query returned more rows than allowed by contract"),
    MS_R_0006(
            "MS-R-0006",
            Stage.RUNTIME,
            Level.ERROR,
            "0.1.0",
            "-",
            "Returned row violates entity Jakarta validation constraint"),
    MS_R_0007(
            "MS-R-0007",
            Stage.RUNTIME,
            Level.ERROR,
            "0.1.0",
            "-",
            "Database did not populate expected auto-generated ID"),
    MS_R_0008(
            "MS-R-0008",
            Stage.RUNTIME,
            Level.ERROR,
            "0.1.0",
            "-",
            "Snowflake ID generator clock rollback, wait timeout, or epoch overflow"),
    MS_R_0009("MS-R-0009", Stage.RUNTIME, Level.ERROR, "0.1.0", "-", "Unexpected runtime framework execution state");

    private final String code;
    private final Stage stage;
    private final Level level;
    private final String since;
    private final String removedIn;
    private final String template;

    StrictErrorCode(String code, Stage stage, Level level, String since, String removedIn, String template) {
        this.code = code;
        this.stage = stage;
        this.level = level;
        this.since = since;
        this.removedIn = removedIn;
        this.template = template;
    }

    public String getCode() {
        return code;
    }

    public Stage getStage() {
        return stage;
    }

    public Level getLevel() {
        return level;
    }

    public String getSince() {
        return since;
    }

    public String getRemovedIn() {
        return removedIn;
    }

    public String getTemplate() {
        return template;
    }

    /** Formats a diagnostic message with the standard {@code [MS-X-NNNN] } prefix. */
    public String format(String detail) {
        return "[" + code + "] " + detail;
    }

    /** Creates an {@link IllegalArgumentException} prefixed with this error code. */
    public IllegalArgumentException illegalArgument(String detail) {
        return new IllegalArgumentException(format(detail));
    }

    /** Creates an {@link IllegalArgumentException} with cause, prefixed with this error code. */
    public IllegalArgumentException illegalArgument(String detail, Throwable cause) {
        return new IllegalArgumentException(format(detail), cause);
    }

    /** Creates an {@link IllegalStateException} prefixed with this error code. */
    public IllegalStateException illegalState(String detail) {
        return new IllegalStateException(format(detail));
    }

    /** Creates an {@link IllegalStateException} with cause, prefixed with this error code. */
    public IllegalStateException illegalState(String detail, Throwable cause) {
        return new IllegalStateException(format(detail), cause);
    }

    /** Lifecycle stage encoded in the error code prefix. */
    public enum Stage {
        BOOTSTRAP("B"),
        SCHEMA("S"),
        QUERY("Q"),
        RUNTIME("R");

        private final String symbol;

        Stage(String symbol) {
            this.symbol = symbol;
        }

        public String getSymbol() {
            return symbol;
        }
    }

    /** Severity encoded by code number range ({@code 0001..8999} vs {@code 9001..9999}). */
    public enum Level {
        ERROR,
        WARN
    }
}
