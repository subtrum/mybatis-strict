# Contributing to MyBatis Strict

Thank you for your interest in contributing to **MyBatis Strict**! Both human contributors and AI coding agents maintain this repository under strict automated guardrails.

## Design Principles

Before proposing a feature or submitting a pull request, review [docs/contract.md](docs/contract.md), [docs/architecture.md](docs/architecture.md), and [AGENTS.md](AGENTS.md):

- **Contract-first**: MyBatis Strict intentionally omits features that weaken safety guarantees (such as `DeleteWrapper`, `OR` / raw SQL predicates, soft-delete, or `ExecutorType.BATCH`).
- **Zero framework bloat in core**: `mybatis-strict-core` depends only on native MyBatis and Jakarta APIs. Spring integration stays strictly outside core.
- **Interfaces declare contracts only**: Never add `default` method implementations to interfaces (extend `AbstractDialect` for shared SPI defaults).

## Development Requirements

- **JDK 17+** to compile and run (`maven.compiler.release=17`).
- **JDK 21+** to run Spotless formatting (`spotless-maven-plugin` + Palantir Java Format).
- **Maven 3.9+**.

## Automated Code Style & Architecture Guardrails

`mvn validate` and `ArchitectureGuardTest` automatically enforce:
- Palantir Java Format (120-column, 4-space indentation) via Spotless.
- Explicit imports (no wildcard `.*` imports) and mandatory braces on `if`/`else`/`for`/`while`/`do` blocks via Checkstyle.
- Zero Java ternary operators (`? :`) via Checkstyle (`AvoidInlineConditionals`); use explicit branches or guard clauses.
- JavaBean getters (`getX()` / `isX()`) when reading data across objects.
- Cycle-free package DAG, zero `default` interface methods, and valid class references across all Markdown/AI docs (`DocumentationIntegrityTest`).

Format and validate before committing:

```sh
mvn spotless:apply
mvn validate
```

## Running Tests

### Fast In-Memory Suite (No Docker Required)

Run architecture, unit, and H2 contract tests in ~3 seconds:

```sh
mvn test -Pfast-tests
```

### Full Cross-Database Contract Suite

Full verification runs against isolated MySQL (`127.0.0.1:13306`), PostgreSQL (`127.0.0.1:15432`), and in-memory H2. Start local containers with [docker-compose.test.yml](docker-compose.test.yml):

```sh
docker compose -f docker-compose.test.yml up -d
export KEEL_MYSQL_PASSWORD=test_password
export KEEL_POSTGRES_PASSWORD=test_password

# Spring Boot 4 (default)
bash scripts/test.sh clean

# Spring Boot 3
bash scripts/test.sh clean -Pboot3-tests
```

## Submitting Pull Requests

1. Fork the repository and create a branch from `main`.
2. Add or update unit/contract tests covering your change.
3. If any public contract or error code changes, synchronize `docs/contract.md`, `docs/error-codes.md`, `llms.txt`, `skills/mybatis-strict/SKILL.md`, `README.md`, and `README.zh-CN.md`.
4. Ensure `mvn validate` and both Boot 4 and Boot 3 test suites pass.
5. Open a pull request describing the motivation, behavior change, and verification steps.

## Maven Central Release Preparation

Maintainers: see [docs/releasing.md](docs/releasing.md) for credentials, signing, local checks, and the explicitly authorized release procedure. Never commit publishing credentials or signing private keys.
