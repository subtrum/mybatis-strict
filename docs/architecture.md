# 模块划分与分层架构

## 模块划分

`mybatis-strict` 按依赖边界分为 **7 个发布模块**（含 1 个 BOM 与 6 个 JAR）与 **2 个非发布模块**（`tests` / `sample`）：

| 模块 | 职责 | 依赖边界 |
|---|---|---|
| `mybatis-strict-bom` | 统一管理全部发布模块版本的 Maven BOM（`<packaging>pom</packaging>`） | 无运行期依赖 |
| `mybatis-strict-annotation` | `@DbTable`、`@DbId`、`@DbPartitionKey`、`IdStrategy` 及 9 个强类型列注解 | 零第三方依赖（纯 JDK 17） |
| `mybatis-strict-core` | 公开 API、SPI 与 `internal.*` 严格执行引擎 | 原生 MyBatis + Jakarta API（零 Spring、零 Lombok） |
| `mybatis-strict-spring` | `SpringTransactionGuard` 与 `StrictSpring` 编程式装配入口 | 依赖 `core` + Spring JDBC/TX |
| `mybatis-strict-spring-boot-autoconfigure` | 共享 `StrictAutoConfiguration`（零自定义配置属性） | 依赖 `spring`，Boot/MyBatis-Spring-Boot 为 `provided` |
| `mybatis-strict-spring-boot3-starter` | Spring Boot 3.5.x Starter 聚合包（含标记类 `StrictBoot3Starter` 与 `package-info`） | 依赖 `autoconfigure` + Boot 3 版 `mybatis-spring-boot-starter` |
| `mybatis-strict-spring-boot4-starter` | Spring Boot 4.2.x Starter 聚合包（含标记类 `StrictBoot4Starter` 与 `package-info`） | 依赖 `autoconfigure` + Boot 4 版 `mybatis-spring-boot-starter` |
| `mybatis-strict-tests` | 跨 MySQL / PostgreSQL / H2 契约、架构与文档一致性测试 | 仅测试期依赖，不发布 |
| `mybatis-strict-sample` | 可执行 Spring Boot 4 演示工程 | 示例工程，不发布 |

所有发布的 JAR 模块均在 `META-INF/MANIFEST.MF` 中声明了稳定的 JPMS `Automatic-Module-Name`。

## `mybatis-strict-core` 分包架构（严格无环 DAG）

对外公开包收敛为 5 个业务包 + `spi` + 根入口 `StrictMybatis`；所有内部实现统一收口于 `io.github.subtrum.mybatisstrict.internal.*`：

