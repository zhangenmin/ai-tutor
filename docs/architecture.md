# 架构设计（第一阶段底座 + 第二阶段 P0-1 至 P0-5）

> 第二阶段 P0-1 接入了**前端登录认证**（登录页、路由守卫、401 统一处理、退出登录）、**学生档案真实 CRUD** 与**系统设置**账号/租户/角色展示；P0-2 在 `ai-tutor-learning` 落地**科目管理**与**多级知识点树管理**（Flyway V3/V4、11 组受保护接口、Testcontainers 集成测试）并替换对应前端占位页为真实 API 页面；P0-3 落地**基础题库管理**（Flyway V5 五表、教师端 CRUD/版本发布归档/版本历史、学生端只读脱敏接口、`@PreAuthorize` 角色隔离、知识点删除保护接入题目引用 Guard、前端 `/ai-question` 题库管理真实页面）。模块依赖、请求链路、多租户与日志设计保持第一阶段方案；P0-4 已实现作业布置、提交与人工批改，P0-5 已实现错题本，集成验收待完成。

## 1. 目标与边界

第一阶段交付一个**可运行、可扩展、边界清晰**的教辅系统底座：

- 后端采用 Maven 多模块，把通用能力、系统域、学生域、学习域、AI 域、文件域与启动模块解耦；
- 前端采用 Vue 3 技术栈，搭建后台布局与首页演示页面，为后续业务页面提供统一壳层；第二阶段 P0-1 起接入真实登录、学生档案与系统设置页面，P0-2 起接入真实科目管理与知识点管理页面，P0-3 起接入真实题库管理页面（`/ai-question`），P0-4 接入教师作业管理与学生我的作业，P0-5 接入错题本；
- 基础设施通过 Docker Compose 提供 PostgreSQL 与 MinIO，数据持久化、配置不入库；
- 不提前实现完整 AI 功能、Redis、LangGraph、多 Agent；业务表按阶段交付，P0-2 新增 `subject` 与 `knowledge_point`，P0-3 新增题库五表 `question`、`question_version`、`question_option`、`question_answer`、`question_knowledge_point`；P0-4 通过 V6 增加作业四表，P0-5 通过 V7 增加错题与复习两表。学习报告与 AI 出题、自动判分仍待后续阶段实现。

## 2. 总体架构

```mermaid
flowchart LR
    subgraph Browser["浏览器（桌面 / 移动端）"]
        FE["Vue 3 + TS + Element Plus<br/>Pinia / Vue Router / ECharts"]
    end

    subgraph Backend["ai-tutor-backend（Spring Boot 3.5 / Java 21）"]
        direction TB
        WEB["ai-tutor-web<br/>启动类 · HealthController · OpenAPI · 配置"]
        SYS["ai-tutor-system<br/>JWT 认证 · 登录 · 当前用户"]
        STU["ai-tutor-student<br/>学生档案 CRUD"]
        LEARN["ai-tutor-learning<br/>科目管理 · 知识点树 · 题库（教师/学生端）"]
        AI["ai-tutor-ai<br/>配置绑定 · 模块声明"]
        FILE["ai-tutor-file<br/>MinIO 工厂 · 启动建桶"]
        COMMON["ai-tutor-common<br/>统一响应/异常 · 租户上下文 · TraceId · MyBatis-Plus 配置"]
        WEB --> SYS & STU & LEARN & AI & FILE
        SYS & STU & LEARN & AI & FILE --> COMMON
    end

    subgraph Infra["Docker Compose（仅绑定 127.0.0.1）"]
        PG[("PostgreSQL 16<br/>volume: ai-tutor-postgres-data")]
        MINIO[("MinIO<br/>volume: ai-tutor-minio-data")]
    end

    FE -- "开发：/api 代理（Vite 5174 → 8080，代理移除 Origin）" --> WEB
    Backend -- "JDBC / HikariCP" --> PG
    Backend -- "S3 API（建桶、后续文件能力）" --> MINIO
    Backend -. "Flyway 启动迁移" .-> PG
```

### 运行端口

| 组件 | 地址 | 绑定范围 |
| --- | --- | --- |
| 后端 | `http://localhost:8080` | 全接口（开发） |
| 前端 Vite 开发服务器 | `http://localhost:5174` | `0.0.0.0` |
| PostgreSQL | `127.0.0.1:5432` | 仅回环地址 |
| MinIO S3 API / Console | `127.0.0.1:9000` / `127.0.0.1:9001` | 仅回环地址 |

> 端口 5173 在本次开发环境中已被其他项目占用，前端固定使用 5174；如需修改，请同步调整 `frontend/vite.config.ts` 与 `.env` 中的 `APP_CORS_ALLOWED_ORIGINS`。Vite 开发代理会移除浏览器 `Origin` 请求头，因此通过 `localhost`、`127.0.0.1` 或局域网 IP 访问 5174 均可正常调用 `/api`；后端 CORS 白名单仍对真实跨域请求生效。

## 3. 后端模块划分

父工程 `backend/pom.xml` 统一管理 Java 21、Spring Boot 3.5.16 与所有第三方依赖版本，`packaging=pom`；仅 `ai-tutor-web` 启用 `spring-boot-maven-plugin` 的 `repackage`（父 POM `pluginManagement` 中默认 `skip=true`，web 模块覆写为 `false`），因此只有 web 产出可执行 Fat Jar，其余模块为普通库 Jar。

