# MyBatis Strict

简体中文 | [English](README.en.md) | [官方文档](https://subtrum.github.io/mybatis-strict/) | [完整契约](docs/contract.md)

`mybatis-strict` 是一款基于 MyBatis 3.6 扩展的 ORM 增强框架，面向单表操作提供代码级增删改查与全流程严格校验。它的命名灵感来自 JavaScript 的 `'use strict'`。与市面上追求大而全、高自由度的同类框架不同，它刻意做得更内敛、更严格，走**小而美**的路线。

它结合了多年开发经验中积累的数据库操作规范，并参考阿里云 DMS 等数据管控平台对提交 SQL 的约束，把原本靠人工评审、上线审核甚至线上故障才暴露的风险层层前移，用框架约束替代人工自觉。

在 AI 协作开发场景下，`mybatis-strict` 将单表操作固定为统一的规范写法，并把数据库 DDL 的核心约束融进源码；单表写法或库表契约一旦出错，在编译、启动和单测阶段就会直接报错。这样 AI 看源码就能读懂约定，生成的代码质量更高，也能大幅减少人工 Review 的精力。

- **运行基线**：JDK 17+ / MyBatis 3.6
- **集成方式**：推荐 Spring Boot 3.5 / 4.2 Starter
- **数据库支持**：CI 基线覆盖 **MySQL 8.4** 与 **PostgreSQL 17**；**OceanBase 4.3.5**（MySQL 模式）已实测通过，其他协议兼容数据库可复用对应方言，本地单测支持 **H2**
- **开源协议**：MIT + NO CLAUDE License (MITNC-1.0)
- **在线文档**：[https://subtrum.github.io/mybatis-strict/](https://subtrum.github.io/mybatis-strict/)

## 设计初衷

做 `mybatis-strict`，源于目前主流开源持久层框架在真实团队协作与 AI 编程下反复暴露的 4 类问题：

1. **写法过于自由，风格极易分裂**：同一条单表查询可以写成 `@Select` 注解、XML、字符串 `QueryWrapper` 或链式 Wrapper；多人协作或 AI 换个会话上下文，仓库里很快混出多种风格。
2. **高危操作缺少硬护栏，单测全绿、线上出事**：框架允许空条件拉全表、动态条件为空时全表改删、忽略写操作影响行数，也允许无事务“裸写”；问题在编译和单测阶段不报错，数据量一上来才在线上爆发。
3. **库表约束不在源码里，AI 与人只能靠猜**：普通实体类不表达哪些列 `NOT NULL`、长度精度多少、哪些有数据库默认值或只读属性；部分列查询仍返回完整实体对象，导致业务代码堆满无意义的判空和防御性代码。
4. **代码与真实库表脱节，变更全靠人工核对**：表列缺失、类型/容量变窄、可空性不一致或漏带分区键，应用启动时一概不报，只能等到线上真正走到那条 SQL 才炸。

## 严格在哪里

`mybatis-strict` 把数据层规则拆进**编译期、启动期、运行期**三个阶段：能靠编译器拦住的绝不留到启动，能靠启动核验的绝不留到线上。

### 1. 编译期：收窄写法，把约束写进代码

- **只留最小且唯一的写法**：新增和按主键查直接调 `Mapper`，条件构造统一用强类型 Lambda `Wrapper`，编译期挡掉无条件全表改删和原始 SQL 拼接；复杂 SQL 统一写到 Mapper XML（禁用 `@Select` / `@Update` 等 SQL 注解）。
- **模型与表类型边界清晰**：严格区分单表完整实体（`Entity`）、只读行对象（`Row`）和动态部分列结果（`Part<E>`）；普通表与分区表分设 `IdMapper<E>` 与 `PartitionMapper<E, P>`，强制分区操作带上分区键。
- **显式声明库表与空值契约**：9 个强类型 `@Db*` 注解直接声明列类型、长度、精度、可空性、默认值与只读属性；单查对称提供 `@Nullable select*` 与 `@NotNull selectRequired*`，让人、IDE 和 AI 直接读懂契约。

### 2. 启动期：核验代码契约，并与真实库表对账

- **全量核验代码契约**：应用启动时统一检查实体映射、Mapper 接口定义、入参规则和 XML 绑定，违规定义直接阻断启动。
- **直连数据库做 Schema 对账**：自动拉取真实数据库元数据，与代码里的实体定义逐列比对表列存在性、类型与容量兼容性、可空性、主键策略及 `dbDefault` / `readOnly` 对应库侧默认值，提前暴露代码和表结构不一致。

### 3. 运行期：守住每次读写的硬性底线

- **请求边界与防呆校验**：执行前自动拦截非法入参、倒置区间、不匹配的列操作以及超出上限的批量查询和写入（`list` 上限 `2000`，单批键查询与写入上限 `200`，大批量显式走 `*Split`）；读取 `Part<E>` 未选中字段直接抛 `[MS-Q-0007]`。
- **事务、行数与结果校验**：所有写操作（含手写 XML 写操作）强制要求在调用方已开启的事务内执行；内置写操作全部返回 `void` 并强制核对 JDBC 影响行数，不符即抛 `UnexpectedRowCountException`（`[MS-R-0002]`）交由外层事务回滚；内置查询返回的数据行自动校验 Jakarta 约束，全部异常携带结构化错误码 `[MS-X-NNNN]`。

## 支持范围与硬性前提

`mybatis-strict` 不提供关闭默认校验的配置开关。如果现有库表或团队习惯与下列前提冲突，不建议强行接入（完整边界说明见 [支持与限制](https://subtrum.github.io/mybatis-strict/why/boundaries)）：

| 数据库 | 支持状态 | 说明 |
| :--- | :---: | :--- |
| MySQL | 原生支持 | CI 覆盖 8.4 |
| PostgreSQL | 原生支持 | CI 覆盖 17 |
| OceanBase（MySQL 模式） | 协议兼容 | 实测覆盖 4.3.5（MySQL 方言，支持 `PartitionMapper` 分区表） |
| PolarDB / TiDB | 协议兼容 | 复用对应 MySQL / PostgreSQL 方言 |
| H2 | 原生支持 | 仅用于本地单元测试 |

**四条不可关闭的工程前提：**

1. **主键固定为有序 `Long`**：默认内置轻量雪花算法（支持通过 `IdGenerator` SPI 替换），可选 `IdStrategy.AUTO`；不支持 UUID、字符串主键或任意复合主键（分区表固定为 `@DbPartitionKey` + `Long` 主键）。
2. **仅允许 `Wrapper` 与 XML**：启动期禁止 SQL 注解，运行期禁止 `ExecutorType.BATCH`；同一 `SqlSessionFactory` 不与普通 MyBatis / MyBatis-Plus Mapper 混用。
3. **写操作强制事务与行数断言**：框架不托管事务，也不提供逻辑删除、多租户重写或动态多数据源路由。
4. **启动期必须直连数据库**：库不可达或元数据不兼容直接阻断启动。

## 快速上手（Spring Boot）

### 1. 引入依赖

导入 BOM 并按 Spring Boot 版本选择对应 Starter（3.5.x 用 `mybatis-strict-spring-boot3-starter`，4.2.x 用 `mybatis-strict-spring-boot4-starter`）：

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

### 2. 定义实体与 Mapper

```java
@DbTable("users")
public class UserEntity {
    @DbId // 有序 Long 主键，默认雪花算法；自增使用 @DbId(IdStrategy.AUTO)
    private Long id;

    @DbString(value = 64, column = "display_name") // VARCHAR(64)，显式指定列名；默认 NOT NULL
    @NotBlank // 框架生成的行查询返回时自动校验
    private String userName;

    @DbInt(dbDefault = true) // INT, NOT NULL；新增为 null 时走 SQL DEFAULT，更新禁止 setNull
    private Integer status;

    @DbDecimal(precision = 18, scale = 2, dbDefault = true)
    private BigDecimal balance;

    @DbBool(dbDefault = true)
    private Boolean active;

    @DbJson(nullable = true) // JSON/JSONB 列，显式可空
    private String profileJson;

    @DbTime(readOnly = true) // 数据库生成只读时间：新增必为 null（自动省略），更新禁止修改
    private Instant createdAt;
    // 无参构造 + 标准 JavaBean getter / setter
}

@Mapper
public interface UserMapper extends IdMapper<UserEntity> {}
```

分区表实体加上 `@DbPartitionKey` 并继承 `PartitionMapper<E, P>`：

```java
@DbTable("orders")
public class OrderEntity {
    @DbId
    private Long id;

    @DbPartitionKey // 必传非空分区键；禁止 dbDefault、readOnly 及更新
    @DbString(32)
    private String tenantId;

    @DbDecimal(precision = 18, scale = 2)
    private BigDecimal amount;

    @DbTime(readOnly = true)
    private Instant createdAt;
    // 无参构造 + 标准 JavaBean getter / setter
}

@Mapper // 按键查询/删除必须同时传入分区键与主键，如 selectById(tenantId, id)
public interface OrderMapper extends PartitionMapper<OrderEntity, String> {}
```

### 3. 核心 CRUD 示例

```java
// 单查：selectOneBy 返回 @Nullable；selectRequiredOneBy 未命中抛 RecordNotFoundException [MS-R-0001]
var userQuery = Wrapper.ofSelect(UserEntity.class)
    .eq(UserEntity::getId, id)
    .eq(UserEntity::getActive, true)
    .one();
UserEntity user = userMapper.selectRequiredOneBy(userQuery);

// 条件列表（显式上限 1..2000；非分区表无条件查询需显式调 .noWhere()）
var listQuery = Wrapper.ofSelect(UserEntity.class)
    .eq(UserEntity::getStatus, 1)
    .likePrefix(UserEntity::getUserName, "sub") // 仅开放走索引的前缀匹配
    .list(200, Sort.desc(UserEntity::getId));
List<UserEntity> activeUsers = userMapper.selectListBy(listQuery);

// 只读行对象（Row）指定列查询 + 稳定分页（自动补齐主键防排序抖动）
var pageQuery = Wrapper.ofSelect(UserEntity.class, UserSummaryRow.class)
    .eq(UserEntity::getStatus, 1)
    .page(Paging.of(1, 20), Sort.desc(UserEntity::getCreatedAt));
Page<UserSummaryRow> page = userMapper.selectPageBy(pageQuery);

// 动态部分列查询：读未选字段直接抛 [MS-Q-0007]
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
    // 1. 新增（id 插入前必为 null；超过 200 行的大批量用 *Split 同事务切片写入）
    userMapper.insert(user);
    userMapper.insertListSplit(batch);

    // 2. 更新（编译期强制 SET -> WHERE -> expect 顺序；行数不符抛 UnexpectedRowCountException [MS-R-0002]）
    var updateOne = Wrapper.ofUpdate(UserEntity.class)
        .set(UserEntity::getStatus, 2)
        .set(UserEntity::getActive, true)
        .eq(UserEntity::getId, id)
        .eq(UserEntity::getStatus, 1)
        .expectOne();
    userMapper.updateBy(updateOne);

    // 3. 条件删除（无通用 DeleteWrapper：必传主键 + DeleteCondition，或显式 .keyOnly()）
    DeleteCondition<UserEntity> inactiveGuard = Wrapper.ofDelete(UserEntity.class)
        .eq(UserEntity::getActive, false)
        .build();
    userMapper.deleteById(inactiveUserId, inactiveGuard);
}
```

> 运行期异常在 Mapper 边界会被 MyBatis 包装为 `PersistenceException`、被 Spring 包装为 `MyBatisSystemException`，请使用 `StrictExceptions.find(ex, ...)` 与 `StrictExceptions.errorCode(ex)` 提取语义异常和错误码（完整码表见 [docs/error-codes.md](docs/error-codes.md)）。

### 4. 运行完整示例工程

主仓库内置了 Spring Boot 4 示例模块 [mybatis-strict-sample](mybatis-strict-sample)（需 JDK 17+ 与 Maven 3.9+）：

1. 在目标库中执行 `mybatis-strict-sample/src/main/resources/schema-mysql.sql`（或 `schema-postgresql.sql`）。
2. 在仓库根目录打包并运行：

```sh
mvn -pl mybatis-strict-sample -am package -DskipTests

STRICT_JDBC_URL='jdbc:mysql://127.0.0.1:3306/demo?useSSL=false&allowPublicKeyRetrieval=true' \
STRICT_JDBC_USER='demo_user' \
STRICT_JDBC_PASSWORD='your_password' \
java -jar mybatis-strict-sample/target/mybatis-strict-sample-0.1.0.jar
```

## AI 协作与文档导航

### 一键安装官方 Skill

在业务项目中使用 Cursor、Claude Code、Codex 等 AI 工具时，可直接安装官方 Skill（或提供根目录的 [llms.txt](llms.txt)）：

```sh
npx skills add subtrum/mybatis-strict
npx skills update
```

### 深入阅读

- **官方文档站**：[项目总览](https://subtrum.github.io/mybatis-strict/) · [Spring Boot 快速开始](https://subtrum.github.io/mybatis-strict/getting-started/spring-boot) · [实体与注解](https://subtrum.github.io/mybatis-strict/guide/entity-annotations) · [Wrapper 用法](https://subtrum.github.io/mybatis-strict/guide/query-and-projection) · [Mapper 与分区表](https://subtrum.github.io/mybatis-strict/guide/partition-table) · [错误码与排错](https://subtrum.github.io/mybatis-strict/reference/error-codes) · [AI 协作开发](https://subtrum.github.io/mybatis-strict/ai/overview)
- **仓内规范文档**：[完整契约](docs/contract.md) · [分层架构](docs/architecture.md) · [错误码表](docs/error-codes.md) · [测试指南](docs/testing.md)

## 本地构建与开源协议

运行基线为 **JDK 17+**；完整构建（含 Spotless 格式化检查）需要 **JDK 21+** 与 **Maven 3.9+**。

```sh
# 内存 H2 快速契约测试套（无需外部数据库）
mvn test -Pfast-tests
```

参与贡献请参考 [AGENTS.md](AGENTS.md) 与 [CONTRIBUTING.md](CONTRIBUTING.md)。

本项目采用 MIT + NO CLAUDE License (MITNC-1.0) 协议，详见 [LICENSE](LICENSE)。
