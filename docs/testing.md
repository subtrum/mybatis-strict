# 测试与验证指南

## 环境要求

- **运行基线**：JDK 17+
- **完整构建与格式化（Spotless）**：JDK 21+，Maven 3.9+

## 1. 极速内存测试（无需外部数据库）

对于初次克隆仓库的开源贡献者或无外部端口的云端 AI 沙箱环境，可直接通过 `fast-tests` profile 使用进程内 H2 运行核心架构、静态门禁与契约测试：

```sh
mvn test -Pfast-tests
```

也可通过 `-Dstrict.test.backends=h2`（或组合如 `h2,postgres`）指定激活的测试后端。

## 2. 完整三库验证（MySQL + PostgreSQL + H2）

默认完整验证（`scripts/test.sh` 与 GitHub Actions CI）会同时在 MySQL、PostgreSQL 和进程内 H2 上执行全部测试，覆盖 Spring Boot 4.2 与 Spring Boot 3.5 两套基线：

| 数据库 | 默认地址 | 库 / 用户 | 密码环境变量 |
|---|---|---|---|
| MySQL 8.4 | `127.0.0.1:13306` | `keel_test` | `KEEL_MYSQL_PASSWORD` |
| PostgreSQL 17 | `127.0.0.1:15432` | `keel_test` | `KEEL_POSTGRES_PASSWORD` |
| H2 | 进程内存 | `strict_test` / `sa` | 无 |

### 使用 Docker Compose 一键启动隔离数据库

仓库根目录提供了与 CI 一致的 [docker-compose.test.yml](../docker-compose.test.yml)，仅绑定本机回环端口 `13306` 与 `15432`，不影响本机默认 `3306`/`5432` 服务：

```sh
docker compose -f docker-compose.test.yml up -d
export KEEL_MYSQL_PASSWORD=test_password
export KEEL_POSTGRES_PASSWORD=test_password
```

### 执行完整构建与双版本测试

```sh
# Spring Boot 4.2（默认）
bash scripts/test.sh clean

# Spring Boot 3.5（共用测试库，请顺序执行）
bash scripts/test.sh clean -Pboot3-tests
```

### 验证 JDK 17 最低运行基线

在已通过 JDK 21 Spotless 格式检查后，可切换 `JAVA_HOME` 到 JDK 17 并跳过 Spotless 验证最低运行版本字节码与反射兼容性：

```sh
JAVA_HOME=/path/to/jdk-17 mvn -B -ntp -Dspotless.skip=true test
JAVA_HOME=/path/to/jdk-17 mvn -B -ntp -Dspotless.skip=true -Pboot3-tests test
```

## 测试覆盖范围

- **架构与文档门禁**：`ArchitectureGuardTest`（无环 DAG、零 Spring 泄露、接口零 `default` 方法）、`QueryAccessGuardTest`（请求构造与注册封口）、`DocumentationIntegrityTest`（文档类名引用存在性、禁止废弃符号、Spring Boot 配置元数据生成检查）。
- **注解与 Schema 兼容**：`ColumnSchemaCheckerTest`（纯内存宽度、精度与结构不一致校验规则）、`DbAnnotationContractTest`（9 种 `@Db*` 注解、`readOnly`/`dbDefault`、`@DbInt` 自定义整型枚举 `TypeHandler`）、`SchemaValidationTest`（三库真实 DDL 向前兼容与拦截验证）。
- **CRUD、分片与条数契约**：单条/批量新增主键回填（雪花与自增）、`Max200` 上限、`Split` 分批事务回滚、JDBC 精确返回行数断言（含 MySQL `useAffectedRows=true`）、返回行 Jakarta 约束校验。
- **查询、指定列返回与分页**：`Part<E>` 未选字段保护、只读行对象（`Row`）映射与缓存、`LIKE` 字面转义、分区表强制 `@DbPartitionKey` 条件、Wrapper 与 XML 子查询物理分页（含 `JOIN`/`DISTINCT`/`GROUP BY`/`HAVING`）。
- **事务与接入方式**：原生 JDBC `autoCommit` 检查、游标 `RETURNING` 写事务拦截、`ExecutorType.BATCH` 拒绝、Spring 数据源连接归属检查、普通 Spring 与 Spring Boot 3/4 自动装配及多 `SqlSessionFactory` 独立装配验证。