| 模块 | 职责 | 关键内容 | 依赖 |
| --- | --- | --- | --- |
| `ai-tutor-common` | 通用基础设施 | `ApiResponse` / `PageResponse` / `ResultCode`、`BusinessException`、`GlobalExceptionHandler`、`TraceIdFilter`、`TenantContext`、`ModuleDescriptor`、`MybatisPlusConfig`、`AuditMetaObjectHandler` | Spring Web、Validation、Security Core、MyBatis-Plus |
| `ai-tutor-system` | 系统与认证域 | `SysTenant` / `SysUser` 实体与 Mapper、`JwtProperties` / `JwtTokenProvider` / `JwtAuthenticationFilter`、`SecurityConfig`、`RestAuthenticationEntryPoint` / `RestAccessDeniedHandler`、`AuthService`、`AuthController` | common、Security、JJWT、springdoc |
| `ai-tutor-student` | 学生档案域 | `Student` 实体、`StudentMapper`、`StudentRequest` / `StudentVo`、`StudentService`、`StudentController` | common、springdoc |
| `ai-tutor-learning` | 学习业务域（P0-2 科目与知识点，P0-3 题库，P0-4 作业，P0-5 错题） | `EducationStage` / `QuestionType` / `QuestionStatus` 枚举；`Subject` / `KnowledgePoint` / `Question` / `QuestionVersion` / `QuestionOption` / `QuestionAnswer` / `QuestionKnowledgePoint` 实体与 Mapper；`JsonbMapTypeHandler`；科目/知识点/题库 DTO；`SubjectService`、`KnowledgePointService`（多级树组装、过滤保留祖先、移动循环检测、删除保护）、`QuestionService`（CRUD、五题型校验、版本发布/归档、版本历史、删除保护）、`StudentQuestionService`（仅已发布当前版本、脱敏只读，不注入 `QuestionAnswerMapper`）；`KnowledgePointReferenceGuard` 扩展点与 `QuestionKnowledgePointReferenceGuard` 实现、`QuestionReferenceGuard` 扩展点与作业引用保护、`HomeworkService`、`StudentHomeworkService`、`WrongQuestionService`；`SubjectController`、`KnowledgePointController`、`QuestionController`（`TENANT_ADMIN/TEACHER`）、`StudentQuestionController`（`STUDENT`）、`LearningModuleConfiguration` | common、springdoc |
| `ai-tutor-ai` | AI 能力域骨架 | `AiProperties`（`ai-tutor.ai.*` 配置绑定，默认关闭）、`AiModuleConfiguration`（仅输出 enabled/provider/model，不输出 API Key） | common |
| `ai-tutor-file` | 文件存储域 | `MinioProperties`、`MinioClientFactory`、`MinioBucketInitializer`（`ApplicationRunner`）、`FileModuleConfiguration` | common、MinIO SDK、okhttp-jvm |
| `ai-tutor-web` | 启动与装配模块 | `AiTutorApplication`（`scanBasePackages="com.aitutor"`、`@ConfigurationPropertiesScan("com.aitutor")`、`@MapperScan` 含 `com.aitutor.learning.mapper`）、`HealthController`、`OpenApiConfiguration`、`application.yml`、`logback-spring.xml`、单元测试与 Testcontainers 集成测试（认证、学生、科目、知识点、题库教师端/学生端、知识点与题目引用 Guard、角色权限、跨租户隔离）；打包 Flyway 脚本 | 全部 6 个内部模块、Security、Validation、springdoc、Flyway、PostgreSQL 驱动 |

**依赖方向**：`web → 各业务模块 → common`，业务模块之间当前保持零耦合；后续允许业务模块按需单向依赖（例如 `learning → student / ai / file`），**禁止任何模块反向依赖 `ai-tutor-web`**，也禁止业务模块互相循环依赖。

**模块自描述**：system / student / learning / ai / file 各提供一个 `ModuleDescriptor` Bean（名称 + 中文描述），`/api/health` 自动收集并按名称排序返回。这样新增模块时健康检查无需改动；当前返回 5 个模块（`ai-tutor-ai`、`ai-tutor-file`、`ai-tutor-learning`、`ai-tutor-student`、`ai-tutor-system`）。

## 4. 请求处理链路

```text
HTTP 请求
  │
  ├─ 1. TraceIdFilter（Servlet Filter，@Order(HIGHEST_PRECEDENCE)）
  │       · 读取 X-Request-Id；合法（1~64 位，仅 [A-Za-z0-9._-]）则沿用，否则生成 32 位 hex
  │       · 写入 MDC("traceId") 与响应头 X-Request-Id
  │       · finally：清理 TenantContext 与 MDC（即使异常也不泄漏线程上下文）
  │
  ├─ 2. Spring Security 过滤器链
  │       · JwtAuthenticationFilter：解析 Authorization: Bearer <token>
  │         - 验签成功：写入 SecurityContext（ROLE_{roleCode}）、TenantContext、MDC(tenantId/userId)
  │         - 验签失败：保持匿名，由受保护接口的 EntryPoint 统一返回 401 JSON
  │       · 公开端点放行：/api/health、/api/auth/login、/v3/api-docs/**、/swagger-ui/**、
  │         /swagger-ui.html、/error、OPTIONS /**
  │       · 其余请求要求已认证；JWT 角色映射为 ROLE_{roleCode}
  │
  ├─ 3. Controller（@PreAuthorize 方法级角色校验，如题库教师端仅 TENANT_ADMIN/TEACHER、
  │       学生端仅 STUDENT，不满足返回 403；参数校验 @Valid；统一返回 ApiResponse<T>）
  │
  ├─ 4. Service（业务校验、状态流转、角色/租户/引用保护校验，抛出 BusinessException）
  │
  ├─ 5. MyBatis-Plus Mapper
  │       · TenantLineInnerInterceptor：对非忽略表自动追加 tenant_id = 当前租户，并在 INSERT 时写入 tenant_id
  │       · PaginationInnerInterceptor：PostgreSQL 分页，单页上限 100
  │       · AuditMetaObjectHandler：INSERT 填充 createdBy/createdAt/updatedBy/updatedAt；UPDATE 强制覆盖 updatedBy/updatedAt
  │
  ├─ 6. PostgreSQL
  │
  └─ 7. 异常处理：GlobalExceptionHandler 将已知异常映射为统一响应（HTTP 状态 = code），未知异常记录日志并返回 500
```

