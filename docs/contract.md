# 已确认契约

此文档为 `mybatis-strict` 的唯一规范性契约（Single Source of Truth）。实现入口见对应模块的公开接口。

## 核心术语约定

| 术语 | 推荐类名后缀 | 含义与边界 |
|---|---|---|
| **Entity** | `*Entity`（如 `UserEntity`） | 与数据库表一一对应的 `@DbTable` 可变 JavaBean，声明完整 `@DbId` / `@DbPartitionKey` / `@Db*` 列注解。 |
| **Row** | `*Row`（如 `UserSummaryRow`） | 投影结果或 XML 查询行映射的可变 JavaBean（不含 `@DbTable`），用于 `Wrapper.ofSelect(E.class, R.class)` 或 XML `resultType`/`resultMap`。 |
| **Part** | `Part<E>` | 框架内置的部分字段结果容器，仅由 `Wrapper.ofPartSelect(E.class).select(...)` 返回，按 getter 方法引用安全读取选中字段。 |

## 数据库与内置方言

- 内置固定支持 MySQL、PostgreSQL 和 H2（由内部 `DialectResolver` 按 JDBC 产品名 `DatabaseMetaData.getDatabaseProductName()` 精确匹配，不开放第三方 `ServiceLoader` 方言扩展）。应用自行提供所用数据库的 JDBC 驱动；未匹配内置方言时启动报错（`[MS-B-0004]`）。
- Wrapper 和 XML 自动分页由内置方言决定 SQL 和参数顺序，`EXISTS` 标量包装由内部 `Dialect.existsSql` 决定。MySQL、PostgreSQL 分页使用 `LIMIT ? OFFSET ?`，H2 使用 `OFFSET ? ROWS FETCH NEXT ? ROWS ONLY`。
- 标识符大小写敏感性由内置方言显式声明（PostgreSQL 与 H2 区分大小写，MySQL 不区分大小写）；大小写敏感方言下映射名称须与实际库表大小写一致（H2 使用不加引号的小写表名和列名建库时，可在 JDBC URL 中设置 `DATABASE_TO_LOWER=TRUE`）。
- `@DbJson` 仅允许标注在 `String` 字段上，且数据库列必须为原生 JSON/JSONB 类型（`TYPE_NAME` 含 `json`，拒绝普通 `VARCHAR`/`CLOB` 与 PostgreSQL `uuid`/`inet` 等非 JSON `Types.OTHER` 列）；在 `INSERT`、`UPDATE` 与 `WHERE` 中按方言绑定 JSON 语义（H2 使用 `? FORMAT JSON`，MySQL 使用 `CAST(? AS JSON)`）；PostgreSQL 使用原生 `JSONB` 列配 `String` 字段时，需在连接参数中配置 `stringtype=unspecified` 或注册自定义 `TypeHandler`。

## 模型和键

