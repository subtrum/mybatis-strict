# MyBatis Strict

[简体中文](README.md) | English | [Documentation](https://subtrum.github.io/en/mybatis-strict/) | [Contract](docs/contract.md)

`mybatis-strict` is a MyBatis 3.6 extension built for single-table CRUD and end-to-end strict validation. The name comes from JavaScript's `'use strict'`. Unlike mainstream persistence frameworks that chase maximum flexibility and kitchen-sink feature sets, `mybatis-strict` is deliberately minimal, opinionated, and **small by design**.

It distills years of database engineering habits along with the kind of SQL guardrails enforced by platforms like Alibaba Cloud DMS. Risks that used to surface only in code review, DBA approval, or production incidents get pushed as far left as possible: instead of relying on developer discipline, the framework enforces the baseline for you.

For AI-assisted development, `mybatis-strict` fixes single-table operations to one consistent style and brings core database DDL constraints directly into Java source code. If a single-table query, write, or schema contract is wrong, it fails fast at compile time, startup, or in unit tests—so AI can read the conventions straight from code, produce higher-quality output, and cut down manual review effort.

- **Runtime Baseline**: JDK 17+ / MyBatis 3.6
- **Integration**: Spring Boot 3.5 / 4.2 Starters recommended
- **Database Support**: CI covers **MySQL 8.4** and **PostgreSQL 17**; **OceanBase 4.3.5** (MySQL mode) is verified separately, other wire-compatible engines reuse the matching dialect, and **H2** is supported for local unit tests
- **License**: MIT + NO CLAUDE License (MITNC-1.0)
- **Documentation**: [https://subtrum.github.io/en/mybatis-strict/](https://subtrum.github.io/en/mybatis-strict/)

## Why Build This?

`mybatis-strict` was created to address four recurring problems in mainstream open-source persistence frameworks under team collaboration and AI-assisted development:

1. **Too many legal styles lead to rapid drift**: The same single-table query can be written with `@Select` annotations, XML, string-based wrappers, or chained wrappers; across developers and AI sessions, a single codebase quickly fragments.
2. **No hard guardrails on high-risk operations**: Unbounded full-table scans, empty-filter updates/deletes, ignored affected row counts, and non-transactional writes all pass unit tests with three rows and fail only under production load.
3. **Schema contracts stay hidden outside the source code**: Plain entity classes do not express `NOT NULL`, column widths, precision, DB defaults, or read-only columns—and partial-column queries still return half-populated entities—forcing humans and AI into walls of defensive null checks.
4. **Code-to-database drift goes unnoticed until runtime**: Missing columns, narrower DB types, nullability mismatches, or forgotten partition keys never fail at startup and only surface in production when that query runs.

## Where the Strictness Lives

`mybatis-strict` splits enforcement across **compile time, startup time, and runtime**: anything the compiler can block never waits for startup, and anything startup can verify never reaches production.

### 1. Compile Time: Narrow APIs, Contracts in Code

- **One minimal, canonical style**: Inserts and primary-key lookups go straight through `Mapper`; conditional operations use strongly typed Lambda `Wrapper` builders that block unconditioned table-wide updates/deletes and raw SQL string concatenation at compile time. Complex SQL belongs in Mapper XML (`@Select` / `@Update` SQL annotations are forbidden).
- **Clear model and table boundaries**: Strict separation between full table entities (`Entity`), read-only projection rows (`Row`), and dynamic partial-column views (`Part<E>`), plus separate `IdMapper<E>` and `PartitionMapper<E, P>` hierarchies so partition keys are enforced in method signatures.
- **Explicit schema and nullability contracts**: 9 typed `@Db*` column annotations encode types, lengths, precision, nullability, defaults, and read-only flags in Java source code; single-row lookups pair `@Nullable select*` with `@NotNull selectRequired*` so humans, IDEs, and AI read the exact contract.

### 2. Startup Time: Verify Code Contracts and Reconcile Live Schema

- **Full static contract audit**: On startup, the framework checks every entity mapping, Mapper interface signature, parameter constraint, and XML binding, blocking invalid definitions immediately.
- **Live database schema reconciliation**: Connects to the real database and compares metadata column by column—checking table/column existence, type and capacity compatibility, nullability, primary-key strategy, and DB defaults for `dbDefault` / `readOnly` columns before the app finishes booting.

### 3. Runtime: Hard Guardrails on Every Read and Write

- **Request bounds and sanity checks**: Rejects invalid inputs, inverted `BETWEEN` ranges, mismatched column operators, and oversized queries or batches before SQL runs (`list` caps at `2000`, single-batch key lookups and writes cap at `200`, larger batches explicitly use `*Split`). Reading an unselected column from `Part<E>` throws `[MS-Q-0007]`.
- **Transactions, row-count assertions, and result validation**: Every write (including hand-written XML writes) requires an active caller transaction; built-in writes return `void` and assert exact JDBC affected row counts (`UnexpectedRowCountException` `[MS-R-0002]` on mismatch so the outer transaction rolls back). Rows returned by built-in queries are checked against Jakarta Validation annotations, and all framework exceptions carry structured `[MS-X-NNNN]` error codes.

## Support Matrix & Prerequisites

`mybatis-strict` provides no configuration switches to disable its guardrails. If your existing schema or conventions conflict with the rules below, this library is not a fit (see [Support & Limitations](https://subtrum.github.io/en/mybatis-strict/why/boundaries) for full boundaries):

| Database | Status | Notes |
| :--- | :---: | :--- |
| MySQL | Native | CI covers 8.4 |
| PostgreSQL | Native | CI covers 17 |
| OceanBase (MySQL mode) | Protocol-Compatible | Verified on 4.3.5 (MySQL dialect; supports `PartitionMapper`) |
| PolarDB / TiDB | Protocol-Compatible | Reuses matching MySQL / PostgreSQL dialect |
| H2 | Native | Local unit tests only |

**Four non-negotiable prerequisites:**

1. **Ordered `Long` primary keys**: Built-in Snowflake IDs by default (replaceable via the `IdGenerator` SPI) or `IdStrategy.AUTO`. UUIDs, string keys, and arbitrary composite keys are unsupported (partitioned tables use `@DbPartitionKey` + `Long` ID).
2. **`Wrapper` + XML only**: SQL annotations are rejected at startup and `ExecutorType.BATCH` is blocked at runtime. Do not mix plain MyBatis or MyBatis-Plus Mappers on the same `SqlSessionFactory`.
3. **Caller-managed transactions & exact row counts**: No framework-managed commits/rollbacks, logical-delete plugins, tenant SQL rewriting, or dynamic multi-datasource routing.
4. **Database reachability at startup**: Live schema reconciliation runs on boot; unreachable databases or incompatible schemas fail startup fast.

## Quick Start (Spring Boot)

### 1. Add Dependencies

Import the BOM and pick the starter for your Spring Boot baseline (`mybatis-strict-spring-boot3-starter` for 3.5.x, `mybatis-strict-spring-boot4-starter` for 4.2.x):

```xml
<dependencyManagement>
  <dependencies>
    <dependency>
      <groupId>io.github.subtrum</groupId>
      <artifactId>mybatis-strict-bom</artifactId>
      <version>0.1.0</version>
      <type>pom</type>
      <scope>import</scope>
    </dependency>
  </dependencies>
</dependencyManagement>

<dependencies>
  <dependency>
    <groupId>io.github.subtrum</groupId>
    <artifactId>mybatis-strict-spring-boot4-starter</artifactId>
  </dependency>
</dependencies>
```

### 2. Define Entities & Mappers

```java
@DbTable("users")
public class UserEntity {
    @DbId // Ordered Long PK, Snowflake by default; use @DbId(IdStrategy.AUTO) for DB auto-increment
    private Long id;

    @DbString(value = 64, column = "display_name") // VARCHAR(64) with explicit column name; NOT NULL by default
    @NotBlank // Checked automatically on rows returned by framework-generated queries
    private String userName;

    @DbInt(dbDefault = true) // INT, NOT NULL; null on insert emits SQL DEFAULT, setNull forbidden on update
    private Integer status;

    @DbDecimal(precision = 18, scale = 2, dbDefault = true)
    private BigDecimal balance;

    @DbBool(dbDefault = true)
    private Boolean active;

    @DbJson(nullable = true) // JSON/JSONB column, explicitly nullable
    private String profileJson;

    @DbTime(readOnly = true) // DB-generated read-only timestamp: must be null on insert, forbidden on update
    private Instant createdAt;
    // Accessible no-arg constructor + standard JavaBean getters and setters
}

@Mapper
public interface UserMapper extends IdMapper<UserEntity> {}
```

For partitioned tables, annotate the partition key with `@DbPartitionKey` and extend `PartitionMapper<E, P>`:

```java
@DbTable("orders")
public class OrderEntity {
    @DbId
    private Long id;

    @DbPartitionKey // Required non-null partition key; forbids dbDefault, readOnly, and updates
    @DbString(32)
    private String tenantId;

    @DbDecimal(precision = 18, scale = 2)
    private BigDecimal amount;

    @DbTime(readOnly = true)
    private Instant createdAt;
    // Accessible no-arg constructor + standard JavaBean getters and setters
}

@Mapper // Key lookups and deletes require both keys, e.g. selectById(tenantId, id)
public interface OrderMapper extends PartitionMapper<OrderEntity, String> {}
```

### 3. Core CRUD Examples

```java
// Single-row lookup: selectOneBy returns @Nullable; selectRequiredOneBy throws RecordNotFoundException [MS-R-0001]
var userQuery = Wrapper.ofSelect(UserEntity.class)
    .eq(UserEntity::getId, id)
    .eq(UserEntity::getActive, true)
    .one();
UserEntity user = userMapper.selectRequiredOneBy(userQuery);

// Conditional list (explicit limit 1..2000; unfiltered non-partitioned scans require explicit .noWhere())
var listQuery = Wrapper.ofSelect(UserEntity.class)
    .eq(UserEntity::getStatus, 1)
    .likePrefix(UserEntity::getUserName, "sub") // Index-friendly prefix match only
    .list(200, Sort.desc(UserEntity::getId));
List<UserEntity> activeUsers = userMapper.selectListBy(listQuery);

// Row projection + stable pagination (key tie-breakers appended automatically)
var pageQuery = Wrapper.ofSelect(UserEntity.class, UserSummaryRow.class)
    .eq(UserEntity::getStatus, 1)
    .page(Paging.of(1, 20), Sort.desc(UserEntity::getCreatedAt));
Page<UserSummaryRow> page = userMapper.selectPageBy(pageQuery);

// Dynamic partial projection: reading an unselected field throws [MS-Q-0007]
var partQuery = Wrapper.ofPartSelect(UserEntity.class)
    .select(UserEntity::getUserName, UserEntity::getStatus)
    .eq(UserEntity::getId, id)
    .one();
Part<UserEntity> part = userMapper.selectRequiredOneBy(partQuery);
String userName = part.getRequired(UserEntity::getUserName);
```

```java
@Transactional(rollbackFor = Exception.class)
public void writeExample(UserEntity user, List<UserEntity> batch, Long id, Long inactiveUserId) {
    // 1. Insert (id must be null before insert; use *Split for > 200 rows in one transaction)
    userMapper.insert(user);
    userMapper.insertListSplit(batch);

    // 2. Update (compile-time SET -> WHERE -> expect order; mismatch throws UnexpectedRowCountException [MS-R-0002])
    var updateOne = Wrapper.ofUpdate(UserEntity.class)
        .set(UserEntity::getStatus, 2)
        .set(UserEntity::getActive, true)
        .eq(UserEntity::getId, id)
        .eq(UserEntity::getStatus, 1)
        .expectOne();
    userMapper.updateBy(updateOne);

    // 3. Key-bound delete (no unkeyed DeleteWrapper: key + DeleteCondition, or explicit .keyOnly())
    DeleteCondition<UserEntity> inactiveGuard = Wrapper.ofDelete(UserEntity.class)
        .eq(UserEntity::getActive, false)
        .build();
    userMapper.deleteById(inactiveUserId, inactiveGuard);
}
```

> At the Mapper boundary, runtime contract exceptions are wrapped in `PersistenceException` by MyBatis and `MyBatisSystemException` by Spring. Use `StrictExceptions.find(ex, ...)` and `StrictExceptions.errorCode(ex)` to inspect the semantic exception and error code (see [docs/error-codes.md](docs/error-codes.md)).

### 4. Run the Sample App

This repository includes a runnable Spring Boot 4 sample module [mybatis-strict-sample](mybatis-strict-sample) (requires JDK 17+ and Maven 3.9+):

1. Initialize the tables using `mybatis-strict-sample/src/main/resources/schema-mysql.sql` (or `schema-postgresql.sql`).
2. Package and run from the repository root:

```sh
mvn -pl mybatis-strict-sample -am package -DskipTests

STRICT_JDBC_URL='jdbc:mysql://127.0.0.1:3306/demo?useSSL=false&allowPublicKeyRetrieval=true' \
STRICT_JDBC_USER='demo_user' \
STRICT_JDBC_PASSWORD='your_password' \
java -jar mybatis-strict-sample/target/mybatis-strict-sample-0.1.0.jar
```

## AI Integration & Documentation

### Install the Official Skill

When using Cursor, Claude Code, Codex, or other AI coding agents, install the official skill (or feed [llms.txt](llms.txt) directly):

```sh
npx skills add subtrum/mybatis-strict
npx skills update
```

### Further Reading

- **Documentation Site**: [Overview](https://subtrum.github.io/en/mybatis-strict/) · [Spring Boot Quick Start](https://subtrum.github.io/en/mybatis-strict/getting-started/spring-boot) · [Entities](https://subtrum.github.io/en/mybatis-strict/guide/entity-annotations) · [Wrapper & Projections](https://subtrum.github.io/en/mybatis-strict/guide/query-and-projection) · [Partitioned Tables](https://subtrum.github.io/en/mybatis-strict/guide/partition-table) · [Error Codes](https://subtrum.github.io/en/mybatis-strict/reference/error-codes) · [AI Collaboration](https://subtrum.github.io/en/mybatis-strict/ai/overview)
- **Repository Specs (zh-CN)**: [Contract](docs/contract.md) · [Architecture](docs/architecture.md) · [Error Codes](docs/error-codes.md) · [Testing](docs/testing.md)

## Building & License

Runtime baseline is **JDK 17+**. Full builds (including Spotless formatting checks) require **JDK 21+** and **Maven 3.9+**.

```sh
# Fast in-memory H2 contract suite (no external database required)
mvn test -Pfast-tests
```

For contributing, see [AGENTS.md](AGENTS.md) and [CONTRIBUTING.md](CONTRIBUTING.md).

Licensed under the MIT + NO CLAUDE License (MITNC-1.0). See [LICENSE](LICENSE).