## 5. 统一响应与异常处理

- 响应体：`ApiResponse<T>(code, message, data, traceId, timestamp)`；`traceId` 取自 MDC，`timestamp` 为毫秒时间戳。
- 成功：HTTP 200，`code=200`（POST 新增同样返回 200，不使用 201）。
- 失败：HTTP 状态码与 `code` 一致：400（参数校验/请求体格式）、401（未认证/令牌无效/登录失败/租户上下文缺失）、403（无权限）、404（资源不存在/路由不存在）、405、409（唯一约束冲突）、413、415、500、503（数据库不可用）。
- 失败时 `data` 通常省略（`spring.jackson.default-property-inclusion: non_null`）；健康检查降级（503）是特例，仍携带 `data` 诊断信息。
- `GlobalExceptionHandler` 处理：`BusinessException`、`MethodArgumentNotValidException`、`BindException`、`ConstraintViolationException`、`HttpMessageNotReadableException`、`MissingServletRequestParameterException`、`MethodArgumentTypeMismatchException`、`HttpRequestMethodNotSupportedException`、`HttpMediaTypeNotSupportedException`、`MaxUploadSizeExceededException`、`NoResourceFoundException`、`DataIntegrityViolationException`、`AuthenticationException`、`AccessDeniedException` 以及兜底 `Exception`。
- 字段校验错误消息按 `字段: 消息` 聚合，便于前端定位。

## 6. 多租户设计

| 维度 | 设计 |
| --- | --- |
| 隔离字段 | 业务表统一含 `tenant_id BIGINT NOT NULL` 并外键关联 `sys_tenant(id)`；`sys_tenant` 是平台级表，其主键 `id` 即租户 ID |
| 租户上下文 | `TenantContext`（ThreadLocal）保存 `TenantInfo(tenantId, userId, username, roleCode)`；`getRequiredTenantId()` 在缺失时抛 401 |
| 写入时机 | `JwtAuthenticationFilter` 验签成功后写入；`AuthService.login` 在签发令牌后同样写入，便于访问日志打印 |
| 清理时机 | 最外层 `TraceIdFilter` 在 `finally` 中统一 `TenantContext.clear()` 与 `MDC.clear()` |
| SQL 改写 | `TenantLineInnerInterceptor` 对 `INSERT` 自动补充 `tenant_id`，对 `SELECT/UPDATE/DELETE` 自动追加 `tenant_id = ?`；忽略表仅为 `sys_tenant` |
| 登录特例 | 登录发生于认证之前、尚无租户上下文：`SysUserMapper.selectForLogin` / `updateLastLoginAt` 使用 `@InterceptorIgnore(tenantLine="true")` 并在 SQL 中**显式**限定 `tenant_id`，先按 `tenant_code` 定位租户 |
| 实体保护 | `Student` / `Subject` / `KnowledgePoint` 与题库五表 `Question` / `QuestionVersion` / `QuestionOption` / `QuestionAnswer` / `QuestionKnowledgePoint` 的 `tenantId` 使用 `updateStrategy = NEVER`，禁止更新篡改；新增时由拦截器填充 |
| 跨租户关联兜底（P0-2 / P0-3） | `subject` 与 `knowledge_point` 声明 `UNIQUE (id, tenant_id)`；知识点通过复合外键 `(subject_id, tenant_id)` 与 `(parent_id, tenant_id)` 引用同租户科目/父节点；题目通过 `(subject_id, tenant_id) → subject(id, tenant_id)`，版本/选项/答案通过 `(question_id, tenant_id)`，题目-知识点关联通过 `(question_id, subject_id, tenant_id)` 与 `(knowledge_point_id, subject_id, tenant_id)` 同时锁定同租户、同科目。服务层查询同样受租户拦截器约束 |
| 越权表现 | 其他租户访问不存在于本租户的 ID 时，查询被追加租户条件而返回 404（不泄露资源是否存在）；跨租户科目/父节点/知识点引用在服务层返回 404/400，数据库复合外键兜底；跨租户题目查询/更新/发布/归档/删除/版本历史统一 404 |

联调实测（P0-1 学生 + P0-2 科目/知识点 + P0-3 题库）：创建第二租户及其管理员后，该租户列表仅见自己的学生、科目、知识点与题目；对租户 1 的学生/科目/知识点/题目执行请求均返回 404，租户 1 数据保持不变；租户 B 无法把租户 A 的科目、父节点或知识点关联到自己的知识点/题目，也不能在题目中引用其他租户知识点（验证后集成测试事务回滚，E2E 临时数据已清理）。

## 7. 认证与安全