- 自定义结构注解 `@DbTable`、`@DbId`、`@DbPartitionKey` 与 9 个强类型列注解（`@DbString`、`@DbText`、`@DbJson`、`@DbInt`、`@DbDecimal`、`@DbFloat`、`@DbBool`、`@DbTime`、`@DbBinary`），不使用 JPA；不提供 Ignore、Version、逻辑删除或租户功能。
- `@DbTable` 显式填写表名；除 `@DbId` 外的每个持久化字段必须声明且仅声明一个 `@Db*` 列类型注解（`column` 留空时按 `Configuration.mapUnderscoreToCamelCase` 推导，`nullable` 默认 `false`，`dbDefault` 默认 `false`，`readOnly` 默认 `false`）。
- 所有非静态、非合成实例字段均持久化。`transient`/`final` 实例字段、字段遮蔽、重复列名、Java 类型与列注解不匹配（如 `Long` 未标 `IntSize.BIG`）在启动期拒绝。
- `@DbString` 支持 `String` 或 `Enum`；`@DbInt` 支持对应宽度的整型或已注册非默认整型 `TypeHandler`（非 `EnumTypeHandler`）的 `Enum`，并对 `IntSize.TINY`（`[-128, 127]`）与 `IntSize.SMALL`（`[-32768, 32767]`）在条件、更新与新增入口执行有符号值域校验。
- `@DbText` 使用 `TextSize` 四档语义容量：`TINY`（MySQL `TINYTEXT`）、`SMALL`（默认，MySQL `TEXT`）、`MEDIUM`（MySQL `MEDIUMTEXT`）、`LARGE`（MySQL `LONGTEXT`）；`@DbBinary` 使用 `BinaryKind` 四档：`VARBINARY`（默认，须显式正 `length`）、`SMALL_BLOB`（MySQL `BLOB`）、`MEDIUM_BLOB`（MySQL `MEDIUMBLOB`）、`LARGE_BLOB`（MySQL `LONGBLOB`）。各库物理列类型由内置方言归一化到逻辑档位（PostgreSQL `TEXT`/`BYTEA` 满足全部对应档位）。
- 恰好一个 `@DbId`，声明类型必须为包装类 `Long`（不可叠加列类型注解）；至多一个不同字段的 `@DbPartitionKey`（须非空、可写、无 `dbDefault`）。
- `readOnly = true` 列在 `insert` 时必须为 `null` 且 SQL 直接省略该列，在 `UpdateBuilder` 中禁止 `set`/`setNull`；`nullable = false` 且 `dbDefault = false` 的列在 `insert` 时不得为 `null`；所有 `nullable = false` 列在 `UpdateBuilder` 中均禁止 `setNull`（无论 `dbDefault` 是否为 `true`）。
- `IdMapper<E>` 使用 `Long`；`PartitionMapper<E, P>` 第一个参数为分区键 `P`（与 `@DbPartitionKey` 字段类型匹配），后接 `Long id` 或 `Set<Long> ids`；删除方法（`deleteById` / `deleteByIdsMax200` / `deleteByIdsSplit`）末尾统一必传非空 `DeleteCondition<E>`。
- ID 集合必须为 `Set`，实体新增集合为 `List`。
- 启动终检检查所有已注册 Mapper 对应的 `@DbTable` Entity，验证元数据、泛型、字段读写、`TypeHandler`，并对这些 Entity 对应的表执行 `COMPATIBLE` 向前兼容数据库 Schema 强校验（仅在当前 schema 或 PostgreSQL `search_path` 内解析未限定表名，不做跨 schema 通配回退；放行可空或带 `DEFAULT`/生成表达式的 DB 多余列以及更宽/更长的类型扩容并记录 `WARN` 漂移日志；若 JDBC 驱动返回 `columnNullableUnknown` 或 `DECIMAL_DIGITS` 为 `NULL` 则显式输出 `[MS-S-9001]` `WARN` 而非静默跳过或折算为 `0`；拦截表/列缺失、未映射的 `NOT NULL` 且无默认值列、缺少覆盖 `(id)` 或分区表 `(id)`/`(partitionKey, id)` 的非局部 `PRIMARY KEY`/`UNIQUE` 约束（含 PostgreSQL `INCLUDE` 覆盖唯一索引）、类型或 `StringKind.CHAR` 不兼容、长度/宽度/精度/`@DbText` 与 `@DbBinary` 分级容量/显式 `@DbTime(scale)` 小数秒变窄（`scale = -1` 不约束精度）、`nullable` 双向不一致、`@DbId` 自增与雪花双向不一致、`dbDefault = true` 无 DB `DEFAULT`、`readOnly = true` 不可由 DB 生成）。Row 投影模型在首次构建投影时验证并缓存。
- Spring Boot Starter 不提供动态多数据源路由，但支持容器中存在多个独立的 `SqlSessionFactory` / `DataSource`，并逐一为其完成注册、事务守卫与启动终检。
- 静态/合成字段禁止使用映射注解。业务 Mapper 只声明抽象方法，不允许重载、空/重复参数名或直接继承 `EntityMapper`。

## Mapper

公共 `EntityMapper`：`selectOneBy`、`selectRequiredOneBy`、`selectListBy`、`selectPageBy`、`existsBy`、`countBy`、`insert`、`insertListMax200`、`insertListSplit`、`updateBy`。
`IdMapper` / `PartitionMapper`：`selectById`、`selectRequiredById`、`selectByIdsMax200`、`selectByIdsSplit`、`deleteById`、`deleteByIdsMax200`、`deleteByIdsSplit`。
没有 `updateById`、`DeleteWrapper`、`deleteBy(wrapper)`、`remove`。

