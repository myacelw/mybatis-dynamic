# mybatis-dynamic 仓库概览

> 面向团队知识与后续任务的仓库说明。内容基于对当前工作副本代码的实际阅读（分支 `trae/agent-d2c9e953e0a21baf`，提交 `90a3d15`）。
> 说明：本次梳理所在沙箱未安装 JDK/Maven（`java`、`mvn` 均不可用），因此**构建与测试命令均取自 pom、CI 配置和文档，未在本机实际执行**；其余关于代码结构的结论均来自源码。

---

## 1. 项目定位与主要功能

**定位**：`mybatis-dynamic` 是构建在 MyBatis 之上的“动态 ORM”。核心思路是把 **Java 类当作模型（Model）的唯一事实来源**：框架读取注解与字段类型，推导出表/列/索引定义，在启动或运行时与数据库真实结构做差异比对并生成 DDL；数据访问则通过**无 XML 的链式 API** 完成。

- Maven 坐标：`io.github.myacelw:mybatis-dynamic`，版本由 `${revision}` 控制（当前 `1.0.0-SNAPSHOT`），见 [pom.xml](file:///workspace/mybatis-dynamic-9p97cwlb/pom.xml#L7-L52)。
- 会发布的制品是 `mybatis-dynamic-core`（可脱离 Spring 使用）、`mybatis-dynamic-spring`（Spring Boot 自动配置）、`mybatis-dynamic-draw`（可视化）；`sample` 不发布（显式 `maven.deploy.skip`，并在发布插件的 `excludeArtifacts` 中被排除）。

主要能力与对应实现位置：

| 能力 | 说明 | 主要实现 |
| --- | --- | --- |
| 代码优先 DDL | 由模型推导表结构，生成差异计划后执行（增列/改列/加索引/改注释） | `ModelService.update` → `ModelToTableConverter` → `TableManager.getUpdatePlan/executePlan`，[ModelServiceImpl.java](file:///workspace/mybatis-dynamic-9p97cwlb/core/src/main/java/io/github/myacelw/mybatis/dynamic/core/service/impl/ModelServiceImpl.java#L95-L120) |
| DDL 干跑与留痕 | `ddl.dry-run` 只打印/落盘不执行；`ddl.log-path` 写 `.sql` 日志 | `DDLFileLogger` 调用点同上 L106-L117 |
| 运行时建模 | 运行时 `register/unregister`、由 JSON 加载模型并建表 | `ModelService`、[ModelDataLoader.java](file:///workspace/mybatis-dynamic-9p97cwlb/core/src/main/java/io/github/myacelw/mybatis/dynamic/core/service/ModelDataLoader.java#L60-L85) |
| 链式 CRUD/查询 | `queryChain()/pageChain()/updateChain()/fillChain()` 等 20+ 种链 | `core/service/chain/*` |
| 关系映射 | `@ToOne`/`@ToMany`/`@SubTypes`，隐式 join、递归树查询 | `Class2ModelTransferImpl`、`QueryNode`、`QueryRecursiveTreeExecution` 等 |
| 无 XML 执行 | 运行时拼 SQL 并动态注册 `MappedStatement` | [MybatisHelperImpl.java](file:///workspace/mybatis-dynamic-9p97cwlb/core/src/main/java/io/github/myacelw/mybatis/dynamic/core/database/impl/MybatisHelperImpl.java#L246-L299) |
| 逻辑删除 | 逻辑删除字段固定为 `deleteFlag`（默认 0），删除默认为逻辑删除 | [Model.java](file:///workspace/mybatis-dynamic-9p97cwlb/core/src/main/java/io/github/myacelw/mybatis/dynamic/core/metadata/Model.java#L37-L37)、`DataManager.delete(id, forcePhysicalDelete)` |
| 字段填充与审计 | 创建人/修改人/创建时间/更新时间 | `service/filler/*`、`spring/filler/*`、`BaseEntity` |
| 数据变更拦截 | insert/update/delete（含批量、按条件）前后钩子 | `DataChangeInterceptor` |
| 字段级权限 | `PermissionGetter` + `CurrentUserHolder` | `ModelServiceImpl.createDataManager/getPermission` |
| 零代码 REST | `GET/POST/PUT/DELETE /api/dynamic/{modelName}` | [DynamicModelController.java](file:///workspace/mybatis-dynamic-9p97cwlb/spring/src/main/java/io/github/myacelw/mybatis/dynamic/spring/controller/DynamicModelController.java#L20-L65) |
| 模型关系可视化 | 后端产出 ELK 布局图数据，前端 AntV X6 渲染 | `draw` 模块 [DrawController.java](file:///workspace/mybatis-dynamic-9p97cwlb/draw/src/main/java/io/github/myacelw/mybatis/dynamic/draw/controller/DrawController.java#L29-L70) |
| 多数据库方言 | Mysql / Postgresql / Oracle / H2 / OceanBase | `database/dialect/*` + SPI 注册 |
| 向量检索 | `VECTOR` 类型、`VectorRetrievalCommand`、MySQL 专用 TypeHandler | `VectorRetrievalExecution`、`VectorTypeHandlerForMysql` |
| 初始化数据 | `mybatis-dynamic.init-data-files` 支持 JSON 灌数 | `DynamicModelAutoConfiguration#InitModelDataConfiguration`、`ModelDataLoader.initModelData` |

---

## 2. 技术栈与关键依赖

构建：Maven 多模块，**无 Maven Wrapper**（仓库内没有 `mvnw`/`.mvn`），需本机安装 Maven。

| 依赖 | 版本 | 作用域/位置 | 备注 |
| --- | --- | --- | --- |
| `maven.compiler.release` | 8 | 根 pom | **源码必须保持 Java 8 语法** |
| `org.mybatis:mybatis` | 3.5.19 | core compile | 执行引擎底座 |
| `com.github.yitter:yitter-idgenerator` | 1.0.6 | core compile | 雪花 ID |
| `slf4j-api` / `jackson-datatype-jsr310` | 由 Spring Boot BOM 管理 | core compile | `jsr310` 用于 `LocalDateTime` |
| `jackson-dataformat-yaml` | BOM | core **test** | 测试用 YAML |
| `lombok` | 1.18.30 | 各模块 `optional` | 全仓库大量使用 |
| `mybatis-spring-boot-starter` | 2.3.2 | spring **provided** | JDK17+ profile 改为 4.0.1 |
| `spring-boot-starter-web` | 2.6.7 | spring **provided**；draw/sample **compile** | |
| `springdoc-openapi-common` | 1.8.0 | spring provided | 仅用于 Swagger `operationId` 去重 |
| `springdoc-openapi-ui` / `-starter-webmvc-ui` | 1.8.0 / 3.0.1 | spring、sample（按 JDK profile 切换） | JDK8 vs JDK17 两套 |
| `org.eclipse.elk:org.eclipse.elk.alg.layered` | 0.9.1 | draw compile | 图布局 |
| H2 / MySQL / PostgreSQL / OceanBase 驱动 | 2.4.240 / 9.5.0 / 42.7.8 / 2.4.16 | 默认 **test**；H2 在 sample 为 compile | |
| `junit-jupiter` / `mockito-inline` | 5.8.2 / 4.5.1 | test | |

**JDK 版本策略（重要）**：根 pom 用 activation `<jdk>[17,)</jdk>` 的 `jdk17` profile 把 `springboot.version` 抬到 **4.0.1**，`mybatis-spring-boot.version` 也变 4.0.1（[pom.xml](file:///workspace/mybatis-dynamic-9p97cwlb/pom.xml#L122-L132)）；`spring`、`sample` 模块另有 `jdk8`/`jdk17` profile 切换 springdoc 和测试 Web 依赖。发布 CI 使用 JDK 17。

---

## 3. 目录与模块结构

```
mybatis-dynamic/
├── pom.xml                     # 聚合 + dependencyManagement + release/JDK17 profile
├── core/                       # 引擎（256 个主源码文件，约 2.2 万行）
├── spring/                     # Spring Boot 集成（21 个主源码文件，约 2.3 千行）
├── draw/                       # 可视化（9 个 Java 文件 + 静态前端）
├── sample/                     # 示例应用（16 个主源码文件）
├── docs/                       # mkdocs 文档站源码（en 在根，zh 在 docs/zh）
├── skills/mybatis-dynamic/     # 给 AI/新人的 API 速查与示例（SKILL.md + resources）
├── scripts/split_md.py         # 文档拆分小工具
├── hooks.py / mkdocs.yml       # 文档站构建钩子与配置
├── .github/workflows/          # publish.yml（打 tag 发版）、deploy-docs.yml（master 发文档）
├── .sisyphus/notepads/         # 历史任务笔记（已入库，含少量踩坑记录）
├── README.md / README_CN.md / CONTRIBUTING.md / AGENTS.md
```

模块依赖方向：`sample → (spring, draw)`，`spring → core`，`draw → core`。core 不依赖 Spring。

`core` 内部包职责（`io.github.myacelw.mybatis.dynamic.core`）：

| 包 | 职责 |
| --- | --- |
| `annotation` | 对外注解：`@Model`、`@IdField`、`@BasicField`、`@ToOne`、`@ToMany`、`@SubTypes`、`@GroupField`、`@IgnoreField`、`@ExtProperty`、`@partition.*` |
| `metadata` | 元数据模型：`Model`、`TableDefine`、`field/*`、`table/*`（`Table`/`Column`/`Index`）、`query/*`（`Condition`、`Page`、`Join`、`OrderItem`）、`partition/*`、`enums/*`、`vo/*` |
| `database` | `TableManager`（DDL 计划/执行/改名/删表）、`MybatisHelper`（SQL 执行）、`DataBaseMetaDataHelper`（读库元数据）、`dialect/*`（5 种方言，SPI） |
| `service` | 对外门面 `ModelService`、数据门面 `DataManager`、`ModelServiceBuilder`、`chain/*`、`command/*`、`execution/*`、`handler/*`（列类型推导）、`filler/*`、`impl/*`（各实现） |
| `event` | 模型/数据事件与 `EventListener` |
| `exception` | 分层异常：`model`、`crud`、`data`、`database` 四类子包 + `BaseException` |
| `ext` / `typehandler` / `util` | 扩展属性 Bean、MyBatis TypeHandler、工具（含 `lambda` 方法引用、`sequence` 雪花、`tuple`） |

`core/src/main/resources/META-INF/services/` 下有三个 SPI 声明：`DataBaseDialect`、`Execution`、`Sequence`。

---

## 4. 构建 / 测试 / 运行

### 4.1 构建与安装

```bash
# 全量构建并安装到本地仓库（AGENTS.md / CONTRIBUTING.md 的约定命令）
mvn clean install

# 跳过测试快速构建
mvn clean install -DskipTests

# 只构建某模块及其依赖
mvn -pl core -am clean install
```

注意：
- 版本号不是硬编码，使用 `${revision}` + `flatten-maven-plugin`，发布时通过 `-Drevision=x.y.z` 注入。
- 团队笔记里记录过“Lombok 增量构建异常 → `mvn clean` 解决”（`.sisyphus/notepads/join-inner/learnings.md`），遇到莫名的 getter/setter 缺失先 `mvn clean`。

### 4.2 测试

```bash
mvn test                                  # 全部模块
mvn -pl core test                         # 仅 core
mvn -pl core -Dtest=QueryExecutionTest test
mvn -pl sample -am test                   # sample 的 3 个 Spring 集成测试（-am 连带构建 core/spring/draw）
```

测试规模：core 62 个测试源文件（含 `BaseExecutionTest`、`TableServiceBuildUtil` 等辅助类）、spring 3 个（含 `TestApplication`）、sample 3 个、draw 无测试。

- core 测试基类 [BaseExecutionTest.java](file:///workspace/mybatis-dynamic-9p97cwlb/core/src/test/java/io/github/myacelw/mybatis/dynamic/core/service/execution/BaseExecutionTest.java#L38-L69) 每个用例用**随机库名的 H2 内存库**（`jdbc:h2:mem:<Class>_<uuid>;MODE=MySQL`），并从 `core/src/test/resources/models.json`、`data.json` 动态建模型和灌数。
- 但 [TableServiceBuildUtil.java](file:///workspace/mybatis-dynamic-9p97cwlb/core/src/test/java/io/github/myacelw/mybatis/dynamic/core/TableServiceBuildUtil.java#L65-L105) 里写死了本地 MySQL/PostgreSQL/OceanBase 连接（`127.0.0.1:3306/5432/2881`），一旦把枚举切到这些库就会连真实实例。

### 4.3 运行示例应用

```bash
# 方式一：进 sample 目录（AGENTS.md 给的命令）
cd sample && mvn spring-boot:run

# 方式二：从根目录带依赖构建后启动
mvn -pl sample -am spring-boot:run

# 方式三：打包后运行（sample 配置了 spring-boot-maven-plugin repackage）
mvn -pl sample -am package -DskipTests
java -jar sample/target/mybatis-dynamic-sample-1.0.0-SNAPSHOT.jar
```

启动后：
- 服务端口 `8080`（[application.yml](file:///workspace/mybatis-dynamic-9p97cwlb/sample/src/main/resources/application.yml#L41-L45)），视图/接口按需访问。
- 数据库为 **H2 文件库** `jdbc:h2:./test;MODE=MySQL...`，会在**启动目录**下生成 `test.mv.db`（已在 `.gitignore` 忽略 `*.mv.db`）。
- H2 控制台默认开启：`http://localhost:8080/h2-console`。
- 零代码 REST：`/api/dynamic/{modelName}`（如 `/api/dynamic/Dic`）。
- 模型图：`/draw/index.html` 静态页 + `/draw/data/draw.json`、`/draw/data/displayModes.json`、`/draw/data/moduleGroups.json`。
- 示例里的 `CurrentUserHolder` 返回固定 `"admin"`（[Application.java](file:///workspace/mybatis-dynamic-9p97cwlb/sample/src/main/java/io/github/myacelw/mybatis/dynamic/sample/Application.java#L19-L22)），填充器据此写创建人/修改人。

### 4.4 文档站

```bash
pip install mkdocs-material mkdocs-static-i18n
mkdocs serve            # 本地预览
mkdocs gh-deploy --force
```

文档为 `mkdocs-static-i18n` 的 folder 结构：英文在 `docs/` 根目录、中文在 `docs/zh/`；导航在 `mkdocs.yml` 中**显式列出**，新增页面必须手动加 nav 才可见。`hooks.py` 负责把 `i18n-nav.js` 复制到构建产物。

### 4.5 发布

打 `v*` tag 触发 `.github/workflows/publish.yml`：`mvn clean deploy -P release -DskipTests -Drevision=$VERSION`（JDK 17、GPG 签名、`central-publishing-maven-plugin`、`autoPublish`），随后把 `skills/mybatis-dynamic` 打成 zip 挂到 Release。

---

## 5. 代码组织与命名约定

### 5.1 三层“链-命令-执行器”模式（读懂 core 的钥匙）

每个数据操作都拆成三层，职责清晰、可分别扩展：

1. **Chain（链）**：`core/service/chain/*`，面向调用者的流式 API，负责收集参数（条件、字段、分页），最后 `exec()`。
   例：[QueryChain.java](file:///workspace/mybatis-dynamic-9p97cwlb/core/src/main/java/io/github/myacelw/mybatis/dynamic/core/service/chain/QueryChain.java#L14-L40)。
2. **Command（命令）**：`core/service/command/*`，纯参数载体（`QueryCommand`、`InsertCommand`、`BatchInsertCommand`…）。
3. **Execution（执行器）**：`core/service/execution/*`，`Execution#getCommandClass()` 声明处理哪个命令，用 `ModelContext`/`QueryNode` 拼 SQL，再交给 `MybatisHelper` 执行。

分发点：[DataManagerImpl#execCommand](file:///workspace/mybatis-dynamic-9p97cwlb/core/src/main/java/io/github/myacelw/mybatis/dynamic/core/service/impl/DataManagerImpl.java#L31-L38) 从 `Execution.getExecutions()` 取“命令类 → 执行器”的映射；该映射由 `ServiceLoader` 一次性加载并按 `getPriority()` 排序（[Execution.java](file:///workspace/mybatis-dynamic-9p97cwlb/core/src/main/java/io/github/myacelw/mybatis/dynamic/core/service/execution/Execution.java#L42-L73)）。**新增一种操作 = 新增 Chain(可选) + Command + Execution + 在 `META-INF/services/...Execution` 里登记**。

### 5.2 命名与建模约定

- **实体即模型**：模型名默认取类简单名，`@Model(name=...)` 可覆盖；`@Model(autoField=true)` 时无需给每个字段加 `@BasicField`。
- **库对象命名**：表名 = `tablePrefix + toUnderlineCase(modelName)`；列名 = `toUnderlineCase(fieldName)`；自定义表名内可写 `${tablePrefix}` 占位符（[ModelToTableConverterImpl.java](file:///workspace/mybatis-dynamic-9p97cwlb/core/src/main/java/io/github/myacelw/mybatis/dynamic/core/service/impl/ModelToTableConverterImpl.java#L89-L115)）。索引、序列同理带 `indexPrefix`、`seqPrefix`。
- **DDL 属性统一 `ddl` 前缀**：`ddlNotNull`、`ddlIndex`、`ddlComment`、`ddlColumnType`、`ddlDefaultValue`、`ddlColumnAlterStrategy` 等，集中在 `@BasicField`/`@IdField`（[BasicField.java](file:///workspace/mybatis-dynamic-9p97cwlb/core/src/main/java/io/github/myacelw/mybatis/dynamic/core/annotation/BasicField.java#L45-L102)）。
- **保留字段名**：逻辑删除 `deleteFlag`；审计字段 `creator/modifier/createTime/updateTime`（`Model.FIELD_*` 常量），`BaseEntity` 已内置。
- **Spring 侧实体基类**：`BaseEntity<ID>`（id + 审计字段）、`BaseTreeEntity<ID,T>`（`parentId/parent/children/orderString`）。
- **DAO/Service 命名**：接口 `BaseDao`/`BaseService`/`BaseTreeDao`/`BaseTreeService`，实现 `*Impl`；扫描注册的 Bean 名固定为 `<实体全限定名>DaoImpl` / `<实体全限定名>ServiceImpl`（[ModelEntityDaoAndServiceRegistrar.java](file:///workspace/mybatis-dynamic-9p97cwlb/spring/src/main/java/io/github/myacelw/mybatis/dynamic/spring/registrar/ModelEntityDaoAndServiceRegistrar.java#L103-L124)）。
- **配置项**：统一前缀 `mybatis-dynamic`，映射类 `DynamicModelProperties`，kebab-case（如 `table-prefix`、`comment-annotation-class`、`ddl.dry-run`）。
- **代码风格**：4 空格缩进、Lombok（`@Data`、`@Getter/@Setter`、`@Delegate`、`@SneakyThrows`）、`@author liuwei`；注释以中文 Javadoc 为主，较新文件里出现英文注释；异常信息多为中文文案 + 错误码字符串（如 `"40039584"`）。
- **测试命名**：执行器测试 `XxxExecutionTest`，公共基类 `BaseExecutionTest`，构建工具 `TableServiceBuildUtil`，集成测试 `XxxIntegrationTest`（`@SpringBootTest` + `MockMvc`）。

### 5.3 一次典型调用链

读请求（零代码 REST）：

```
GET /api/dynamic/Dic?...
  DynamicModelController.list
  → modelService.getModel(name) / createDataManager(model, permission, null)
  → dataManager.pageChain() … .exec()
  → DataManagerImpl.execCommand(PageCommand)
  → Execution 映射命中 PageExecution
  → PageExecution 复用 QueryCommand + 必要时 countChain 计数
  → QueryExecution/QueryNode 拼 JOIN/WHERE/ORDER/LIMIT
  → MybatisHelperImpl 动态注册 MappedStatement 并执行
  → ResultMap → PageResult<Map<String,Object>>
```

写请求（业务 Controller 继承 `AbstractController`）：

```
POST /dic/insert
  AbstractController.insert → BaseService → BaseDaoImpl → DataManager.insert
  → InsertCommand → InsertExecution
  → Filler 填充（创建人/时间）→ DataChangeInterceptor 前置
  → MybatisHelper 生成主键、执行 INSERT
  → 后置拦截器 → 返回 ID
```

---

## 6. 核心类与入口

| 类 / 注解 | 位置 | 作用 |
| --- | --- | --- |
| `ModelService` | [ModelService.java](file:///workspace/mybatis-dynamic-9p97cwlb/core/src/main/java/io/github/myacelw/mybatis/dynamic/core/service/ModelService.java#L16-L158) | 核心门面：模型 `update/register/unregister`、`getModelForClass`、创建/获取 `DataManager`、dry-run 与日志路径 |
| `ModelServiceBuilder` | [ModelServiceBuilder.java](file:///workspace/mybatis-dynamic-9p97cwlb/core/src/main/java/io/github/myacelw/mybatis/dynamic/core/service/ModelServiceBuilder.java#L154-L210) | 装配入口：方言（未指定时按 `DatabaseMetaData` 自动匹配 SPI 方言）、前缀、行数上限、超时、填充器、拦截器、权限 |
| `DataManager<ID>` | [DataManager.java](file:///workspace/mybatis-dynamic-9p97cwlb/core/src/main/java/io/github/myacelw/mybatis/dynamic/core/service/DataManager.java#L27-L120) | 单模型数据门面（888 行，CRUD/分页/存在性/聚合/游标/递归树/填充/按条件更新删除/向量检索），绝大多数方法是 `default` 包装链或命令 |
| `Execution` / `DataManagerImpl` | [Execution.java](file:///workspace/mybatis-dynamic-9p97cwlb/core/src/main/java/io/github/myacelw/mybatis/dynamic/core/service/execution/Execution.java#L14-L73) | 命令-执行器 SPI 与分发 |
| `MybatisHelperImpl` | [MybatisHelperImpl.java](file:///workspace/mybatis-dynamic-9p97cwlb/core/src/main/java/io/github/myacelw/mybatis/dynamic/core/database/impl/MybatisHelperImpl.java#L246-L299) | 把 SQL 字符串变成 `MappedStatement`（按 SQL `hashCode` 缓存 id）、`RowBounds` 限行、`timeout` |
| `TableManager` | [TableManager.java](file:///workspace/mybatis-dynamic-9p97cwlb/core/src/main/java/io/github/myacelw/mybatis/dynamic/core/database/TableManager.java#L11-L38) | DDL：`getUpdatePlan` / `executePlan` / `dropTable` / `rename` |
| `ModelToTableConverter` | `service/ModelToTableConverter.java` | 模型 → 表定义（命名、类型推导、索引） |
| `@Model` / `@IdField` / `@BasicField` | `core/annotation/*` | 建模入口；复合主键必须用 `@IdField(order=...)` 排序 |
| `DynamicModelAutoConfiguration` | [DynamicModelAutoConfiguration.java](file:///workspace/mybatis-dynamic-9p97cwlb/spring/src/main/java/io/github/myacelw/mybatis/dynamic/spring/DynamicModelAutoConfiguration.java#L50-L121) | Spring Boot 自动配置：`ModelService`、`DynamicModelController`、Creator/Modifier 填充器、初始化数据 Runner、Swagger operationId 去重 |
| `@EnableModelScan` + Registrar | [EnableModelScan.java](file:///workspace/mybatis-dynamic-9p97cwlb/spring/src/main/java/io/github/myacelw/mybatis/dynamic/spring/registrar/EnableModelScan.java#L18-L39)、[Registrar](file:///workspace/mybatis-dynamic-9p97cwlb/spring/src/main/java/io/github/myacelw/mybatis/dynamic/spring/registrar/ModelEntityDaoAndServiceRegistrar.java#L49-L101) | 扫描 `@Model` 类，按泛型注册 `<Entity>DaoImpl`（`BaseTreeDaoImpl`）与 `<Entity>ServiceImpl` |
| `BaseDaoImpl` | [BaseDaoImpl.java](file:///workspace/mybatis-dynamic-9p97cwlb/spring/src/main/java/io/github/myacelw/mybatis/dynamic/spring/dao/BaseDaoImpl.java#L44-L73) | `afterPropertiesSet` 时注册模型；`update-model=true` 时触发建表（失败重试一次） |
| `BaseServiceImpl` | `spring/service/BaseServiceImpl.java` | 用 Lombok `@Delegate` 把调用转给 DAO |
| `AbstractController` | [AbstractController.java](file:///workspace/mybatis-dynamic-9p97cwlb/spring/src/main/java/io/github/myacelw/mybatis/dynamic/spring/controller/AbstractController.java#L17-L83) | 通用 REST 端点：`/{id}`、`/list`、`/insert`、`/update`、`/updateOnlyNonNull`、`/batch*`、`/query`、`/count` |
| `DrawController` / `DrawBuilder` | `draw/controller`、`draw/service` | 模型图数据（ELK layered 布局） |
| 示例入口 | [Application.java](file:///workspace/mybatis-dynamic-9p97cwlb/sample/src/main/java/io/github/myacelw/mybatis/dynamic/sample/Application.java#L15-L27)、[Dic.java](file:///workspace/mybatis-dynamic-9p97cwlb/sample/src/main/java/io/github/myacelw/mybatis/dynamic/sample/orm/entity/Dic.java#L23-L58) | `@SpringBootApplication + @EnableModelScan`；`Dic/DicItem/DicDirectory` 演示 `@ToOne/@ToMany/BaseTreeEntity/logicDelete/索引` |

自动配置的注册方式有两套并行文件（兼容不同 Boot 版本）：
`spring/src/main/resources/META-INF/spring.factories`（Boot < 2.7）与 `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`（Boot ≥ 2.7）；`draw` 模块同样两套。

扩展点速查：`DataChangeInterceptor`（数据变更钩子）、`EventListener`（模型/数据事件）、`Filler`（字段填充）、`ColumnTypeHandler`（Java 类型 → 列类型）、`PermissionGetter`/`CurrentUserHolder`（权限与当前用户）、`Sequence`（ID 序列）、`DataBaseDialect`（方言）。

---

## 7. 新人容易踩坑的地方

1. **`update-model` 默认是 `false`**。注册器用 `${mybatis-dynamic.update-model:false}` 注入（[Registrar L111](file:///workspace/mybatis-dynamic-9p97cwlb/spring/src/main/java/io/github/myacelw/mybatis/dynamic/spring/registrar/ModelEntityDaoAndServiceRegistrar.java#L111)），不配就只注册模型、**不建表**，第一次查询会报表不存在。示例 `application.yml` 显式写了 `update-model: true`。另注意 `@Model(disableTableCreateAndAlter=true)` 会让建表/删表被直接跳过（并抛异常保护）。
2. **自动 DDL 会真实改库**。默认策略是 `ALTER`（`ddlColumnAlterStrategy`），改字段名/类型/注释都可能导致线上变更。改结构前先开 `mybatis-dynamic.ddl.dry-run: true` 看 `ddl.log-path` 生成的文件。
3. **Java 8 语法是硬约束**（`maven.compiler.release=8`）。不能写 `var`、`record`、文本块、`switch` 表达式；提交前用目标 JDK 8 编译或依赖 CI/profile 校验。
4. **JDK 17+ 会换整套依赖**：根 pom 的 `jdk17` profile 把 Spring Boot 提到 **4.0.1**（不是 3.x），`spring`/`sample` 还会切 springdoc 版本并引入 `spring-boot-starter-webmvc-test`。在 JDK17 上编译报“找不到 starter-webmvc-test / springdoc 类”时，先确认 profile 是否按预期激活，而不是去改业务代码。
5. **自动配置要改两处**：新增/重命名自动配置类时，`spring.factories` 与 `AutoConfiguration.imports` 必须同步，否则在 Boot 2.6 与 2.7+ 中只有一个版本生效（这两份文件当前都存在）。
6. **模型必须先注册才能取 `DataManager`**。`ModelService#getDataManager` 未注册时直接抛 `IllegalArgumentException("Model<...> not register")`（[ModelServiceImpl L235-L248](file:///workspace/mybatis-dynamic-9p97cwlb/core/src/main/java/io/github/myacelw/mybatis/dynamic/core/service/impl/ModelServiceImpl.java#L235-L248)）。Spring 下由 `BaseDaoImpl.afterPropertiesSet` 完成注册，所以**不要绕过 DAO 直接 new DataManager**。
7. **注册器总是注册 `BaseTreeDaoImpl` / `BaseTreeServiceImpl`**（即使实体不是树形）。非 `BaseTreeEntity` 实体插入时 `setOrderString` 有 `instanceof` 保护，不会报错（[BaseTreeDaoImpl L109-L116](file:///workspace/mybatis-dynamic-9p97cwlb/spring/src/main/java/io/github/myacelw/mybatis/dynamic/spring/dao/BaseTreeDaoImpl.java#L109-L116)），但说明“树能力只有继承 `BaseTreeEntity` 才真正可用”；自定义同名 Bean 时容易与自动注册冲突。
8. **自定义 Bean 去重靠“包名前两段”**。`isBeanTypeRegistered` 只比较 Bean 类名是否以实体包名前两段开头（[L130-L144](file:///workspace/mybatis-dynamic-9p97cwlb/spring/src/main/java/io/github/myacelw/mybatis/dynamic/spring/registrar/ModelEntityDaoAndServiceRegistrar.java#L130-L144)），跨包/多模块时可能误判为“已注册”从而跳过注册。可用 `@EnableModelScan(autoServiceBean=false)` 关闭 Service 自动注册再手写。
9. **逻辑删除是默认行为**：`delete()` 生成 UPDATE（写 `deleteFlag`），物理删除要显式 `delete(id, true)` / `batchDelete(ids, true)`；查询默认过滤已删除数据，需要全量时用链上的 `ignoreLogicDelete`。逻辑删除字段名写死为 `deleteFlag`，不要自己再造一个。
10. **主键类型决定泛型**：`BaseService<ID, T>`、`BaseDao<ID, T>` 的 `ID` 来自 `@IdField` 字段类型；**复合主键必须给 `@IdField(order=...)`**，否则主键顺序不确定。多主键时注册器把 `idClass` 置空，需要用 `ModelService#getDataManagerMultiId(...)` 以 `Object[]` 形式操作主键。
11. **`/api/dynamic/{modelName}` 默认开启**（`matchIfMissing=true`，[DynamicModelController L22-L23](file:///workspace/mybatis-dynamic-9p97cwlb/spring/src/main/java/io/github/myacelw/mybatis/dynamic/spring/controller/DynamicModelController.java#L22-L23)）。生产环境应设置 `mybatis-dynamic.rest.enabled: false`，否则等于对全部已注册模型开放 CRUD。
12. **MappedStatement 以 SQL `hashCode` 作 id**：`"DynamicModel." + type + "_" + sql.hashCode() + "_" + resultMapId`（[L293-L299](file:///workspace/mybatis-dynamic-9p97cwlb/core/src/main/java/io/github/myacelw/mybatis/dynamic/core/database/impl/MybatisHelperImpl.java#L293-L299)）。好处是相同 SQL 复用；风险是哈希碰撞理论上会命中错误语句，且高度动态的 SQL 会让 `Configuration` 中的语句持续增长（长生命周期进程要留意）。
13. **全局限行/超时**：`max-row-limit` 通过 `RowBounds` 截断结果（[L73-L77](file:///workspace/mybatis-dynamic-9p97cwlb/core/src/main/java/io/github/myacelw/mybatis/dynamic/core/database/impl/MybatisHelperImpl.java#L73-L77)），不是 SQL 层的 LIMIT；`timeout-seconds` 写入 `MappedStatement.timeout`。分页 `PageExecution` 在“取满一页”时才额外查 count。
14. **draw 页面依赖外网 CDN**：`draw/src/main/resources/static/draw/index.html` 从 `unpkg.com` 加载 AntV X6；内网/离线环境图表打不开，但后端 `/draw/data/*.json` 仍可用。
15. **文档与代码有漂移**：`docs/quick-start.md` 里写的 `io.github.myacelw.mybatis.dynamic.core.metadata.model.BaseEntity` 实际不存在（真实是 `spring` 模块的 `...spring.entity.BaseEntity`），`@BasicField(comment=...)` 也不存在（应为 `ddlComment`）。以源码/`skills/mybatis-dynamic/resources/api-cheatsheet.md` 为准。
16. **示例库文件落在启动目录**：H2 文件库 `./test`，在 `sample/` 里启动会在 `sample/` 生成 `test.mv.db`；换目录启动会“丢数据”。要干净环境删掉该文件即可（已在 `.gitignore`）。
17. **测试不要随意切数据库枚举**：core 测试的 `Database` 枚举支持 MYSQL/POSTGRESQL/OCEANBASE，但连接串写死本机，无对应实例时会长时间等待连接超时。
18. **`mvn clean` 是常用解药**：Lombok 注解处理在增量编译下偶发失效（团队笔记已记录），改实体后编译报“找不到 getXxx”先 clean。

---

## 8. 当前观察到的风险/待办（供后续任务参考）

- **CI 只有发布和文档两个 workflow**，没有“push/PR 跑测试”的流水线（`.github/workflows/` 下仅 `publish.yml`、`deploy-docs.yml`），回归保护依赖人工 `mvn test`。
- **JDK 8 / 17+ 双轨依赖**（Spring Boot 2.6.7 与 4.0.1）维护成本高，任何依赖新增都要考虑两条线；`spring` 模块无条件声明 `springdoc-openapi-common:1.8.0`，而 `jdk17` profile 又加入 `springdoc-openapi-starter-webmvc-ui:3.0.1`，两套 springdoc 同时出现在 classpath 上，`GlobalOperationCustomizer` 走哪一版需要实测确认。
- **文档站与代码漂移**（见坑 15），改 API 时需同步 `docs/`（中英双份）+ `README.md`/`README_CN.md` + `skills/`。
- **示例与测试资源**：`sample/src/main/resources/data.json` 与 `init-data-files` 默认注释掉；core 测试依赖 `models.json`/`data.json` 的字段命名约定，改模型属性名要同步这两个文件。
- **`.sisyphus/notepads/` 已入库**，属于历史任务笔记（含一条 Lombok 踩坑、一条“HTTPS push 需凭证”），可合并进本文档后逐步清理。

---

## 9. 快速上手建议（新人路径）

1. 先读 [README_CN.md](file:///workspace/mybatis-dynamic-9p97cwlb/README_CN.md) 建立概念，再看 `docs/core-features/` 与 `docs/advanced-features/`。
2. 跑 `sample`，用 `/h2-console` 观察自动生成的 `d_*` 表；用 `/api/dynamic/Dic` 体验零代码 REST；打开 `/draw/index.html` 看模型关系。
3. 读代码顺序：`annotation` → `Class2ModelTransferImpl`（类怎么变模型）→ `ModelToTableConverterImpl` + `TableManagerImpl`（模型怎么变表）→ `DataManager` → 某一条链（如 `QueryChain`）→ 对应 `Command`/`Execution` → `MybatisHelperImpl`。
4. 改功能时按“三层模式”落位，并同步 `META-INF/services` 与两套自动配置注册文件；新增测试优先继承 `BaseExecutionTest` 复用 H2 环境。