- **认证方式**：无状态 JWT（HMAC-SHA，`JwtTokenProvider` 使用 JJWT 0.12.7 的 `signWith(secretKey)`，按密钥长度自动选择算法：`JWT_SECRET` 为 64 字节时实际签发 `HS512`，32~47 字节为 `HS256`），`Authorization: Bearer <token>`。
- **密钥管理**：`JWT_SECRET` 仅来自环境变量；`JwtTokenProvider` 启动时校验密钥 ≥ 32 字节、`expireMinutes > 0`、`issuer` 非空，不满足则 fail-fast 拒绝启动。
- **令牌内容**：`sub` = 用户 ID，自定义 claim：`tenantId`、`username`、`role`；`iss` = `JWT_ISSUER`（默认 `ai-tutor`）；有效期默认 120 分钟。解析时校验签名、签发者与过期时间。
- **密码存储**：BCrypt（`BCryptPasswordEncoder`），种子密码仅存哈希；登录响应与 `/api/auth/me` 不返回密码哈希，日志不输出密码与 JWT。
- **前端会话**：登录成功后前端仅在 `localStorage` 保存 JWT（`ai-tutor-token`）与不含密码的用户资料（`ai-tutor-user`），**不保存密码**；刷新页面时由路由守卫调用 `/api/auth/me` 校验会话；受保护接口 401 时清理会话并跳转登录页（登录接口自身 401 由登录页展示错误）；退出登录仅清理本地会话（后端无登出接口，JWT 无状态）。后端未提供修改密码接口，系统设置页入口明确标注"暂未实现"。
- **Web 安全**：CSRF 关闭（纯无状态 API）、Session 无状态、CORS 来源读取 `ai-tutor.cors.allowed-origins`（默认 `http://localhost:5174`）。
- **权限模型**：`LoginUser` 带 `roleCode` 并映射为 `ROLE_{roleCode}`；`@EnableMethodSecurity` 已开启。P0-3 起题库接口使用 `@PreAuthorize` 做方法级角色控制：教师端 `/api/questions/**` 仅 `TENANT_ADMIN`、`TEACHER`；学生端 `/api/student/questions/**` 仅 `STUDENT`；其他角色（如 `PARENT`）访问返回 403；未登录返回 401。其余既有接口仍为已认证即可访问。
- **题库答案隔离（P0-3）**：教师端列表不返回完整答案与解析；详情/版本详情仅教师/管理员可见。学生端 `StudentQuestionService` 不注入 `QuestionAnswerMapper`，只返回当前租户 `PUBLISHED` 题目的当前发布版本，`StudentQuestionVo` 仅含 `id, questionCode, questionType, stem, difficulty, gradeMin, gradeMax, subjectId, subjectName, knowledgePoints, options, versionNo`，不含 `answerData`、`referenceAnswer`、`explanation`、`scoringRubric`、`correctOptionKeys`、`isCorrect`、`answer` 等字段；`QuestionOptionVo` 本身也不含正确性标记。学生端只读，不提供作答/判分接口。
- **OpenAPI**：`OpenApiConfiguration` 注册 `bearerAuth` 安全方案；受保护接口用 `@SecurityRequirement(name="bearerAuth")` 标注，不做全局强制，公开接口不显示锁标识。
- **敏感配置**：数据库密码、MinIO 密钥、JWT 密钥、AI API Key 均只通过环境变量注入；`application.yml` 只有占位符；`.env` 被 `.gitignore` 忽略；`AiProperties` 与 `MinioProperties` 不输出含密钥的日志或 `toString`。

## 8. 统一日志规范

- 格式（`logback-spring.xml`）：
  `%d{yyyy-MM-dd'T'HH:mm:ss.SSSXXX} %-5level [%thread] [traceId=%X{traceId:-}] [tenantId=%X{tenantId:-}] [userId=%X{userId:-}] %logger{40} - %msg%n`
- `TraceIdFilter` 同时输出访问日志：`HTTP {method} {uri} -> {status} ({ms} ms) tenantId={id} userId={id}`。
- 环境差异：`dev`（默认）仅控制台；`prod` 额外写 `${LOG_PATH}/ai-tutor-backend.log`，按天 + 50MB 滚动为 `.gz`，保留 14 天，总量上限 2GB。
- SQL 调试：环境变量 `MAPPER_LOG_LEVEL=DEBUG` 可开启 Mapper 日志。

## 9. 配置加载机制

- `application.yml` 使用 `spring.config.import` 导入 `optional:file:./.env[.properties]`、`optional:file:../.env[.properties]`、`optional:file:../../.env[.properties]`，使仓库根目录的 `.env`（`.properties` 语法兼容 `KEY=VALUE`）同时服务于 Docker Compose 与后端本地运行；三者均不存在时静默跳过，完全依赖系统环境变量。
- 优先级：系统环境变量 / 命令行参数 > 导入的 `.env` 文件 > `application.yml` 默认值。
- 业务配置前缀：`ai-tutor.security.jwt.*`、`ai-tutor.ai.*`、`ai-tutor.file.minio.*`、`ai-tutor.cors.allowed-origins`、`ai-tutor.logging.path`、`ai-tutor.version`。
- `spring-boot-maven-plugin` 将 `workingDirectory` 设为 `${maven.multiModuleProjectDirectory}`（即 `backend/`），所以 `mvn spring-boot:run` 与在 `backend/` 下执行 `java -jar` 都能读到仓库根的 `.env`。
- 数据源 URL：`jdbc:postgresql://${DB_HOST:localhost}:${DB_PORT:${POSTGRES_PORT:5432}}/${POSTGRES_DB:ai_tutor}`，`DB_PORT` 优先，方便容器化时单独覆盖。

## 10. 对象存储（MinIO）设计

- `MinioProperties`（`ai-tutor.file.minio`）：`endpoint`、`accessKey`、`secretKey`、`bucket`、`presignExpirySeconds`；`isConfigured()` 要求前四项均非空。
- `MinioClientFactory`：延迟创建 `MinioClient`，构造客户端不发起网络连接；未配置时抛出 `IllegalStateException`。
- `MinioBucketInitializer`（`ApplicationRunner`）：启动后检查默认桶是否存在，不存在则创建；**任何异常只记录 WARN**，不阻断后端启动。
- 不在 Compose 中放 `minio-init` 一次性容器（MinIO 官方 `mc` 镜像不可用，且后端建桶逻辑对本地与容器运行一致）；因此 MinIO 启动略晚于后端时，首次建桶失败仅告警，重启后端即可。
- 后续文件能力（上传/下载/预签名 URL）统一经由 `MinioClientFactory`，并新增文件元数据表（含 `tenant_id`）。

## 11. 数据库迁移机制