- 写入全部返回 `void`，内部严格比较 JDBC 返回条数，失败抛 `UnexpectedRowCountException`（`[MS-R-0002]`）。
- `insert` 单条期望 1，批量期望元素数量；`deleteById` 期望 1，批量删除期望键数量。删除操作一律按 `主键（+ 分区键）+ DeleteCondition<E>` 执行：通过 `Wrapper.ofDelete(E.class)` 构造（初始 `DeleteBuilder<E>` 不暴露 `build()`，须添加至少一个非键列条件切换为 `ConditionalDeleteBuilder<E>` 后调用 `build()`，或显式调用 `keyOnly()` 确认仅按键删除；禁止在删除条件中引用 `@DbId` 或 `@DbPartitionKey`，报 `[MS-Q-0004]`；允许 `readOnly = true` 字段用于状态/时间乐观锁校验；普通表与分区表均支持 `keyOnly()`）。
- `Max200` 最多 200 个元素，超过拒绝；`Split` 在切片执行前先对全量入参做只读预校验（含跨批次重复实体引用、ID/字段/分区键合法性），再按最多 200 条依次执行，遇到错误立即停止。
- 集合不能 `null`、不能空、不能含 `null`；声明 Jakarta `@NotNull`/`@NotEmpty`/`@Size` 等注解，并在入口执行相应校验。
- 框架 Mapper 接口保留空值和集合约束。生成的 SQL 由框架内部绑定，不要求声明 MyBatis 参数别名。
- 单条查询采用双方法语义（不返回 `Optional`）：
  - `@Nullable` 形式（`selectOneBy` / `selectById`）：未命中返回 `null`，命中 1 条返回记录，超过 1 条抛出 `TooManyResultsException`（`[MS-R-0005]`）。
  - `@NotNull` 必填形式（`selectRequiredOneBy` / `selectRequiredById`）：未命中抛出 `RecordNotFoundException`（`[MS-R-0001]`），超过 1 条抛出 `TooManyResultsException`（`[MS-R-0005]`）。
- 集合返回非 `null` `List`，全部未找到返回空列表，部分未找到只返回已有记录，不保证 ID 查询结果顺序。
- 框架生成的行查询会在返回前检查 Entity 字段上的 Jakarta `@NotNull`、`@NotEmpty`、`@NotBlank`、`@Size`、`@Pattern`、`@Min`、`@Max`、`@Positive`、`@PositiveOrZero`、`@Negative`、`@NegativeOrZero`、`@DecimalMin`、`@DecimalMax` 和 `@Digits`（其中 `@DecimalMin`/`@DecimalMax`/`@Digits` 支持 `Number` 与 `CharSequence`）。失败抛出 `StrictPersistenceException`（`[MS-R-0006]`，继承 `PersistenceException`），消息包含 Mapper、字段和规则名。`Part` 和 Row 投影只校验实际选中的字段；启动期若发现 Entity 字段上声明了不在支持清单内的 `jakarta.validation.constraints.*` 注解，或注解与字段 Java 类型不匹配，则直接报错。手写 XML 查询由业务负责校验结果。

## Wrapper

- `RowMapping` 描述查询取哪些字段，以及每一行映射成 Entity、`Part` 或 Row。
- `ofSelect(E.class)` 全字段返回 `E`；`ofSelect(E.class, R.class)` 根据 `R`（Row）字段投影返回 `R`；`ofPartSelect(E.class)` 必须先 `select` 字段，返回 `Part<E>`。
- `R`（Row）使用具体可变 JavaBean（JDK 17 基线），拒绝 `final`（含继承 `final`）实例字段与字段遮蔽（`[MS-B-0014]`）。字段名和类型与 `E` 对应，MyBatis 的写入类型须兼容。`E` 的引用类型字段对应的 Row 字段和写入参数均须保留对 `null` 的支持。
- `Part.get(E::getField)` 检查字段是否选中；已选 `NULL` 返回 `null`，未选字段报错（`[MS-Q-0007]`）；`Part.getRequired(E::getField)` 返回 `@NotNull` 值，字段未选中或值为 `null` 时均报错（`[MS-Q-0007]`），不暴露内部 Entity。
- 查询构建器按类型状态分离：`ofSelect(E.class)`、`ofSelect(E.class, R.class)` 与 `ofPartSelect(E.class).select(...)` 在未声明条件前绝不直接暴露终结方法，必须显式二选一：
  - 添加至少一个条件，切换为有条件构建器（`ConditionalSelectBuilder` / `ConditionalRowSelectBuilder`），才暴露 `one`/`list`/`page`（全实体还暴露 `count`/`exists`）；
  - 或在非分区表上显式调用 `noWhere()` 确认全表扫描范围，切换为终结型 `NoWhereSelectBuilder`（不可再追加条件，仅暴露有上限的 `list(limit, sorts...)` 与 `page(Paging, sorts...)`，不暴露 `one`/`count`/`exists`）。分区表（`@DbPartitionKey`）调用 `noWhere()` 立即拒绝（`[MS-Q-0006]`）；`UpdateBuilder` 不提供 `noWhere()`。