| 包 | 可见性 / 角色 | 核心职责与关键组件 |
|---|---|---|
| `io.github.subtrum.mybatisstrict` | 公开入口 | `StrictMybatis`（`register` / `validate`） |
| `annotation`（独立模块） | 业务公开 API | Entity 表/主键/分区键/9 个强类型列注解 |
| `exception` | 业务公开 API | `StrictPersistenceException`（`getErrorCode()`）、`RecordNotFoundException`、`UnexpectedRowCountException`、`StrictExceptions`（零内部依赖） |
| `mapper` | 业务公开 API | `EntityMapper`、`IdMapper`、`PartitionMapper` |
| `page` | 业务公开 API | `Page`、`Paging` |
| `wrapper` | 业务公开 API | `Wrapper`、`AbstractConditions`、`AbstractSelectBuilder`、`SelectBuilder`、`RowSelectBuilder`、`PartSelectBuilder`、`ConditionalSelectBuilder`、`ConditionalRowSelectBuilder`、`NoWhereSelectBuilder`、`UpdateBuilder`、`AssignedUpdateBuilder`、`ConditionalUpdateBuilder`、`DeleteBuilder`、`ConditionalDeleteBuilder`、不可变密封请求与删除条件（`OneSelect`..`ExpectedUpdate`、`DeleteCondition`，继承包私有 `AbstractRequest`）、`Sort`、`Part`、`Getter` |
| `spi` | 扩展点 SPI | `IdGenerator`、`SnowflakeIdGenerator`、`TransactionGuard` |
| `internal.error` | 内部第 0 层 | `StrictErrorCode`（统一 9 位 `[MS-{B|S|Q|R}-NNNN]` 错误与告警码表，零依赖） |
| `internal.lambda` | 内部第 1 层 | `LambdaResolver`（通过 `ClassValue` 缓存与 MyBatis `PropertyNamer` 解析未绑定 JavaBean getter 方法引用） |
| `internal.metadata` | 内部第 2 层 | `EntityMetadata`（`ClassValue` 缓存）、`EntityMetadataResolver`、`FieldMetadata`、`ColumnSpec`、`ColumnSpecResolver` |
| `internal.dialect` | 内部第 2 层 | `Dialect`、`AbstractDialect`、`RenderedSql`、`DialectResolver`（内置 MySQL/PostgreSQL/H2 固定注册表）、`MySqlDialect`、`PostgreSqlDialect`、`H2Dialect`（承载 SQL 渲染、大小写规则、PG `search_path`/唯一索引查询与 `TextSize`/`BinaryKind` 归一化） |
| `internal.query` | 内部第 3 层 | `Condition`、`OrderSpec`、`RowMapping`、`RowMappingResolver`（双层 `ClassValue` 无锁 Row 缓存）、`PartitionPolicy`、`QuerySpec`、`UpdateSpec`、`DeleteSpec`、`QueryAccess`（限制仅 `wrapper` 包请求类型可注册） |
| `internal.validation` | 内部第 4 层 | `StartupErrors`、`ValidationSupport`、`BoundaryValidator`（实例级无锁 `ConcurrentHashMap`）、`ReadResultValidator`、`ReadResultRuleCompiler`、`SchemaValidator`、`JdbcSchemaInspector`、`ColumnSchemaChecker`、`DbColumnMetadata` |
| `internal.sql` | 内部第 4 层 | `SqlRenderer`（参数化 SQL 渲染，跨库差异委托 `Dialect`） |
| `internal.mybatis` | 内部第 5 层 | 仅 `StrictEngine` 为 `public`；`StrictContext`、`EntityAccessValidator`、`StrictInterceptor`、`FrameworkOperation`（强类型枚举分发）、`MapperContractRegistrar`、`XmlBindingValidator`、`SplitExecutor` 及各执行器全部包内私有 |

## 自动化质量与架构门禁（Human + AI Guardrails）

为了支撑多人类与多 AI Agent 协同维护而不产生架构腐化，仓库在 `validate` 与 `test` 阶段内建多层机器门禁：

1. **Maven Enforcer（`validate` 阶段）**：强制 JDK 17+ 与 Maven 3.9+。
2. **Spotless（`validate` 阶段）**：强制 Palantir Java Format（120 列、4 空格缩进）与清理无用导入。
3. **Checkstyle（`validate` 阶段）**：强制禁止三元运算符（`AvoidInlineConditionals`）、禁止通配符导入（`AvoidStarImport`）、强制代码块大括号（`NeedBraces`）。
4. **ArchUnit（`ArchitectureGuardTest`）**：
   - 全包精确无环（Exact-Package Acyclic DAG）与 `internal.*` 六层（第 0–5 层）严格单向依赖；
   - `core` 零 `org.springframework..` 依赖；
   - 公开包方法签名零 `internal.*` 类型泄露，`internal.mybatis` 仅暴露 `StrictEngine`；
   - 所有接口只声明纯抽象契约，零 `default` 方法实现。
5. **文档防漂移测试（`DocumentationIntegrityTest`）**：自动扫描全仓 Markdown、`llms.txt` 与 Agent `SKILL.md`，校验所有引用的 `io.github.subtrum.mybatisstrict.*` 类名真实存在并禁止历史废弃符号回流。

## 执行链与核心约定

执行链：`Mapper` -> 入参边界无锁校验（`BoundaryValidator`） -> 写入事务与非 `BATCH` 检查（`WriteTransactionCheck`） -> `QueryAccess` 提取不可变 `QuerySpec`/`UpdateSpec`/`DeleteSpec` -> `SqlRenderer` 渲染参数化 SQL -> 原生 `Executor` -> 结果映射 / 读结果约束校验（`ReadResultValidator`） / 主键回填 / 精确条数断言（`StatementSupport.expect`）。