- 脚本唯一来源：仓库根 `sql/migration/`；`ai-tutor-web/pom.xml` 在 `process-resources` 阶段用 `maven-resources-plugin` 将其复制到 `target/classes/db/migration`，随后打入 Jar 的 `BOOT-INF/classes/db/migration`。
- 配置：`spring.flyway.locations=classpath:db/migration`、`enabled=true`、`validate-on-migrate=true`、`baseline-on-migrate=false`。
- 规则：文件名 `V{递增序号}__{描述}.sql`；已应用脚本不可修改，只能新增版本；迁移由后端启动自动执行，Compose 不挂载 SQL 初始化。
- 实测：P0-2 前本地库为 V1/V2，P0-2 后为 V4；P0-3 重启后端后 Flyway 自动应用 V5 `question bank`，`flyway_schema_history` 共 5 条均 `success=t`，`\dt` 见 `flyway_schema_history`、`sys_tenant`、`sys_user`、`student`、`subject`、`knowledge_point`、`question`、`question_version`、`question_option`、`question_answer`、`question_knowledge_point`。Testcontainers 集成测试每次在全新 PostgreSQL 16 容器中从空库执行全部 5 个迁移（V1~V5），验证了 V4 自引用复合外键与 V5 题库复合外键、部分唯一索引均可正常创建。

## 12. 前端架构

- **入口**：`main.ts` 注册 Pinia、Router、Element Plus（`zh-cn` locale），并注册 401 全局未授权回调；`App.vue` 仅 `<router-view />`。
- **路由**：`/login` 为公开页面；`/` 使用 `AppLayout`（`meta.requiresAuth = true`），重定向 `/dashboard`；9 个业务子路由均为懒加载；全部路由 `meta.title` 用于设置 `document.title`；未匹配路由重定向首页。全局前置守卫在首次导航/刷新时调用 `userStore.ensureSession()`（`GET /api/auth/me`）校验会话：未登录访问业务页跳转 `/login?redirect=<站内路径>`，已登录访问 `/login` 跳转首页或安全 `redirect`（`utils/redirect.ts` 仅允许站内绝对路径）。
- **布局**：`AppLayout.vue` 负责侧栏（桌面可折叠 236px/76px，`<900px` 切换为 `el-drawer` 抽屉）、吸顶头部（折叠按钮、标题/描述、日期、真实用户下拉菜单：系统设置/退出登录）、页面过渡。`layouts/menu.ts` 是菜单唯一数据源（路径、标题、描述、图标），侧栏与头部标题共用。
- **状态**：`stores/app.ts`（侧栏折叠持久化到 `localStorage`、移动端抽屉开关）；`stores/user.ts`（真实登录 `POST /api/auth/login`、`GET /api/auth/me` 资料刷新、`loggedIn`/`displayName`/`roleLabel`/`tenantLabel` 计算属性、`clearSession()` 与 `logout()`）。会话凭证由 `utils/auth.ts` 管理：`localStorage` 仅保存 `ai-tutor-token`（JWT）与 `ai-tutor-user`（不含密码的用户资料），401 或退出时清理。
- **API 层**：`api/http.ts` 创建 Axios 实例（`baseURL = VITE_API_BASE_URL || '/api'`、15s 超时），请求拦截器自动附带 `Bearer` token，响应拦截器把网络/HTTP 错误归一化为 `ApiError(message, code, traceId)`；401 时统一清理本地会话，对非 `/auth/login`、`/auth/me` 的受保护接口触发 `main.ts` 注册的回调（清理 Pinia 并跳转登录页并带 `redirect`）；`request<T>()` 校验 `code === 200` 后解包 `data`。接口封装：`api/auth.ts`（登录/当前用户）、`api/students.ts`（学生 CRUD，不传 `tenant_id`）、`api/subjects.ts`（科目列表/选项/详情/新增/更新/启停/删除）、`api/knowledgePoints.ts`（知识点树/详情/父级/子级/新增/更新/排序/移动/删除）、`api/questions.ts`（教师端题目 CRUD/详情/发布/归档/版本历史/指定版本详情，不传 `tenant_id`）、`api/health.ts`。
- **页面**：`LoginView.vue`（租户编码/用户名/密码登录，默认租户 `demo`）；`StudentListView.vue`（真实 `/api/students` 分页/关键词/年级/状态筛选、新增/编辑弹窗、删除二次确认、加载/重试/空状态）；`SubjectListView.vue`（真实 `/api/subjects` 分页列表、关键字/学段/年级/状态筛选、新增/编辑弹窗、学段与年级联动、启停开关、删除二次确认与 409 错误提示）；`KnowledgePointListView.vue`（启用科目下拉 `/api/subjects/options`、`/api/knowledge-points/tree` 多级树表格、年级/状态/关键字筛选、新增根/子知识点、编辑、移动（树选择，清空为根级，可填排序值）、删除确认与子节点/引用保护错误提示、空状态与无启用科目引导）；`AiQuestionView.vue`（题库管理 `/ai-question`，替换原"智能出题"占位页：顶部提示 AI 自动组题第三阶段接入；真实 `/api/questions` 分页表格，关键字/科目/题型/难度/年级/状态/知识点树筛选；新建/编辑动态题型表单覆盖单选/多选/判断/填空二维可接受答案/解答评分要点；详情弹窗展示答案/解析/评分标准/知识点及版本信息；版本历史弹窗与历史版本详情；发布/归档/删除二次确认与错误提示；无启用科目引导；移动端自适应无横向溢出）；`SettingsView.vue`（真实用户/租户/角色信息，修改密码入口标注"暂未实现"）；`DashboardView.vue` 除问候语与健康探活外仍为演示数据。工具 `utils/education.ts` 集中学段/年级/难度标签与范围映射；`utils/question.ts` 提供题型/状态选项与标签、答案摘要格式化与评分要点读取。
- **图表**：`components/BaseChart.vue` 封装 ECharts 初始化、响应式 `ResizeObserver`、`option` 深度 watch 更新与卸载 `dispose`；首页趋势图（柱 + 折线双 Y 轴）与雷达图复用该组件。
- **规划页**：P0-2 已将科目管理、知识点管理替换为真实页面，P0-3 将 `/ai-question` 从"智能出题"改为"题库管理"真实页面（路由路径与菜单入口保留，`menu.ts`/`router/index.ts`/首页快捷按钮文案同步更新）；学习报告页面继续复用 `components/ModulePlaceholder.vue`，展示标题、阶段、计划能力、所属后端模块与下一步说明，不提供伪交互。知识点拖动排序为后续增强，当前通过编辑/移动调整排序值与父级。AI 自动组题将在第三阶段接入 `ai-tutor-ai` 后放入题库管理页面。
- **开发代理**：`vite.config.ts` 的 `/api` 代理移除浏览器 `Origin` 请求头，避免通过 `127.0.0.1:5174` 或局域网 IP 访问时写请求被后端 CORS 白名单（默认 `http://localhost:5174`）拒绝；后端 CORS 校验保持不变。
- **视觉**：`styles/index.css` 定义靛蓝主色 `#4f46e5`、背景 `#f5f7fb`、圆角卡片与阴影，并覆盖 Element Plus 主题变量；响应式断点 1240 / 960 / 900 / 640px；支持 `prefers-reduced-motion` 与 `:focus-visible`。
- **构建**：`npm run build` = `vue-tsc --noEmit -p tsconfig.app.json && vite build`；`manualChunks` 拆分 vue / element-plus / echarts / axios。