- `one` 的 SQL 由方言限制为最多两行。没有结果时 `selectOneBy` 返回 `null`、`selectRequiredOneBy` 抛出 `RecordNotFoundException`（`[MS-R-0001]`）；只有一条时返回记录；读到第二条时抛出 `TooManyResultsException`（`[MS-R-0005]`）。`list(limit, sorts...)` 必须显式传入 `limit`（`@Min(1) @Max(2000)`），按方言限行返回最多 `limit` 条记录。
- 部分查询（`ofPartSelect` 与 `ofSelect(E, R)`）不提供 `count`/`exists`。
- 终结方法构建不可变请求或条件（`DeleteCondition<E>` 可安全跨调用复用）并冻结 Builder，不执行 SQL；后续修改拒绝。集合和结构复制，任意业务值对象不深拷贝。
- 只支持未绑定的 JavaBean getter 方法引用，同一套 `SerializedLambda` 解析，不接受任意 Lambda 或字符串列名。
- 查询/更新请求及删除条件只能由 `Wrapper` 终结方法构建；`wrapper` 包内构造器与 `QueryAccess` 包边界校验共同封闭外部伪造入口。Builder 基类构造器不对业务子类开放。
- 条件仅 `AND`：`eq`/`ne`/`gt`/`ge`/`lt`/`le`/`between`/`in`/`notIn`/`isNull`/`isNotNull`/`likePrefix`；没有条件开关、`IfPresent`、`OR` 或分组、raw SQL。
- 普通条件值不得为 `null`；`between(getter, start, end)` 要求 `start <= end`（倒序区间直接拒绝）；`IN`/`NOT IN` 必须 `1..200` 个非 `null` 元素，超限不自动拆分。
- 仅提供可走索引的前缀匹配 `likePrefix`（`LIKE 'prefix%'`，自动右补 `%`），不暴露全模糊 `like` 与后缀匹配。输入中的 `%`、`_`、`!` 按字面转义（`ESCAPE '!'`），仅允许作用于 `@DbString` / `@DbText` 列，空文本/`null` 拒绝，不 trim。

## 排序和分页

- Builder 无 `orderBy` 方法，`list`/`page` 接收 `Sort...`；`Sort.asc`/`desc` 接收一个或多个 getter，重复字段或空 `Sort` 拒绝。
- `list` 默认无排序；分页默认 `id DESC`；业务已有 `id` 保留方向，缺失则补 `id DESC`。
- 分区分页默认 `id DESC, partitionKey DESC`；业务排序自动补齐缺失的完整键字段。
- `page` 统一接收 `page(Paging, sorts...)`（可通过 `Paging.of(pageNo, pageSize)` 或 `new Paging(pageNo, pageSize)` 构造）；`pageNo >= 1`、`pageSize` 为 `1..200`，声明 `@Min`/`@Max` 并实际校验。
- `Page` 包含 `records`/`total`/`pageNo`/`pageSize`，并提供 `Page.empty(...)`、`isEmpty()`、`map(Function)`（零拷贝分页元数据转换）、`getTotalPages()` 与 `hasNext()` 便捷方法。`records` 不允许含 `null` 元素（若 XML 标量分页返回 `NULL` 行，抛出含 Mapper 方法名与行索引的 `StrictPersistenceException` `[MS-R-0009]`）。`total` 为原查询分页前结果行数。
- 页码越界返回空 `records`，保留 `total` 和请求页码，不自动跳页。
- `count` 与记录查询分开执行，可能有并发不一致，不额外锁定快照。

