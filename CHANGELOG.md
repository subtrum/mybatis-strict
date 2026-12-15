# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [0.1.0] - 2026-12-15

### Added
- Initial architecture of `io.github.subtrum:mybatis-strict` targeting JDK 17+ and MyBatis 3.6.0, with `mybatis-strict-bom` for dependency version alignment and JPMS `Automatic-Module-Name` headers across all published JARs.
- Pure-JDK entity mapping annotations (`@DbTable`, `@DbId`, `@DbPartitionKey`, `IdStrategy`, and 9 typed column annotations: `@DbString`, `@DbText` with `TextSize`, `@DbJson`, `@DbInt` with `IntSize`, `@DbDecimal`, `@DbFloat`, `@DbBool`, `@DbTime`, `@DbBinary` with `BinaryKind`), including custom integer `TypeHandler` support for `@DbInt` enums.
- Contract-enforcing Mapper hierarchy (`EntityMapper`, `IdMapper`, `PartitionMapper`) with `void` writes, exact JDBC row-count assertions, and explicit nullable/required single-row lookups (`@Nullable selectOneBy` / `selectById` and `@NotNull selectRequiredOneBy` / `selectRequiredById`, no `Optional`).
- Sealed, immutable `Wrapper` query, update, and key-bound delete-condition builders (`ofSelect`, `ofPartSelect`, `ofUpdate`, `ofDelete`) with JavaBean getter method references, `Part<E>` (`get`/`getRequired`) and cached `Row` projections, compile-time mandatory query scope (predicates vs explicit `.noWhere()` on non-partitioned tables), compile-time `SET` → `WHERE` → `expect` update ordering, key-bound `DeleteCondition<E>` guards (`.build()` vs explicit `.keyOnly()`), and mandatory partition-key predicates.
- Thin exception hierarchy (`StrictPersistenceException`, `RecordNotFoundException`, `UnexpectedRowCountException`), `StrictExceptions` (`find`/`errorCode`) cause-chain inspection helper, and centralized 9-character `MS-{B|S|Q|R}-NNNN` error/warning code catalog (`docs/error-codes.md`, formatted as `[MS-X-NNNN]`).
- Automatic caller-transaction guards for native JDBC (`JdbcTransactionGuard`) and Spring (`SpringTransactionGuard`), plus built-in 41+16+6 `SnowflakeIdGenerator` and custom `IdGenerator` SPI.
- Built-in SQL dialects for MySQL, PostgreSQL, and H2, stable pagination (`Page` with `empty`, `isEmpty`, `map`, `getTotalPages`, `hasNext`), and XML automatic paging via `@Param("_page") Paging`.
- Fail-fast startup validation (`StrictMybatis.register` / `StrictMybatis.validate`) covering Entity metadata, Jakarta validation annotation allowlists, XML bindings, and forward-compatible (`COMPATIBLE`) live JDBC database schema and key-uniqueness checks.
- Shared `mybatis-strict-spring-boot-autoconfigure` (zero custom properties, multi-`SqlSessionFactory` support), `mybatis-strict-spring-boot3-starter`, and `mybatis-strict-spring-boot4-starter`.
- Automated Checkstyle, Maven Enforcer, Spotless, ArchUnit, zero-warning strict Javadoc, documentation reference integrity checks, `-Pfast-tests` H2 mode, and `docker-compose.test.yml` test infrastructure.
