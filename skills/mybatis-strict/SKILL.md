---
name: mybatis-strict
description: Write correct, idiomatic Java code using MyBatis Strict (io.github.subtrum:mybatis-strict). Use whenever creating or modifying entities (@DbTable/@DbId/@DbPartitionKey/@DbString/@DbInt/@DbDecimal/@DbTime/...), Mappers (IdMapper/PartitionMapper), Wrapper queries/updates, Part/Row projections, XML automatic paging (@Param("_page") Paging), Spring Boot 3/4 configuration, or native MyBatis Strict setup.
---

# MyBatis Strict Coding Guide

**MyBatis Strict** (`io.github.subtrum:mybatis-strict`, root package `io.github.subtrum.mybatisstrict`) is a contract-first MyBatis 3.6 SDK for JDK 17+. It enforces strict invariants at startup and runtime so silent data bugs fail fast.

Do **NOT** write MyBatis-Plus, JPA, or MyBatis-Flex patterns (`QueryWrapper`, `UpdateWrapper`, `DeleteWrapper`, `updateById`, `@TableField`, `@Select`, string column names, or ignoring write counts).

## Dependencies

- Version alignment BOM (optional): `io.github.subtrum:mybatis-strict-bom` (`type=pom`, `scope=import`)
- Model-only module: `io.github.subtrum:mybatis-strict-annotation`
- Native MyBatis: `io.github.subtrum:mybatis-strict-core`
- Spring Boot 4.x: `io.github.subtrum:mybatis-strict-spring-boot4-starter`
- Spring Boot 3.x: `io.github.subtrum:mybatis-strict-spring-boot3-starter`

### Public Package Quick Reference

- `io.github.subtrum.mybatisstrict`: `StrictMybatis`
- `io.github.subtrum.mybatisstrict.annotation`: `@DbTable`, `@DbId`, `@DbPartitionKey`, `IdStrategy`, `IntSize`, `TextSize`, `BinaryKind`, `StringKind`, `@DbString`/`@DbText`/`@DbJson`/`@DbInt`/`@DbDecimal`/`@DbFloat`/`@DbBool`/`@DbTime`/`@DbBinary`
- `io.github.subtrum.mybatisstrict.mapper`: `EntityMapper`, `IdMapper`, `PartitionMapper`
- `io.github.subtrum.mybatisstrict.wrapper`: `Wrapper`, `Sort`, `Part`, `DeleteCondition`, `Getter`
- `io.github.subtrum.mybatisstrict.page`: `Page`, `Paging`
- `io.github.subtrum.mybatisstrict.exception`: `StrictPersistenceException`, `RecordNotFoundException`, `UnexpectedRowCountException`, `StrictExceptions`
- `io.github.subtrum.mybatisstrict.spi`: `IdGenerator`, `SnowflakeIdGenerator`, `TransactionGuard`
- `io.github.subtrum.mybatisstrict.spring`: `StrictSpring`, `SpringTransactionGuard`

## 1. Entity Models (`@DbTable`, `@DbId`, `@DbPartitionKey`, and `@Db*` Column Types)

```java
import io.github.subtrum.mybatisstrict.annotation.DbId;
import io.github.subtrum.mybatisstrict.annotation.DbInt;
import io.github.subtrum.mybatisstrict.annotation.DbString;
import io.github.subtrum.mybatisstrict.annotation.DbTable;
import io.github.subtrum.mybatisstrict.annotation.DbTime;
import io.github.subtrum.mybatisstrict.annotation.IdStrategy;
import io.github.subtrum.mybatisstrict.annotation.IntSize;
import java.time.Instant;

@DbTable("strict_user")
public class UserEntity {
    /** Primary key. */
    @DbId(IdStrategy.AUTO) // Default is IdStrategy.SNOWFLAKE
    private Long id;

    /** Display name. */
    @DbString(value = 64, column = "display_name") // column is optional; otherwise camelCase -> snake_case
    private String displayName;

    /** Status with DB default. */
    @DbInt(value = IntSize.TINY, dbDefault = true)
    private Integer status;

    /** Optional remark. */
    @DbString(value = 128, nullable = true)
    private String remark;

    /** Row insert timestamp managed by DB. */
    @DbTime(readOnly = true)
    private Instant createdAt;
    // Required: accessible no-arg constructor + JavaBean getters & setters for every field
}
```