## 更新、新增、事务

- 更新构建器按 SQL 语序做编译期状态分离：`UpdateBuilder` 仅暴露 `set`/`setNull`（至少赋值一列后切换为 `AssignedUpdateBuilder`），添加至少一个 `WHERE` 条件后切换为 `ConditionalUpdateBuilder`（不可再追加 `set`），才暴露 `expect`/`expectOne`；编译期杜绝无 `SET`、无 `WHERE` 与 `SET`/`WHERE` 混写。`set` 不接受 `null`，显式使用 `setNull`；重复赋值、更新 `@DbId`/`@DbPartitionKey`/`readOnly` 拒绝。
- `expectOne` 等于 `expect(1)`；`expect >= 1`，不支持预期 0 条。
- `expect(n)` 严格比较 JDBC 返回条数，不要求或限制 MySQL `useAffectedRows` 配置，不额外判断值有没有变，不执行额外计数或修正。
- 新增 ID 必须为 `null`；默认雪花插入前赋值，`AUTO` 由数据库生成并回填；若插入或 `insertListSplit` 任一批次失败，框架仅将本次调用由框架赋值的实体 ID 清回 `null` 以便回滚后重试（入口校验拒绝的调用方已有 ID 不会被篡改）。`dbDefault = true` 的 `null` 字段走 SQL `DEFAULT`，其余可空 `null` 字段按 `?` 绑定参数；分区键必须显式非 `null`。
- 默认 `SnowflakeIdGenerator` 采用 41 位时间戳 + 16 位节点 ID + 6 位序列号（跨毫秒随机起始序列 `0..15`），以序列位换取 65536 节点空间降低多实例无协调碰撞概率；单实例同步发号吞吐上限约 **48–64 ID/ms（约 5 万/秒）**，满足常规 OLTP，高吞吐批量写入或严格多实例防撞场景请注册自定义 `IdGenerator`。
- 框架注册时会在目标 `Configuration` 上开启 `returnInstanceForEmptyRow = true` 与 `callSettersOnNulls = true`（确保 `Part` 与 Row 投影正确处理全 `NULL` 行与字段默认值）；该配置作用于同一 `Configuration` 下的全部手写 XML 查询。
- 多行新增一批一条 `INSERT`，最多 200 行，`DEFAULT` 支持每行不同的空字段。
- 只回填 ID，不自动读取其他数据库默认值或生成列。
- 事务回滚不恢复 Java 对象中的 ID；失败后复用这些对象插入仍受“已有 ID 拒绝”约束。
- 所有经过框架写入拦截的 SQL，包括手写 XML 写入和游标返回的数据变更 SQL，执行前检查事务；框架不 `begin`/`commit`/`rollback`。
- 原生 `JdbcTransactionGuard` 检查 `autoCommit = false`（不验证 JDBC 连接与目标 `DataSource` 的归属关系）；Spring `SpringTransactionGuard` 检查对应 `DataSource` 上实际活跃的本地 JDBC 事务及连接归属，不只检查线程上是否有事务。
- `Split` 整体由调用方事务保证原子性，调用方不能吞掉异常后继续提交。
- 默认 `BATCH` 配置、实际 `BATCH` 写入均拒绝。

## 分区规则

- 全部 Wrapper 查询（`one`/`list`/`page`/`count`/`exists`）及 `updateBy` 必须包含 `@DbPartitionKey` 的 `eq` 或 `in` 条件。
- 按键查询首个参数必须携带非空 `partitionKey`（单分区精准路由）；按键删除必须携带非空 `partitionKey`、`id`/`ids` 与非空 `DeleteCondition<E>`（条件内禁止再引用 `@DbPartitionKey`/`@DbId`，无额外业务条件时使用 `Wrapper.ofDelete(E.class).keyOnly()`）；分区表新增必须填分区键。
- Wrapper 规则不推断任意手写 XML 的业务含义，跨分区复杂 SQL 或全表扫描由业务 XML 显式负责。

## XML 与启动终检

