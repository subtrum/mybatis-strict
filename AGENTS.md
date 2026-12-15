# Development

Target and run on JDK 17+. Use JDK 21+ for Spotless. Follow `docs/contract.md` and `docs/architecture.md` module/package boundaries (7 published SDK modules: `bom`, `annotation`, `core`, `spring`, `spring-boot-autoconfigure`, `spring-boot3-starter`, `spring-boot4-starter`; plus non-published `tests` and `sample`). Production core dependencies: native MyBatis and Jakarta APIs only. Spring integration remains outside core.

Run `scripts/test.sh` for Boot 4 and `scripts/test.sh -Pboot3-tests` for Boot 3; database tests use the private `keel_test` databases on loopback ports 13306 and 15432 (via `docker compose -f docker-compose.test.yml up -d` with `KEEL_MYSQL_PASSWORD` / `KEEL_POSTGRES_PASSWORD`, see `docs/testing.md`) and a dedicated in-memory H2 database. For fast iteration without external databases, run `mvn test -Pfast-tests`. Never connect to unrelated databases. `work/` contains ignored local runtime files.

## Non-Negotiable Code & Architecture Rules (Enforced by Maven Validate & ArchUnit)

- **Interfaces declare contracts only**: Do not add `default` method implementations; put execution and shared behavior in implementation classes (such as `AbstractDialect`).
- **No ternary operators**: Do not use Java ternary operators (`? :`). Use explicit `if`/`else` branches or guard clauses (enforced by Checkstyle `AvoidInlineConditionals`).
- **Formatting & Imports**: Java formatting uses Spotless with Palantir Java Format (120-column, 4-space indentation). Use explicit imports (no star imports) and braces for all `if`/`else`/`for`/`while`/`do` bodies. Preserve `else-if` chains. Run `mvn spotless:apply` before validation; `mvn validate` checks Enforcer, Spotless, and Checkstyle.
- **Accessors**: Public APIs use JavaBean getters (`getX()`, or `isX()` for `boolean`) with one accessor per property. Immutable value objects in `internal.*` may use Java `record` (with record component accessors). Class internals may read their own fields. Mapper methods and Wrapper operations keep their action names.
- **Encapsulation**: Keep `io.github.subtrum.mybatisstrict.internal.*` strictly acyclic across its 6 layers (layer 0 `error` -> `lambda` -> `metadata`/`dialect` -> `query` -> `validation`/`sql` -> `mybatis`). Never leak `internal.*` types into public/protected signatures of public packages.

## Contract Synchronization Checklist

Whenever any public behavior, annotation rule, error/warning code, SPI method, or configuration property changes, update all consumer-facing specifications in the same commit/PR (`DocumentationIntegrityTest` verifies class references and error-code parity automatically):
1. `docs/contract.md` (normative single source of truth)
2. `docs/error-codes.md` (if error/warning codes or trigger rules change)
3. `docs/architecture.md` (if module/package layering changes)
4. `llms.txt` and `skills/mybatis-strict/SKILL.md` (AI consumer guides)
5. `README.md` and `README.zh-CN.md`