Rules:
- Naming convention: **Entity** (`*Entity` with `@DbTable`), **Row** (`*Row` concrete mutable JavaBean without `@DbTable` for projections/XML results; rejects `final` and shadowed instance fields with `[MS-B-0014]`), **Part** (`Part<E>` partial field container).
- Mutable concrete JavaBean with no-arg constructor and getter/setter per instance field.
- Exactly one `@DbId` field, and its type **must be `Long`** (boxed, not primitive `long`), with no column type annotation attached.
- At most one `@DbPartitionKey` field, distinct from `@DbId`, and its column annotation must have `nullable = false`, `dbDefault = false`, `readOnly = false`.
- Every non-ID instance field **must** declare exactly one of the 9 typed column annotations: `@DbString`, `@DbText` (`TextSize`: `TINY`, `SMALL` default, `MEDIUM`, `LARGE`), `@DbJson`, `@DbInt` (defaults to `IntSize.INT`; `Long` requires `IntSize.BIG`; `Enum` is supported when paired with a registered non-default integer `TypeHandler`), `@DbDecimal`, `@DbFloat`, `@DbBool`, `@DbTime`, `@DbBinary` (`BinaryKind`: `VARBINARY` default with positive `length`, `SMALL_BLOB`, `MEDIUM_BLOB`, `LARGE_BLOB`).
- Column attributes: `column` (optional override), `nullable` (default `false`), `dbDefault` (default `false`), `readOnly` (default `false`). Use Javadoc for field comments.
- All non-static, non-synthetic instance fields are persisted. `final`/`transient` instance fields, shadowed fields, duplicate column names, type mismatches, and mapping annotations on static fields are rejected at startup.
- Supported Jakarta validation annotations (`@NotNull`, `@NotEmpty`, `@NotBlank`, `@Size`, `@Pattern`, `@Min`, `@Max`, `@Positive`, `@PositiveOrZero`, `@Negative`, `@NegativeOrZero`, `@DecimalMin`, `@DecimalMax`, `@Digits`) on Entity fields are validated on rows returned by framework-generated queries (`StrictPersistenceException` `[MS-R-0006]` on violation); unsupported `jakarta.validation.constraints.*` annotations or mismatched Java target types are rejected at startup.

## 2. Mappers (`IdMapper` vs `PartitionMapper`)

```java
// Non-partitioned entity -> extend IdMapper<E>
@Mapper
public interface UserMapper extends IdMapper<UserEntity> {}

// Partitioned entity -> extend PartitionMapper<E, P> where P matches @DbPartitionKey field type
@Mapper
public interface OrderMapper extends PartitionMapper<OrderEntity, String> {}
```

Rules:
- **Never** extend `EntityMapper<E>` directly; always extend `IdMapper<E>` or `PartitionMapper<E, P>`.
- **Never** use MyBatis SQL annotations (`@Select`, `@Insert`, `@Update`, `@Delete`, `@*Provider`). Put custom SQL in XML.
- **Never** override or overload framework method names in Java or XML.
- Business Mapper interfaces declare abstract methods only (no `default` methods, no overloaded method names).
- Single-row lookups do **not** return `Optional`: use `@Nullable selectOneBy` / `selectById` (returns `null` if absent) or `@NotNull selectRequiredOneBy` / `selectRequiredById` (throws `RecordNotFoundException` `[MS-R-0001]` if absent).
- Key collections (`selectByIds*`, `deleteByIds*`) take `Set<Long>` (for `PartitionMapper`, preceded by `@NotNull P partitionKey`); all delete methods (`deleteById`, `deleteByIdsMax200`, `deleteByIdsSplit`) also require a trailing `@NotNull DeleteCondition<E>` built via `Wrapper.ofDelete(E.class)`. Entity inserts (`insertList*`) take `List<E>`. Collections must be non-null, non-empty, and contain no `null` elements.