- 业务 SQL 写 XML，不支持业务 SQL 注解（包含重复 SQL 注解和重复 Provider 注解）；框架方法名称不能在 XML 或业务接口中覆盖/重载。
- 自动分页需要返回 `Page<R>` 且声明 `@Param("_page") Paging`。缺少 `_page` 或类型错误启动拒绝。
- 下划线开头 Mapper 参数名为框架保留；当前公开的是显式 `@Param("_page") Paging`。检查依据 MyBatis 实际解析的参数名，覆盖显式别名和开启 `useActualParamName` 时的实际参数名。
- 普通 `Paging` 参数可配 `List` 返回，由业务手写 `LIMIT`/`OFFSET`、`count` 并组装 `Page`，不触发自动分页。
- 自动分页 XML 只写查询主体、`ORDER BY`；插件不猜主键，不补排序。
- `COUNT` 以原查询作为子查询统计（`SELECT COUNT(*) FROM (...) strict_count`），保留联表、去重、分组和 `HAVING` 语义，不做移除 `JOIN` 等推测优化。
- 自动分页接口不关联自定义 count 方法。复杂统计优化由业务独立 count/list 处理。
- XML 数据变更必须使用正确的 `insert`/`update`/`delete` 标签，返回数据的 DML 使用 MyBatis `affectData="true"`；事务检查依据 MyBatis 声明的命令类型。
- **Wrapper 与手写 XML 防护边界**：

| 防护项 | 框架 Mapper / Wrapper | 手写 XML |
|---|---|---|
| 写事务强制检查与禁止 `BATCH` | 强制 | 强制（依据 statement 命令类型 / `affectData`） |
| 精确影响行数断言 | 强制（返回 `void`） | 由业务自行判断返回值 |
| 分区键条件强制 | 强制 | 由业务 SQL 自行负责 |
| 查询行数上限（`limit <= 2000`） | 强制 | 自动分页限 `pageSize <= 200`，其余由业务控制 |
| 返回行 Entity Jakarta 约束校验 | 强制 | 由业务自行负责 |
- 参数校验覆盖公开 API 使用的 5 类 `jakarta.validation.constraints.*` 约束，并在启动期校验允许清单与声明目标类型匹配（不匹配直接拒绝 `[MS-B-0010]`）：
  - `@NotNull`：任意类型；
  - `@NotEmpty`、`@Size`：`CharSequence`、`Collection`、`Map` 或数组；
  - `@Min`、`@Max`：`Number`（含基本数值类型）；
  - 容器元素类型注解仅支持单类型参数 `Collection`（如 `List<@NotNull Long>`、`Set<@Min(1) Integer>`），套用同一套 5 类约束与目标类型规则；非 `Collection` 泛型参数上的 Jakarta 约束在启动期拒绝。它不是完整的 Bean Validation provider，不隐式递归验证 Entity 字段注解。
- 框架接口只声明契约，不定义 `default` 方法实现。
- 启动校验分为注册时的局部检查（`StrictMybatis.register`）和 XML 加载后的最终检查（`StrictMybatis.validate`）。Spring / Boot 自动完成最终检查；原生接入在打开会话前显式调用 `StrictMybatis.validate`。

## 异常与错误码

- 全部框架异常消息与告警日志统一以 9 字符编码前缀输出：`[MS-<阶段>-<4位数字>] <文案>`（阶段分 `B`/`S`/`Q`/`R`；`0001..8999` 为 `ERROR`，`9001..9999` 为 `WARN`），完整码表见 [error-codes.md](error-codes.md)。
- 异常体系采用克制薄封装：
  - `StrictPersistenceException`（继承 MyBatis `PersistenceException`，暴露 `getErrorCode()`）：框架运行期持久层契约失败基类（含读结果 Jakarta 约束违约 `[MS-R-0006]`）。
  - `RecordNotFoundException`（继承 `StrictPersistenceException`）：必填单条查询未命中记录（`[MS-R-0001]`）。
  - `UnexpectedRowCountException`（继承 `StrictPersistenceException`，暴露 `getExpectedRows()` / `getActualRows()`）：写入影响行数与预期不符（`[MS-R-0002]`），消息包含原始 Mapper 全限定方法名、预期条数和 JDBC 实际条数（例如 `[MS-R-0002] io.github.subtrum.mybatisstrict.tests.support.UserMapper.updateBy: expected 1 row(s), JDBC returned 0; caller must roll back`）。