## 13. 扩展指南

**新增后端业务模块（如第二阶段在 `ai-tutor-learning` 中实现科目）**

1. 在对应模块 `pom.xml` 按需添加依赖（版本统一放父 POM `dependencyManagement`）。
2. 新增 `entity` / `mapper` / `dto` / `service` / `controller`；实体继承审计与逻辑删除约定（参考 `Student`），业务表必须含 `tenant_id`。
3. 在启动类 `@MapperScan` 中加入新的 mapper 包（或放入已扫描的包下）。
4. 在仓库根 `sql/migration/` 新增下一个版本号脚本（当前已用到 V7，新脚本从 `V8__xxx.sql` 起）；`mvn package` 自动打包。
5. 新增接口默认受 JWT 保护；公开接口需在 `SecurityConfig.PUBLIC_ENDPOINTS` 显式登记；需要角色隔离时在 Controller 上使用 `@PreAuthorize`（参考 `QuestionController` / `StudentQuestionController`）。
6. 在 `package-info.java` / `ModuleDescriptor` 中更新模块说明；健康检查自动生效。
7. 涉及答案/敏感内容隔离时，从 Service 层不注入敏感 Mapper，并使用专用脱敏 DTO，避免仅靠前端隐藏。

**新增前端页面**

1. 在 `views/` 下新增页面组件；
2. 在 `router/index.ts` 注册懒加载路由并设置 `meta.title`；
3. 在 `layouts/menu.ts` 增加菜单项（路径、标题、描述、图标）；
4. 在 `api/` 下新增接口函数，统一走 `request<T>()`。

## 14. 关键设计决策与取舍