## 3. Queries (`Wrapper.ofSelect`, `ofPartSelect`, `Sort`)

```java
import io.github.subtrum.mybatisstrict.page.Page;
import io.github.subtrum.mybatisstrict.page.Paging;
import io.github.subtrum.mybatisstrict.wrapper.Part;
import io.github.subtrum.mybatisstrict.wrapper.Wrapper;
import io.github.subtrum.mybatisstrict.wrapper.Sort;

// Nullable single row (returns null if none; throws TooManyResultsException if > 1)
UserEntity maybeUser = userMapper.selectOneBy(
    Wrapper.ofSelect(UserEntity.class).eq(UserEntity::getId, id).one());

// Required single row (throws RecordNotFoundException [MS-R-0001] if none)
UserEntity user = userMapper.selectRequiredById(id);

// Conditional list (at least one condition + explicit limit 1..2000 required)
List<UserEntity> active = userMapper.selectListBy(
    Wrapper.ofSelect(UserEntity.class)
        .eq(UserEntity::getStatus, 1)
        .list(200, Sort.desc(UserEntity::getId)));

// Explicit unfiltered list/page (non-partitioned entities only; must explicitly call noWhere())
List<UserEntity> allTop200 = userMapper.selectListBy(
    Wrapper.ofSelect(UserEntity.class)
        .noWhere()
        .list(200, Sort.desc(UserEntity::getId)));

// Paginated query (Paging.of(pageNo, pageSize): pageNo >= 1, pageSize 1..200; key tie-breakers appended automatically)
Page<UserEntity> page = userMapper.selectPageBy(
    Wrapper.ofSelect(UserEntity.class)
        .eq(UserEntity::getStatus, 1)
        .page(Paging.of(1, 20), Sort.asc(UserEntity::getDisplayName)));

// Count & Exists (full-entity SelectBuilder only; at least one condition required)
long count = userMapper.countBy(Wrapper.ofSelect(UserEntity.class).eq(UserEntity::getStatus, 1).count());
boolean exists = userMapper.existsBy(Wrapper.ofSelect(UserEntity.class).eq(UserEntity::getId, id).exists());
```

### Projections (`Part<E>` and Row)

```java
// Partial fields -> Part<E> (reading an unselected field throws IllegalArgumentException [MS-Q-0007])
Part<UserEntity> part = userMapper.selectRequiredOneBy(
    Wrapper.ofPartSelect(UserEntity.class)
        .select(UserEntity::getDisplayName, UserEntity::getStatus)
        .eq(UserEntity::getId, id)
        .one());
String name = part.getRequired(UserEntity::getDisplayName); // @NotNull; throws [MS-Q-0007] if null or unselected
Integer status = part.get(UserEntity::getStatus);           // @Nullable

// Row projection -> concrete mutable JavaBean without @DbTable (matching property names & compatible types)
public class UserSummaryRow {
    private Long id;
    private String displayName;
    // Required: accessible no-arg constructor + JavaBean getters & setters
}

Page<UserSummaryRow> summaries = userMapper.selectPageBy(
    Wrapper.ofSelect(UserEntity.class, UserSummaryRow.class)
        .eq(UserEntity::getStatus, 1)
        .page(Paging.of(1, 20)));
```

Predicate rules:
- **Explicit query scope required at compile time**: every Wrapper query must either declare at least one predicate or explicitly call `.noWhere()` (non-partitioned entities only, exposing bounded `list(1..2000)` and `page(Paging, sorts...)` (`pageSize` 1..200) only — no further predicates and no `one`/`count`/`exists`). `Wrapper.ofUpdate(...)` never exposes `noWhere()`.
- **AND-only**: `eq`, `ne`, `gt`, `ge`, `lt`, `le`, `between` (`start <= end`), `in`, `notIn`, `isNull`, `isNotNull`, `likePrefix`. No `OR`, no grouping, no `IfPresent`, no raw SQL.
- Predicate values cannot be `null`. `in`/`notIn` require 1..200 non-null elements.
- Only index-friendly prefix `likePrefix` (`LIKE 'prefix%'`, auto-escaping `%`, `_`, `!` with `ESCAPE '!'`) is exposed on `@DbString`/`@DbText` columns; full wildcard `like` and suffix matching are forbidden. Empty prefix is rejected.
- Builders **freeze** after any terminal call (`one`, `list`, `page`, `count`, `exists`, `expect`, `expectOne`, `build`, `keyOnly`); never reuse a builder.