- `Split` 操作显示调用方的 `Split` 方法名；预期、实际条数属于失败的当前批次。
- 写入缺少事务保留 MyBatis `TransactionException`（`[MS-R-0003]`），保留 Mapper 方法名和事务拒绝原因。
- 单条查询命中多行抛出 MyBatis `TooManyResultsException`（`[MS-R-0005]`，消息包含 Mapper 全限定方法名与命中条数，且优先于单行读结果 Jakarta 校验）；参数/模型/启动错误使用 `IllegalArgumentException`；冻结 Builder 后修改、`AUTO` 主键未回填（`[MS-R-0007]`）、雪花时钟回拨/超时（`[MS-R-0008]`）及非法运行期状态使用 `IllegalStateException`。
- **异常外层包装与消费方式**：上述运行期异常由 MyBatis `Executor` 拦截器内部抛出，受 MyBatis 与 Spring 标准异常包装机制约束：
  - 原生 MyBatis（`DefaultSqlSession`）调用 Mapper 时，最外层抛出 `PersistenceException`；
  - Spring（`SqlSessionTemplate` / `MyBatisExceptionTranslator`）调用 Mapper 时，最外层抛出 `MyBatisSystemException`；
  - 语义异常（`RecordNotFoundException`、`UnexpectedRowCountException`、`TooManyResultsException`、`StrictPersistenceException`、`TransactionException` 等）及其 `getErrorCode()`、`getExpectedRows()`、`getActualRows()`、`[MS-R-NNNN]` 编码与 Mapper 方法名完整保留在 `Throwable.getCause()` 链中。
  - **消费建议**：不要在 Mapper 调用边界直接 `catch (RecordNotFoundException e)` 或 `catch (UnexpectedRowCountException e)`（会被外层包装遮蔽），应捕获 `PersistenceException` / `MyBatisSystemException`（或 `RuntimeException`）后使用框架内置工具 `StrictExceptions.find(e, RecordNotFoundException.class)` 与 `StrictExceptions.errorCode(e)` 提取语义异常或 9 字符错误码：
    ```java
    RecordNotFoundException notFound = StrictExceptions.find(ex, RecordNotFoundException.class);
    String code = StrictExceptions.errorCode(ex); // 例如 "MS-R-0001"、"MS-R-0005"、"MS-Q-0008"
    ```
- 数据库驱动产生的 `SQLException` 继续由 MyBatis/Spring 原有流程处理，不把契约失败伪装成 `SQLException`。

## 公开 API、SPI 与演进基线

- **业务公开 API**（稳定消费入口）：`annotation.*` 注解与枚举、`StrictMybatis`、`StrictSpring`、`IdMapper` / `PartitionMapper`（及继承的 `EntityMapper` 契约）、`Wrapper`、`DeleteCondition`、`Sort`、`Part`、`Paging`、`Page`、`StrictExceptions`、`StrictPersistenceException` / `RecordNotFoundException` / `UnexpectedRowCountException`、`StrictAutoConfiguration`。
- **受控 SPI 扩展点**（仅限以下接口允许业务实现或替换）：`IdGenerator`（默认实现 `SnowflakeIdGenerator`）与 `TransactionGuard`（默认实现 `JdbcTransactionGuard` / `SpringTransactionGuard`）。不开放第三方方言 SPI、拦截器内部钩子或请求伪造入口。
- **可见但非扩展点的类型**：`wrapper` 包中的 Builder/Request 类型、`Part` 实现、Starter 标记类（`StrictBoot3Starter` / `StrictBoot4Starter`）仅作编译期类型状态与模块声明载体，禁止业务继承或自定义实现；`io.github.subtrum.mybatisstrict.internal.*` 属内部实现，随时可能调整且不承诺兼容性。
- **版本与兼容承诺（0.x 基线）**：
  - 9 字符错误码 `MS-{B|S|Q|R}-NNNN` 一旦引入永不复用；具体诊断文案可能补充上下文，消费方应优先按语义异常类型、错误码（`getErrorCode()` 或 `[MS-X-NNNN]` 前缀）及结构化属性（如 `getExpectedRows()` / `getActualRows()`）识别，而非精确匹配整句文案；
  - `0.x` 期间允许在发布说明与本契约同步记录的前提下收紧启动期校验、调整默认值或演进 API；任何影响现有启动通过率、异常外层包装或方法签名的变更必须在同版本变更记录与本规范中显式说明迁移方式。