| 决策 | 原因 |
| --- | --- |
| 统一响应 code 与 HTTP 状态码对齐 | 前端/网关/监控可直接按 HTTP 状态判断，同时保留业务 message 与 traceId |
| 无状态 JWT 而非 Session | 便于未来水平扩展与前后端分离部署；第一阶段不引入 Redis 存会话 |
| 手写实体 getter/setter，不用 Lombok | 减少注解处理器与 IDE 依赖，便于阅读；与 record DTO 搭配 |
| `OffsetDateTime`（UTC）+ `TIMESTAMPTZ` | 避免时区歧义，Jackson 输出 ISO-8601 |
| 逻辑删除 + 部分唯一索引 | 软删除后允许复用学号/编码，同时保证未删除数据唯一 |
| MinIO 建桶放在后端启动而非 init 容器 | 官方 `minio/mc` 镜像不可用；同时让本地直连运行与 Compose 行为一致 |
| 显式引入 `okhttp-jvm:5.1.0` | MinIO SDK 8.6.0 的 OkHttp 5 KMP 构件无法被 Maven 正确解析 |
| 前端 Element Plus 全量引入 | 第一阶段优先稳定与开发速度；体积优化列入后续建议 |
| 不引入 Lombok / MapStruct / OpenAPI 生成器 | 控制依赖与心智负担，保持第一阶段可读与可验证 |
| 前端会话用 `localStorage` + `/api/auth/me` 校验 | 无状态 JWT 下刷新页面可恢复会话；401 统一清理与跳转逻辑集中在 `user` store / `http.ts` / 路由守卫 |
| 后端集成测试使用 Testcontainers 一次性 PostgreSQL | 贴近真实 PostgreSQL 与 Flyway 行为，覆盖跨租户隔离与安全过滤器链，且不依赖本地 `.env` 与持久化数据 |
| `UserInfo.tenantName` 作为展示字段 | 系统设置页需显示当前租户名称；仅由 `AuthService` 从 `SysTenant` 读取，不进入 JWT Claims、不改表结构 |
| 租户一致性使用复合外键 | `subject` / `knowledge_point` 声明 `UNIQUE (id, tenant_id)`，知识点外键引用 `(subject_id, tenant_id)` 与 `(parent_id, tenant_id)`，数据库层杜绝跨租户关联；服务层先按租户校验并返回统一 404/400 |
| `parent_id` 仅作树形层级 | 需求明确前置依赖不是简单父子关系，本次不混用 `parent_id`；前置依赖表 `knowledge_point_prerequisite` 预留为后续独立迁移 |
| 知识点删除保护采用扩展点 | `KnowledgePointReferenceGuard`（`referenceName()` + `countReferences(tenantId, knowledgePointId)`）通过 `ObjectProvider` 注入；P0-3 已注册 `QuestionKnowledgePointReferenceGuard`（统计未删除题目版本关联的不同题目数），命中返回 409 `知识点已被题目引用，无法删除`，同时支持后续其他业务继续扩展 |
| 题目采用“逻辑主体 + 不可变版本” | `question` 保存编码/科目/题型/整体状态，`question_version` 保存题干/难度/年级/版本状态；已发布版本不可原地改，编辑自动建新草稿，发布新版本时旧发布版本转 `ARCHIVED` 保留，满足版本历史与 AI 组题审计需求 |
| 正确答案与选项隔离 | `question_option` 不存 `is_correct`，正确键保存在 `question_answer.answer_data.correctOptionKeys`；答案表与选项/题目主体隔离，客观题参考答案留空时由服务端统一生成，避免多处口径不一致 |
| 学生端答案安全边界落在服务/DTO 层 | `StudentQuestionService` 不注入 `QuestionAnswerMapper` 且只返回 `StudentQuestionVo`；列表/详情脱敏由后端保证，不依赖前端隐藏；学生端只读已发布题目，作答/判分留待后续模块 |
| 题目删除保护预留扩展点 | `QuestionReferenceGuard`（`referenceName()` + `countReferences(tenantId, questionId)`）通过 `ObjectProvider` 注入，删除题目时逐一检查，命中返回 409 `题目已被<名称>引用，无法删除`；P0-4 已接入作业引用保护 |
| 题库权限使用 `@PreAuthorize` 角色隔离 | 教师端 `/api/questions/**` 限 `TENANT_ADMIN`、`TEACHER`，学生端 `/api/student/questions/**` 限 `STUDENT`；`PARENT` 等其余角色 403，未登录 401，复用既有 JWT `ROLE_{roleCode}` 映射，不引入新认证机制 |
| 题目状态与版本状态共用枚举、独立流转 | 题目与版本均使用 `DRAFT/PUBLISHED/ARCHIVED`；同一题目最多一个已发布版本（部分唯一索引兜底），草稿最多一个由服务层保证；归档时未发布草稿及子表逻辑删除，发布记录保留 |
| 题目答案结构化存储用 JSONB | `question_answer.answer_data` 使用 `JSONB` 对象存储按题型约定的结构化字段，兼顾五题型差异与后续自动判分/AI 组题扩展；服务端负责严格校验与规范化 |
| 知识点移动使用 `FieldStrategy.ALWAYS` | 支持将 `parent_id` 写回 `NULL`（移动到根级），避免 MyBatis-Plus 默认忽略 null 更新 |
| 前端知识点树采用 `el-table` 树形数据 | 使用后端返回的嵌套 `children` 与 `row-key` 直接渲染多级树，不引入额外树组件或拖拽依赖；筛选保留祖先链路由后端保证 |
| 前端题库沿用 `/ai-question` 路由 | 保留既有菜单入口与路径，仅将标题/描述改为“题库管理”，顶部明确提示 AI 自动组题第三阶段接入，避免破坏导航与已有链接 |


## 15. 测试策略（第二阶段 P0-1 / P0-2 / P0-3）