## 4. Writes & Mandatory Transactions

Every write (`insert`, `insertListMax200`, `insertListSplit`, `updateBy`, `deleteById`, `deleteByIdsMax200`, `deleteByIdsSplit`, and mutating XML) **must run inside a caller-managed transaction** (`@Transactional` / `TransactionTemplate` in Spring, or `autoCommit=false` in native MyBatis).

```java
@Transactional(rollbackFor = Exception.class)
public void updateStatus(Long id, int newStatus) {
    // ID must be null before insert; Snowflake or AUTO fills ID back on the entity
    UserEntity u = new UserEntity();
    u.setDisplayName("alice");
    userMapper.insert(u); // returns void; asserts JDBC count == 1

    // Explicit SET + WHERE + expected row count
    userMapper.updateBy(
        Wrapper.ofUpdate(UserEntity.class)
            .set(UserEntity::getStatus, newStatus)
            .setNull(UserEntity::getRemark)
            .eq(UserEntity::getId, id)
            .expectOne());

    // Key-bound conditional delete (prevents TOCTOU races; no unkeyed DeleteWrapper)
    userMapper.deleteById(
        id,
        Wrapper.ofDelete(UserEntity.class).eq(UserEntity::getStatus, newStatus).build()); // asserts JDBC count == 1
    // Or explicitly key-only when no extra guard is needed:
    // userMapper.deleteById(id, Wrapper.ofDelete(UserEntity.class).keyOnly());
}
```

Rules:
- All writes return `void` and throw `UnexpectedRowCountException` (`[MS-R-0002]`, extending `StrictPersistenceException` / `PersistenceException`) if the JDBC returned row count does not match the expectation. **Do not swallow write failures and commit.**
- `UpdateBuilder` enforces `SET` → `WHERE` → `expect` order at compile time (`UpdateBuilder` → `AssignedUpdateBuilder` → `ConditionalUpdateBuilder`), forbids updating `@DbId`, `@DbPartitionKey`, or `readOnly = true` fields, forbids `setNull` on `nullable = false` fields, forbids duplicate `set`, rejects `null` in `set` (use `setNull`), and requires `expectOne()` or `expect(n)` (`n >= 1`).
- `DeleteBuilder` (`Wrapper.ofDelete(E.class)`) produces reusable immutable `DeleteCondition<E>` tokens: requires at least one non-key predicate (`ConditionalDeleteBuilder.build()`, forbidding `@DbId` and `@DbPartitionKey` with `[MS-Q-0004]`) or explicit `.keyOnly()` (allowed on both standard and partitioned tables).
- `insert` / `insertList*` require `entity.getId() == null`, non-null `@DbPartitionKey` for partitioned tables, `null` for `readOnly = true` fields (omitted from `INSERT` SQL), and non-null values for `nullable = false && !dbDefault` fields. Null `dbDefault = true` fields emit SQL `DEFAULT`; null `nullable = true && !dbDefault` fields emit SQL `NULL`.
- `ExecutorType.BATCH` is rejected.

## 5. Partitioned Tables (`PartitionMapper`)

```java
import io.github.subtrum.mybatisstrict.annotation.DbId;
import io.github.subtrum.mybatisstrict.annotation.DbPartitionKey;
import io.github.subtrum.mybatisstrict.annotation.DbString;
import io.github.subtrum.mybatisstrict.annotation.DbTable;

@DbTable("strict_order")
public class OrderEntity {
    @DbId
    private Long id;

    @DbPartitionKey // Must also declare a @Db* column annotation with nullable=false, dbDefault=false, readOnly=false
    @DbString(32)
    private String tenantId;
    // Accessible no-arg constructor + JavaBean getters & setters
}
```

- Key lookup passes the partition key first, followed by `id` or `Set<Long> ids`; key delete passes `partitionKey`, `id` or `Set<Long> ids`, and `@NotNull DeleteCondition<E>` (e.g., `orderMapper.selectById("2026-12", id)`, `orderMapper.selectRequiredById("2026-12", id)`, `orderMapper.deleteByIdsMax200("2026-12", idSet, Wrapper.ofDelete(OrderEntity.class).keyOnly())`).
- All Wrapper queries (`one`, `list`, `page`, `count`, `exists`) and `updateBy` **must** include an `eq` or `in` predicate on the `@DbPartitionKey` field.
- Cross-partition scans belong explicitly in XML.

## 6. XML Automatic Paging

```java
Page<UserSummaryRow> selectReport(
    @Param("_page") @NotNull Paging page,
    @Param("status") @NotNull Integer status);
```

- XML writes only the query body and `ORDER BY` (no `LIMIT`/`OFFSET`).
- Framework wraps the query in `SELECT COUNT(*) FROM (...) strict_count` and applies dialect pagination (`LIMIT ? OFFSET ?` for MySQL/PostgreSQL, `OFFSET ? ROWS FETCH NEXT ? ROWS ONLY` for H2).
- Parameter names starting with `_` are reserved (`_page` is the only public one). For manual paging, use a non-underscore `Paging` parameter and return `List<R>`.

## 7. Startup & Configuration

- **Spring Boot 3 / 4**: add the matching starter dependency — zero custom `mybatis-strict.*` properties are required. Every `@DbTable` Entity should have a corresponding `IdMapper<E>` or `PartitionMapper<E, P>`. By default, auto-configuration registers `new SnowflakeIdGenerator()` (41+16+6 layout, random 16-bit node ID `0..65535`); for strict multi-instance uniqueness, declare a custom `IdGenerator` `@Bean` (e.g., `new SnowflakeIdGenerator(workerId)`).
- **Native MyBatis**: register mappers, load XML, then call `StrictMybatis.validate(configuration)` before opening sessions:
  ```java
  StrictMybatis.register(configuration, UserMapper.class);
  StrictMybatis.validate(configuration);
  ```

## Quick Error Resolution

> **Exception wrapping at the Mapper boundary**: Runtime contract failures thrown from the MyBatis `Executor` interceptor are wrapped by native MyBatis in `PersistenceException` and by Spring `SqlSessionTemplate` in `MyBatisSystemException`. Do **not** rely on direct `catch (RecordNotFoundException e)` or `catch (UnexpectedRowCountException e)` at the Mapper call site; use `StrictExceptions.find(ex, RecordNotFoundException.class)` and `StrictExceptions.errorCode(ex)` to extract the semantic exception and stable error code.

| Exception (in cause chain) | Error Code | Cause | Fix |
|---|---|---|---|
| `RecordNotFoundException` | `MS-R-0001` | `selectRequiredOneBy` / `selectRequiredById` matched 0 rows | Ensure row exists or use `@Nullable selectOneBy` / `selectById` |
| `UnexpectedRowCountException` | `MS-R-0002` | Write row count mismatch | Let transaction roll back; fix WHERE/expectation |
| `TransactionException` | `MS-R-0003` | Write executed outside active transaction | Wrap call in `@Transactional` / `TransactionTemplate` (Spring) or `autoCommit=false` (native) |
| `TooManyResultsException` | `MS-R-0005` | `one()` matched >= 2 rows | Tighten predicates or use `list(limit)` |
| `StrictPersistenceException` | `MS-R-0006` | Read-result Jakarta constraint failed | Fix invalid DB row or entity constraint |
| `IllegalStateException` | `MS-Q-0002` | Reused a frozen Wrapper builder | Create a fresh `Wrapper.of*` per request |
| `IllegalArgumentException` at startup | `MS-B-*` / `MS-S-*` | Invalid `@DbTable`/`@DbId`/`@Db*` annotation, `EntityMapper` extended directly, SQL annotations on Mapper, invalid Mapper parameter constraint/target type, missing `@Param("_page")`, or schema drift | Fix model/mapper/schema contract per `docs/error-codes.md` |