- **单元测试（15 个，第一阶段既有，保持通过）**：`ApiResponseTest`（4）、`TenantContextTest`（4）、`JwtTokenProviderTest`（5）、`HealthControllerTest`（2，Mockito）。
- **集成测试（43 个，Testcontainers PostgreSQL 16）**：位于 `ai-tutor-web/src/test/java/com/aitutor/web/integration/`，使用 `@SpringBootTest` + `MockMvc` + 真实 Spring Security 过滤器链。
  - 基类 `AbstractIntegrationTest`：静态单例 `PostgreSQLContainer<>("postgres:16-alpine")`（`org.testcontainers:postgresql` / `junit-jupiter`，test scope，版本由 Spring Boot BOM 管理），启动时执行 Flyway `V1`~`V5`；通过 `@DynamicPropertySource` 覆盖数据源、测试 JWT 密钥与有效期，并清空 `ai-tutor.file.minio.access-key/secret-key` 使 `MinioBucketInitializer` 跳过建桶，不依赖仓库根 `.env` 与 MinIO。`AbstractLearningIntegrationTest` 复用该基类，提供建第二租户账号、创建科目/知识点、创建不同角色账号与登录令牌等辅助方法；`AbstractQuestionIntegrationTest` 在其上提供题目请求构造与五题型夹具辅助。
  - `AuthControllerIntegrationTest`（7 个）：登录成功（`token`/`tokenType`/`expiresIn`/`user` 含 `tenantName`、无密码字段）、错误密码 401 统一提示、未知租户/用户 401、空字段 400 聚合消息、`/api/auth/me` 未认证 401、成功 200、篡改/非法令牌 401。
  - `StudentControllerIntegrationTest`（10 个，类级 `@Transactional` 自动回滚）：种子学生列表与分页、关键词/年级/状态筛选、新增默认值与服务端写入 `tenantId`/审计字段、重复学号 409、字段校验 400、更新（全量清空可选字段、`status` 为空保持原值、刷新 `updatedAt`）、逻辑删除（`deleted=1`、再查 404、同学号可复用）、未认证 401、跨租户 GET/PUT/DELETE 均 404、客户端伪造 `tenantId` 参数或 `X-Tenant-Id` 请求头不改变数据范围且跨租户可重复学号。
  - `SubjectControllerIntegrationTest`（5 个，`@Transactional` 回滚）：新增/列表/筛选（关键字、学段、年级区间、状态）/更新/启停/options/逻辑删除与编码复用；必填/格式/学段枚举/年级倒挂/学段不匹配校验与重复编码 409；科目下存在知识点删除保护 409；全部接口未认证 401；跨租户不可读/改/启停/删（均 404）、跨租户可重复编码且伪造 `tenantId`/`X-Tenant-Id` 无效。
  - `KnowledgePointControllerIntegrationTest`（7 个，`@Transactional` 回滚）：三级树结构与排序、按年级/状态/关键字筛选保留祖先链路与空结果/非法参数/不存在科目；详情/父级（根节点省略 data）/子级、新增自动排序、更新、排序、移动（含移回根级写 `NULL`）、删除与编码复用；移动自身/子/孙节点 400 且父子关系不变、跨科目父节点 400、不存在目标 404；删除有子节点 409 并自底向上删除成功；字段校验/年级范围/重复编码 409/不存在资源 404；全部接口未认证 401；跨租户不可访问科目树/知识点/父级/子级/更新/排序/移动/删除，且不能将其他租户科目或父节点关联到自己的知识点（DB 无跨租户记录）。
  - `KnowledgePointReferenceGuardIntegrationTest`（1 个）：通过 `@Import(@TestConfiguration)` 注册模拟"题目"引用 Guard，验证被引用知识点删除返回 409 `知识点已被题目引用，无法删除` 且 `deleted=0`，未引用知识点可删除，移除引用后可删除。
  - `QuestionControllerIntegrationTest`（8 个，`@Transactional` 回滚）：覆盖五种题型创建/详情（单选、多选、判断、填空多答案、解答评分要点）、校验文案聚合（字段缺失、题型/选项/答案规则、年级/知识点/编码）、知识点与编码规则（跨科目 400、不存在 404、重复编码 409、逻辑删除后编码复用）、版本发布归档流转（草稿→发布→编辑生成新草稿→再发布→归档，历史版本保留与草稿清理、归档后操作 409）、列表筛选分页（关键字/科目/题型/难度/年级/状态/知识点，非法筛选 400）、删除级联与引用 Guard 409、跨租户隔离（读写/发布/归档/版本均 404）、角色权限（未登录 401、TENANT_ADMIN 与 TEACHER 可访问、PARENT/STUDENT 403）。
  - `StudentQuestionControllerIntegrationTest`（3 个，`@Transactional` 回滚）：学生端仅返回已发布题目当前发布版本（草稿/归档/不存在/跨租户 404），响应字段严格脱敏（不含答案/解析/评分标准/正确性标记），筛选与发布新版本后学生端切换版本，以及权限（未登录 401、教师/管理员/家长 403、学生 200）。
  - `QuestionKnowledgePointGuardIntegrationTest`（1 个，`@Transactional` 回滚）：草稿、已发布、归档版本对知识点的引用均阻止删除知识点（409 `知识点已被题目引用，无法删除`），删除题目后解除保护可删除知识点。
  - `QuestionReferenceGuardIntegrationTest`（1 个，`@Transactional` 回滚）：通过测试配置注册模拟"作业"引用 Guard，命中时删除题目返回 409 `题目已被作业引用，无法删除` 且题目保留；移除引用后可删除。
- **后端测试命令**：在 `backend/` 执行 `mvn clean package`（或 `mvn test`）；本机 Docker 需可用且能获取 `postgres:16-alpine` 镜像。P0-3 实测总计 58 个测试全部通过（原有 45 + 新增 13：教师端题库 8 + 学生端题库 3 + 知识点引用 Guard 1 + 题目引用 Guard 1）。
- **前端构建与端到端**：`npm run build`（`vue-tsc --noEmit` + `vite build`）；浏览器端到端使用 Playwright Chromium 覆盖登录/退出、路由守卫、401 处理、学生 CRUD、系统设置"暂未实现"提示、科目 CRUD/筛选/启停/重复编码/删除保护、知识点三级树/新增子级/编辑/移动/筛选保留祖先/重复编码/删除保护/自底向上删除、题库空态/AI 第三阶段提示/客户端校验/单选与解答题创建/筛选与重置/发布/编辑已发布自动生成草稿/再发布/详情/版本历史与历史版本查看/重复编码 409/删除及桌面（1440×900）与移动端（390×844）无横向溢出（P0-3 脚本 `/tmp/opencode/browser-check/phase2-p03.mjs`，13 项检查通过；脚本尚未纳入仓库与 CI）。
- **测试数据**：集成测试通过事务回滚，不污染数据库；E2E 创建的科目/知识点/题目及其版本、选项、答案、关联记录在验证后已物理清理并重置序列，数据库保持 V1/V2 种子状态（1 租户 / 1 用户 / 1 学生；0 科目 / 0 知识点 / 0 题目）。

## 16. 作业归档与错题复习（P0-4/P0-5）

- 教师 `HomeworkService.grade()` 在事务内锁定提交记录、保存逐题评分与提交状态，然后调用数据库归档函数。所有失分作答归档，归档数与期望不一致时抛错回滚。V7 迁移用同一函数回填历史已批改失分记录。
- `WrongQuestionService` 以登录租户为查询边界，学生通过账号绑定档案解析本人 ID。教师和租户管理员查询本租户。学生只能读写本人错题，历史查询先检查父错题。学生档案管理接口限教师与租户管理员。
- 错题根据原作业绑定的题目版本读取选项、按原版本知识点关联筛选，并显示归档时的知识点名称与编码、题干、姓名、科目与作业标题、原作答、评分及批注。错题响应遵循学生答案可见范围。教师可通过已有题库和作业详情接口查看参考答案。
- 学生复习和独立自评更新均锁定错题行，UUID 幂等请求重放返回原记录；复习写入与自评更新原子提交。
- Vue 错题页面根据角色调用独立的学生或教师 API。学生菜单提供本人作业、错题和系统设置；教师可筛选学生，错题页只读。查询使用请求序号避免旧响应覆盖新筛选，复习失败重试沿用相同载荷的 UUID，待确认的请求按租户、账号、错题在会话存储中缓存。
- P0-5 已具备实现，真实 PostgreSQL 集成及跨角色页面验收结果见开发计划。
