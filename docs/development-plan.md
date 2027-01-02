# 分阶段开发计划

## 1. 阶段总览

| 阶段 | 主题 | 核心目标 | 状态 |
| --- | --- | --- | --- |
| 第一阶段 | 基础架构初始化 | 前后端工程可构建、可启动、可联调；多租户/统一响应/异常/日志/健康检查/OpenAPI/Flyway/MinIO/Compose 就绪；不提前开发业务与完整 AI | ✅ 已完成 |
| 第二阶段 | 核心教学业务闭环 | 前端接入真实接口与登录；学生档案完整可用；科目、知识点、题库、作业、错题本、学习报告的数据模型与接口；文件上传 | 🚧 进行中（P0-1 认证与学生档案、P0-2 科目与知识点、P0-3 题库管理已完成，P0-4 作业已实现，P0-5 错题本已实现待集成验收） |
| 第三阶段 | AI 能力落地 | 统一模型网关；智能出题、作业批改、学情分析与个性化建议；教师审核闭环；异步任务与调用审计 | ⏳ 待开始 |
| 第四阶段 | 生产化与规模化 | 权限细化、安全加固、容器化部署、CI/CD、可观测性、备份与性能优化 | ⏳ 待开始 |

> 约束：不引入 Redis、LangGraph、多 Agent（除非后续阶段经单独评审调整）；所有敏感配置继续通过环境变量 / 密钥管理服务注入。

---

## 2. 第一阶段：基础架构初始化（已完成）

### 2.1 交付清单

**工程与基础设施**

- [x] Maven 多模块工程：`common` / `system` / `student` / `learning` / `ai` / `file` / `web`，父 POM 统一版本管理（Java 21、Spring Boot 3.5.16）
- [x] `docker-compose.yml`：`postgres:16-alpine`（持久化卷 + `pg_isready` 健康检查）+ `elestio/minio:latest`（独立持久化卷）；端口仅绑定 `127.0.0.1`；必填变量缺失时 Compose 报错
- [x] `.env.example` 全量模板；本地 `.env` 使用随机强密码生成且被 `.gitignore` 忽略
- [x] 仅 3 张基础表（`sys_tenant`、`sys_user`、`student`）与 Flyway 迁移（V1、V2）
- [x] MinIO 默认桶由后端启动时自动创建（失败仅告警）

**后端**

- [x] 统一响应 `ApiResponse<T>` / `PageResponse<T>` / `ResultCode`；统一异常处理 `GlobalExceptionHandler`
- [x] 统一日志：`TraceIdFilter` + MDC（traceId / tenantId / userId）+ `logback-spring.xml`（`prod` 滚动文件日志）
- [x] 健康检查 `GET /api/health`（数据库延迟、服务版本、5 个模块列表；数据库不可用 503）
- [x] OpenAPI：`OpenApiConfiguration`、`/v3/api-docs`、`/swagger-ui.html`、`bearerAuth` 方案
- [x] 预留多租户：业务表 `tenant_id`、`TenantContext`、`TenantLineInnerInterceptor`、审计字段自动填充、逻辑删除
- [x] 无状态 JWT 认证：`POST /api/auth/login`、`GET /api/auth/me`、BCrypt、401/403 JSON 处理
- [x] 学生档案基础 CRUD（分页/关键字/年级/状态筛选、学号租户内唯一 409、参数校验 400、逻辑删除、跨租户 404）
- [x] AI 配置预留：`AiProperties`（`AI_ENABLED=false`，不打印 API Key）
- [x] 单元测试 15 个（common 8 + system 5 + web 2）

**前端**

- [x] Vue 3 + TypeScript + Vite + Element Plus + Pinia + Vue Router + Axios + ECharts；Vite 端口 5174，`/api` 代理
- [x] 后台布局：桌面可折叠侧栏（236px / 76px）、移动端抽屉（< 900px）、吸顶头部、面包屑标题
- [x] 9 个菜单路由（懒加载）；首页演示数据页面（Hero + 4 统计卡 + 2 个 ECharts 图表 + 学生概览表格 + 今日动态 + 后端健康探活）
- [x] 其余 8 个页面为明确的"规划中"占位页（不提供伪功能；第二阶段 P0-1 接入学生档案与系统设置后剩余 6 个占位页）
- [x] 响应式适配（桌面 / 平板 / 手机）、`prefers-reduced-motion`、`:focus-visible`
- [x] 生产构建通过（`vue-tsc` 类型检查 + `vite build`）

### 2.2 第一阶段验收结果（实测）

| 验收项 | 结果 |
| --- | --- |
| `mvn clean package` | ✅ 8 个模块全部 BUILD SUCCESS；15 个单元测试全部通过；生成 `ai-tutor-web/target/ai-tutor-web-1.0.0.jar` |
| `npm run build` | ✅ `vue-tsc` 无错误；Vite 构建成功（约 20s） |
| PostgreSQL / MinIO 启动 | ✅ `ai-tutor-postgres` healthy；MinIO live 200、Console 200；`elestio/minio` 版本 RELEASE.2025-09-07T16-13-09Z |
| Flyway 迁移 | ✅ V1、V2 成功；`flyway_schema_history` 2 条记录；仅 3 张业务/基础表 + 历史表 |
| 后端启动（Jar 与 `spring-boot:run`） | ✅ 两种方式均成功；Jar 在 `backend/` 下启动；MinIO 桶 `ai-tutor` 自动创建 |
| `GET /api/health` | ✅ HTTP 200，`status=UP`，`database.status=UP`，5 个模块 |
| OpenAPI | ✅ `/v3/api-docs` 200（5 个路径、`bearerAuth`）；`/swagger-ui.html` 302 → `/swagger-ui/index.html` 200 |
| 认证与鉴权 | ✅ 未带令牌访问 `/api/students` 返回 401；错误密码 401；正确登录返回 JWT；`/api/auth/me` 200 |
| 学生 CRUD 与校验 | ✅ 新增、重复学号 409、参数校验 400、更新（清空 `remark`、刷新 `updatedAt`）、逻辑删除（`deleted=1`，再查 404） |
| 多租户隔离 | ✅ 临时第二租户仅见自己的学生；跨租户 GET/PUT/DELETE 均 404；测试数据已清理 |
| 前端开发服务器 | ✅ 5174 端口 200；`/api/health` 代理返回 200；SPA 路由刷新 200 |
| 浏览器渲染（Playwright Chromium） | ✅ 桌面 1440×900 与手机 390×844 首页/规划页无控制台错误、无请求失败、无横向溢出；2 个 ECharts 画布正常；抽屉导航与侧栏折叠正常 |

---

## 3. 第二阶段：核心教学业务闭环

**目标**：把"基础架构"变成可日常使用的教学管理工具，形成"学生 → 科目/知识点 → 题库 → 作业 → 错题 → 报告"的第一版数据闭环（不含 AI 生成）。

### 3.1 已完成：P0-1 认证与学生档案（2026-12-29）

**前端**

- [x] 登录页 `views/login/LoginView.vue`：租户编码（默认 `demo`）+ 用户名 + 密码，表单校验、错误提示、加载态、密码显示切换；真实调用 `POST /api/auth/login`。
- [x] 会话管理：`utils/auth.ts` 仅在 `localStorage` 保存 JWT（`ai-tutor-token`）与不含密码的用户资料（`ai-tutor-user`）、**不保存密码**；`stores/user.ts` 管理 `token` / `profile` / `sessionChecked` 与 `displayName`、`roleLabel`、`tenantLabel` 等展示属性。
- [x] 路由守卫：`/login` 为公开页；未登录访问业务页跳转登录并携带站内 `redirect`；已登录访问 `/login` 跳转首页或安全 `redirect`；首次导航/刷新通过 `GET /api/auth/me` 校验会话，失败则清理会话。
- [x] Axios 统一处理：请求拦截器注入 `Authorization: Bearer <token>`；受保护接口 401 时清理本地与 Pinia 会话并跳转登录页（保留 `redirect`）；登录接口自身 401 留在登录页展示错误。
- [x] 退出登录：`AppLayout.vue` 用户下拉菜单提供"系统设置 / 退出登录"，退出清理本地会话并返回登录页（后端无登出接口，JWT 无状态）。
- [x] 学生档案页 `views/students/StudentListView.vue`：全部走真实 `/api/students`，支持分页（10/20/50）、关键词（姓名/学号/监护人电话）、年级与状态筛选、新增/编辑共用弹窗（完整校验、未来出生日期禁用、空串转 `null`、保留 `avatarUrl`）、删除二次确认、后端错误展示、加载/重试/空状态、移动端表格横向滚动与单列表单。
- [x] 系统设置页 `views/settings/SettingsView.vue`：展示 `/api/auth/me` 返回的用户（ID/用户名/昵称/邮箱/角色）、租户（名称/编码/ID），说明租户由后端认证上下文解析；"修改密码"入口明确标注"暂未实现"，点击仅弹出说明，不提交修改。
- [x] 首页问候语改用真实用户昵称；侧栏阶段文案更新为"第二阶段 · 核心教学业务"。
- [x] 开发代理修复：`vite.config.ts` 代理移除浏览器 `Origin` 头，避免通过 `127.0.0.1:5174` 或局域网 IP 访问时 POST 请求被后端 CORS 白名单（默认 `http://localhost:5174`）拒绝；后端 CORS 校验本身保持不变。

**后端**

- [x] `UserInfo` 增加纯展示字段 `tenantName`，登录与 `/api/auth/me` 从 `SysTenant` 取值返回；JWT 生成/解析机制、Claims、表结构均未改动。
- [x] `ai-tutor-web/pom.xml` 增加 `org.testcontainers:postgresql`、`org.testcontainers:junit-jupiter`（test scope，版本由 Spring Boot BOM 管理）。
- [x] 新增 `AbstractIntegrationTest`（静态一次性 `postgres:16-alpine` 容器 + Flyway + `@DynamicPropertySource` 覆盖数据源与测试 JWT 密钥，清空 MinIO 凭证跳过建桶）。
- [x] `AuthControllerIntegrationTest`（7 个）：登录成功字段（含 `tenantName`、`expiresIn`、无密码字段）、错误密码 401 统一提示、未知租户/用户 401、空字段 400 聚合消息、`/api/auth/me` 未认证/成功/篡改令牌 401。
- [x] `StudentControllerIntegrationTest`（10 个，`@Transactional` 回滚）：列表与种子数据、关键词/年级/状态筛选、新增默认值与服务端写入 `tenantId`/审计字段、重复学号 409、字段校验 400、更新（清空可选字段、`status` 为空保持原值、刷新 `updatedAt`）、逻辑删除（`deleted=1`、再查 404、学号可复用）、未认证 401、跨租户不可读/改/删（均 404）、客户端伪造 `tenantId`/`X-Tenant-Id` 无效且跨租户可重复学号。
- [x] 文档同步：`docs/api-design.md` 增加 `tenantName` 与前端会话说明，修正分页参数"越界返回 400"为实际"钳制到合法范围"、修正 404 提示为 `学生不存在`。

**P0-1 验证结果（实测）**

| 验收项 | 结果 |
| --- | --- |
| `mvn clean package`（`backend/`） | ✅ BUILD SUCCESS；32 个测试全部通过：原有 15 个单元测试（common 8 + system 5 + web 健康检查 2）+ 新增 17 个集成测试（认证 7 + 学生与跨租户隔离 10）；生成 `ai-tutor-web-1.0.0.jar` |
| `npm run build`（`frontend/`） | ✅ `vue-tsc --noEmit` 无错误；Vite 构建成功（2287 个模块） |
| 后端运行 | ✅ 新 Jar 重启后 `/api/health` 200；`/api/auth/me` 返回 `tenantName=AI 私教演示租户` |
| Playwright 端到端（桌面 1440×900 + 手机 390×844） | ✅ 20 项检查全部通过：未登录跳转、登录校验与错误密码、登录成功与 `redirect`、已登录访问 `/login` 跳首页、刷新会话恢复、设置展示与"暂未实现"弹窗、学生新增/重复学号 409/编辑/归档/筛选/删除二次确认/删除后详情 404、退出清理、无效令牌与页面内 401 处理、手机端无横向溢出；无页面错误、无请求失败、无非预期控制台错误 |
| 测试数据清理 | ✅ 验证后删除 E2E 创建的学生记录（逻辑删除行已物理清理），数据库恢复为 1 租户 / 1 用户 / 1 学生（`S20260001 林小满`） |
| 数据库结构 | ✅ 未修改：无新增 Flyway 迁移，无表/字段/索引变更 |

### 3.2 已完成：P0-2 科目管理与知识点管理（2026-12-30）

**数据库与后端**

- [x] Flyway `V3__subject.sql`：创建 `subject` 表，含学段枚举校验、年级范围与状态检查约束、`(tenant_id, subject_code) WHERE deleted = 0` 部分唯一索引、`UNIQUE (id, tenant_id)` 与筛选索引；不改 V1/V2。
- [x] Flyway `V4__knowledge_point.sql`：创建 `knowledge_point` 表，含多级 `parent_id`、`(subject_id, tenant_id) → subject(id, tenant_id)` 与 `(parent_id, tenant_id) → knowledge_point(id, tenant_id)` 复合外键（数据库层防跨租户关联）、非自引用检查、租户内编码部分唯一索引与树查询索引。
- [x] `ai-tutor-learning` 落地 `EducationStage`、`Subject` / `KnowledgePoint` 实体与 Mapper、`SubjectService`、`KnowledgePointService`、`KnowledgePointReferenceGuard` 扩展点及对应 Controller/DTO；`AiTutorApplication` 的 `@MapperScan` 增加 `com.aitutor.learning.mapper`，`ai-tutor-learning/pom.xml` 增加 springdoc 依赖。
- [x] 科目接口：`GET /api/subjects`（分页，`keyword/educationStage/grade/status` 筛选，`grade` 命中区间，非法筛选 400）、`GET /api/subjects/options`（启用科目，按最低年级与 ID 升序）、`GET /api/subjects/{id}`、`POST /api/subjects`、`PUT /api/subjects/{id}`、`PATCH /api/subjects/{id}/status`、`DELETE /api/subjects/{id}`；科目编码 trim 后租户内唯一，重复 409 `科目编码已存在：X`；学段与年级范围（小学 1-6 / 初中 7-9 / 高中 10-12）服务层校验。
- [x] 知识点接口：`GET /api/knowledge-points/tree?subjectId=&grade=&status=&keyword=`（嵌套多级树，按 `sortOrder,id` 排序，过滤保留祖先链路，空结果显示 `[]`；对历史脏数据中的环做防御）、`GET /{id}`、`GET /{id}/parent`（根节点省略 `data`）、`GET /{id}/children`、`POST`、`PUT /{id}`（科目/父节点不可改）、`PATCH /{id}/sort`、`PATCH /{id}/move`（`parentId` 可空移回根级，向上回溯祖先链禁止移入自身/子孙，目标须同科目同租户）、`DELETE /{id}`。
- [x] 删除保护：删除科目时若存在未删除知识点返回 409 `科目下存在知识点，无法删除`；删除知识点时若存在未删除子节点返回 409 `该知识点下存在子节点，无法删除`；通过 `KnowledgePointReferenceGuard`（`referenceName()` + `countReferences(tenantId, knowledgePointId)`，`ObjectProvider` 注入，默认无实现）在删除前检查题目等业务引用，命中返回 409 `知识点已被<名称>引用，无法删除`；使用 `@TableField(updateStrategy = FieldStrategy.ALWAYS)` 支持 `parentId` 移回根级写 `NULL`。
- [x] **范围说明**：`parent_id` 仅表示树形层级，不作为前置依赖；前置依赖表 `knowledge_point_prerequisite` 本次未实现，已在数据库与接口文档中预留独立迁移设计。本次不提前开发题库与 AI 功能。
- [x] 集成测试（新增 13 个，全部通过）：`SubjectControllerIntegrationTest`（5）、`KnowledgePointControllerIntegrationTest`（7）、`KnowledgePointReferenceGuardIntegrationTest`（1，使用 `@Import(@TestConfiguration)` 注册模拟"题目"引用 Guard）。覆盖不同租户互访科目/知识点（均 404）、跨租户科目/父节点关联（服务层拒绝且 DB 无跨租户记录）、循环父子移动（自身/子/孙）、删除父节点/科目/被引用知识点保护、未登录 401、参数校验 400 与重复编码 409、种子与租户 B 数据在事务中回滚。

**前端**

- [x] `types/api.ts` 追加科目与知识点类型；新增 `utils/education.ts`（学段、年级、难度标签与范围映射）、`api/subjects.ts`、`api/knowledgePoints.ts`；前端不传 `tenant_id` / `tenantId`。
- [x] `views/subjects/SubjectListView.vue` 替换占位页：真实 `/api/subjects` 分页列表、关键字/学段/年级/状态筛选、新增/编辑弹窗（学段切换联动年级范围、编码与必填校验）、启停开关、删除二次确认与 409 错误提示、加载/错误/空状态、移动端布局。
- [x] `views/knowledge/KnowledgePointListView.vue` 替换占位页：启用科目下拉（`/api/subjects/options`）、`/api/knowledge-points/tree` 多级树表格（默认展开）、年级/状态/关键字筛选、新增根/子知识点（子级默认继承父级年级）、编辑（名称/难度/排序值等）、移动弹窗（树选择目标父级，清空为根级，可选排序值）、删除确认与子节点/引用保护错误提示、无启用科目引导；拖动排序列为后续增强，当前通过编辑/移动调整排序值与父级。
- [x] 菜单描述更新；调用 `npm run build`（`vue-tsc --noEmit` + Vite 构建）成功。

**P0-2 验证结果（实测）**

| 验收项 | 结果 |
| --- | --- |
| `mvn clean package`（`backend/`） | ✅ BUILD SUCCESS；45 个测试全部通过：原有 32 个（15 单元 + 17 集成）保持通过 + 新增 13 个集成测试（科目 5 + 知识点 7 + 题目引用 Guard 1）；生成 `ai-tutor-web-1.0.0.jar` |
| Testcontainers | ✅ 使用一次性 `postgres:16-alpine` 从空库执行 V1~V4 迁移成功；30 个集成测试（原有 17 + 新增 13）覆盖租户隔离、循环移动、删除保护、认证与参数校验 |
| `npm run build`（`frontend/`） | ✅ `vue-tsc --noEmit` 无错误；Vite 构建成功（2292 个模块） |
| Flyway 本地迁移 | ✅ 重启后端后自动应用 V3 `subject`、V4 `knowledge point`，`flyway_schema_history` 4 条全部成功（当前版本 v4）；新增表 `subject`、`knowledge_point` |
| OpenAPI | ✅ `/v3/api-docs` 已包含 `/api/subjects/**` 与 `/api/knowledge-points/**` 共 11 组路径及中文描述 |
| Playwright 端到端（桌面 1440×900 + 手机 390×844） | ✅ 19 项检查全部通过：科目创建/校验/学段年级联动/重复编码 409/搜索筛选/启停/编辑/删除保护/删除；知识点科目下拉/三级树创建/重复编码 409/编辑难度与排序/关键字筛选保留祖先链/移动到根级/子节点删除保护 409/自底向上删除/无启用科目引导/科目多知识点删除保护 409；移动端两页无横向溢出；无页面错误、无请求失败、无非预期控制台错误 |
| 测试数据清理 | ✅ E2E 创建的科目与知识点逻辑删除行已物理清理并重置序列；数据库保持 1 租户 / 1 用户 / 1 学生（`S20260001 林小满`）、0 科目 / 0 知识点 |

### 3.3 已完成：P0-3 基础题库管理（2026-12-30）

**数据库与后端**

- [x] Flyway `V5__question_bank.sql`（仅新增，不修改 V1-V4）：为 `knowledge_point` 增加 `UNIQUE (id, subject_id, tenant_id)`；创建五表 `question`（题目逻辑主体）、`question_version`（不可变内容版本）、`question_option`（选项，不含正确性标记）、`question_answer`（答案与解析，JSONB 结构化答案）、`question_knowledge_point`（版本级题目-知识点多对多关联）；所有表带 `tenant_id`、审计字段、逻辑删除；含题型/状态/难度/年级/JSONB 检查约束、租户内编码部分唯一索引、单已发布版本部分唯一索引、同租户/同科目复合外键。
- [x] `ai-tutor-learning` 新增 `QuestionType`（`SINGLE_CHOICE`/`MULTIPLE_CHOICE`/`TRUE_FALSE`/`FILL_BLANK`/`SHORT_ANSWER`）、`QuestionStatus`（`DRAFT`/`PUBLISHED`/`ARCHIVED`）及题库实体/Mapper/DTO；新增 `JsonbMapTypeHandler` 支持 `JSONB ↔ Map`；更新 `LearningModuleConfiguration` 模块描述为"科目管理、知识点树与题库（第二阶段 P0-2/P0-3 已接入）"。
- [x] `QuestionService`（教师端）：题目 CRUD、五题型严格校验（选项 2-8 个且正确键在 `answer.answerData.correctOptionKeys`；单选恰 1 个/多选至少 2 个；判断布尔值；填空二维可接受答案；解答参考答案必填与可选评分要点/评分标准）；客观题 `referenceAnswer` 留空由服务端生成；题目编码/所属科目/题型创建后不可修改；编码租户内未删除唯一（逻辑删除后可复用），重复 409；校验错误按 400 返回 `字段: 消息`；列表分页筛选 `keyword/subjectId/questionType/difficulty/grade/status/knowledgePointId`（分页钳制、非法筛选 400）；详情返回最新工作版本；版本发布/归档状态流转；版本历史与指定历史版本详情；删除级联逻辑删除与 `QuestionReferenceGuard` 检查（命中 409 `题目已被<名称>引用，无法删除`）。
- [x] 版本与状态流转：新建创建题目 `DRAFT` + `v1 DRAFT`；草稿原地更新；已发布题目编辑自动创建 `v(n+1) DRAFT` 且原发布版本不变；发布新草稿时旧发布版本转 `ARCHIVED` 保留；归档仅允许已发布题目，题目与当前发布版本转 `ARCHIVED`，未发布草稿及其选项/答案/知识点关联逻辑删除；归档后编辑/发布/再次归档均 409；操作不存在/跨租户题目统一 404。
- [x] 答案隔离：选项表与 DTO 均不含 `isCorrect`；教师端列表不返回答案与解析；详情与历史版本详情仅教师端返回 `answer`。
- [x] `StudentQuestionService` / `StudentQuestionController`：学生端只读接口 `GET /api/student/questions` 与 `GET /api/student/questions/{id}`（无 `status` 筛选），只返回当前租户 `PUBLISHED` 题目的当前发布版本；服务不注入 `QuestionAnswerMapper`；`StudentQuestionVo` 字段仅 `id/questionCode/questionType/stem/difficulty/gradeMin/gradeMax/subjectId/subjectName/knowledgePoints/options/versionNo`，不含 `answerData/referenceAnswer/explanation/scoringRubric/correctOptionKeys/isCorrect/answer`；草稿/归档/已删除/跨租户统一 404；不提供作答/判分接口。
- [x] 角色权限：`QuestionController` 类级 `@PreAuthorize("hasAnyRole('TENANT_ADMIN', 'TEACHER')")`；`StudentQuestionController` 类级 `@PreAuthorize("hasRole('STUDENT')")`；未登录 401，`PARENT` 等其他角色 403。
- [x] 引用保护：实现 `QuestionKnowledgePointReferenceGuard`（`KnowledgePointReferenceGuard` 实现，统计未删除题目版本关联的不同题目数）注册到知识点删除保护，命中返回 409 `知识点已被题目引用，无法删除`（删除题目后解除）；新增 `QuestionReferenceGuard` 扩展点（`referenceName()` + `countReferences(tenantId, questionId)`，`ObjectProvider` 注入，默认无实现）为作业模块预留。
- [x] 集成测试新增 13 个全部通过：`QuestionControllerIntegrationTest`（8：五题型、校验文案、知识点与编码规则、发布归档流转、筛选分页、删除级联、租户隔离、角色权限）、`StudentQuestionControllerIntegrationTest`（3：仅已发布、响应脱敏与版本切换、权限 401/403）、`QuestionKnowledgePointGuardIntegrationTest`（1：草稿/发布/归档引用保护与删除题目后解除）、`QuestionReferenceGuardIntegrationTest`（1：模拟作业引用返回 409）；既有测试保持通过。

**前端**

- [x] `types/api.ts` 追加题库类型与请求/响应 payload；新增 `api/questions.ts`（教师端列表/详情/新增/更新/发布/归档/版本历史/指定版本/删除，不传 `tenant_id`）与 `utils/question.ts`（题型/状态选项、标签与标签样式、`formatAnswerSummary`、`scoringPointsOf`）。
- [x] `views/ai-question/AiQuestionView.vue` 替换原"智能出题"占位页：顶部提示 AI 自动组题第三阶段接入 `ai-tutor-ai`、本期不提供 AI 出题与自动判分；筛选区（关键字/科目/联动知识点树/题型/难度/年级/状态/查询/重置）；分页表格展示编码、题干与知识点、科目、题型、难度、适用年级、状态与版本、更新时间、操作；新建/编辑动态表单（科目/编码/题型/题干/难度/年级/知识点树/选择题选项与正确项/判断/填空二维可接受答案/解答评分要点与评分标准/参考答案/解析）；编辑已发布题目提示自动创建新草稿；详情弹窗展示答案/解析/评分标准/知识点/版本信息；版本历史与历史版本查看；发布/归档/删除二次确认与服务端错误展示；无启用科目引导；桌面与移动端自适应。
- [x] `layouts/menu.ts`、`router/index.ts` 将 `/ai-question` 标题改为"题库管理"（描述"题目、答案与版本维护"），保留路径与菜单入口；`DashboardView.vue` 快捷按钮文案同步改为"题库管理"。

**P0-3 验证结果（实测）**

| 验收项 | 结果 |
| --- | --- |
| `mvn clean package`（`backend/`） | ✅ BUILD SUCCESS；58 个测试全部通过：原有 45 个（15 单元 + 30 集成）保持通过 + 新增 13 个集成测试（教师端题库 8 + 学生端题库 3 + 知识点题目引用 Guard 1 + 题目引用 Guard 1）；生成 `ai-tutor-web-1.0.0.jar` |
| Testcontainers | ✅ 使用一次性 `postgres:16-alpine` 从空库执行 V1~V5 迁移成功；43 个集成测试覆盖题库五题型、校验文案、版本发布归档、学生端脱敏、角色权限、删除保护与跨租户隔离 |
| `npm run build`（`frontend/`） | ✅ `vue-tsc --noEmit` 无错误；Vite 构建成功（2295 个模块，约 24s） |
| Flyway 本地迁移 | ✅ 重启后端后自动应用 V5 `question bank`，`flyway_schema_history` 5 条全部成功（当前版本 v5）；新增表 `question`、`question_version`、`question_option`、`question_answer`、`question_knowledge_point`，V1-V4 未改动 |
| OpenAPI | ✅ `/v3/api-docs` 含 8 个题库路径（`/api/questions` 列表/新增、`/{id}` 详情/更新/删除、`/{id}/publish`、`/{id}/archive`、`/{id}/versions`、`/{id}/versions/{versionNo}`、`/api/student/questions` 列表、`/api/student/questions/{id}` 详情）；`StudentQuestionVo` 属性无答案/解析/正确性字段；`QuestionOptionVo` 无 `isCorrect` |
| Playwright 端到端（桌面 1440×900 + 手机 390×844） | ✅ 13 项检查全部通过：AI 第三阶段提示、无启用科目空态与禁用新建、客户端校验、新建单选题（两知识点）、新建解答题（评分要点/参考答案/评分标准）、题型与知识点树筛选及重置、发布、编辑已发布自动生成 v2 草稿并重发（旧 v1 归档保留）、详情与答案摘要、版本历史与 v1 历史详情、重复编码 409 文案、删除、移动端列表/新建表单/详情弹窗无横向溢出；无页面错误、无请求失败、无预期外控制台错误（重复编码用例仅出现 1 条预期的 409 资源日志） |
| 测试数据清理 | ✅ E2E 创建的科目/知识点/题目及其版本、选项、答案、知识点关联记录已物理清理并重置序列；数据库保持 1 租户 / 1 用户 / 1 学生（`S20260001 林小满`）、0 科目 / 0 知识点 / 0 题目 |

### 3.4 P0-4 作业与人工批改（已实现）

- `V6__homework.sql` 创建作业、作业题目、学生提交及逐题作答四表，并增加账号绑定约束。
- 教师与租户管理员创建草稿、选择已发布题目、发布并分配给在读学生、跟踪提交及人工批改。已发布作业绑定原题目版本，引用保护阻止删除被作业引用的题目。
- 学生通过 `/api/student/homeworks` 查看本人作业、提交、查看教师反馈，响应遵循答案脱敏规则。
- `/homework-review` 和 `/my-homeworks` 已使用真实 API。历史 P0-4 验收记录未在本批重跑确认。

### 3.5 P0-5 错题本（已实现，集成验收待完成）

- `V7__wrong_book.sql` 增加错题及复习记录两表，实时批改与 V6 历史回填共用归档函数。所有题型按本题得分小于分值归档，零分、部分得分和未作答失分均包含，保留批改时间与原版本关联。
- 批改、失分题归档共用事务，唯一来源按租户、提交、题目约束。学生本人可维护 `UNMASTERED`/`MASTERED` 自评。复习 UUID 幂等写入与自评更新共用事务，旧请求重放不覆盖后续自评。
- `/api/student/wrong-questions` 提供本人读写，`/api/wrong-questions` 提供教师及租户管理员只读，学生档案管理限教师与租户管理员。
- `/wrong-book` 支持分页、关键词、科目、知识点、掌握状态、教师学生筛选、原题详情、复习历史、错误重试与移动端布局。学生可新增复习和切换掌握状态。
**P0-5 本批验证结果（2027-01-02）**

| 验收项 | 实际结果 |
| --- | --- |
| `mvn -o -DskipTests test-compile`（`backend/`） | ✅ BUILD SUCCESS，8 个模块通过；测试源码编译阶段显示 up to date，包含新增迁移测试类 |
| 后端测试日志 `/tmp/ai-tutor-backend-verify-final.log` | ✅ 16 个单元测试通过（common 8 + system 5 + health 2 + WrongQuestionService 1）。全项目共 71 项测试，其中 55 个 Testcontainers 集成测试因 Docker socket 初始化时报 `java.net.SocketException: Operation not permitted`，未执行有效断言；不能视为集成测试通过。58 项是 P0-3 阶段的历史测试数，不是当前总数 |
| `npm run build`（`frontend/`） | ✅ TypeScript 校验成功；Vite 编译 2304 个模块 |
| Chromium 页面联调 | 未完成：headless Chromium 启动触发 `sandbox_host_linux.cc:41`、`shutdown: Operation not permitted (1)` 并以 `SIGTRAP` 退出；教师批改至学生复习的真实页面流程和移动端检查未验收 |
| V7 空库/从 V6 升级迁移、归档事务及租户访问边界 | 待在允许 Docker socket 的环境执行 Testcontainers 集成验收 |

### 3.6 后续前端

- [ ] 学习报告页面接入真实接口，替换 `ModulePlaceholder` 占位页；题库管理页顶部预留 AI 自动组题入口在第三阶段接入。
- [ ] 知识点拖动排序增强（当前已支持编辑/移动调整排序值与父级）；知识点前置依赖管理界面（依赖 `knowledge_point_prerequisite` 后续迁移）。
- [ ] 系统设置页补齐修改密码/重置密码表单（需后端接口）；账号管理（教师/学生/家长）界面。
- [ ] 通用组件：表格分页封装、表单错误处理、`usePagination` 等；按需引入 Element Plus 以减小体积。
- [ ] 质量：引入 ESLint + Prettier（或 Biome）与基础组件测试（可选 Vitest）。

### 3.7 后续后端与数据库

| 优先级 | 内容 | 说明 |
| --- | --- | --- |
| ~~P0~~ 已完成 | ~~科目 `subject`~~ | P0-2 已实现 CRUD、启停、学段/年级筛选与删除保护 |
| ~~P0~~ 已完成 | ~~知识点 `knowledge_point`~~ | P0-2 已实现多级树、移动/排序、删除保护与引用 Guard 扩展点 |
| ~~P0~~ 已完成 | ~~题库 `question` 五表~~ | P0-3 已实现五题型、题目版本发布/归档/历史、学生端脱敏只读、角色权限、`QuestionKnowledgePointReferenceGuard` 与 `QuestionReferenceGuard` 扩展点 |
| P1 | 前置依赖 `knowledge_point_prerequisite` | 独立迁移；关联前置知识点，约束同租户/同科目、不可自依赖，服务层检测依赖环（本次仅预留设计） |
| P0-4 已实现 | 作业四表 | 布置作业、学生提交、人工批改、题目引用保护 |
| P0-5 已实现待集成验收 | 错题与复习记录 | 失分题归档、历史回填、学生自评与复习、教师只读 |
| P1 | 学习报告聚合接口 | 先由 SQL 聚合生成周期统计（学习时长/正确率/知识点掌握度趋势），图表数据接口 |
| P1 | 文件接口 | 基于 `MinioClientFactory`：上传（限制类型/大小）、预签名访问、删除；`file_object` 元数据表 |
| P1 | 账号与角色 | 教师/学生/家长账号管理接口；在题库接口已使用 `@PreAuthorize` 的基础上继续覆盖其他业务接口；密码修改与重置（含修改密码接口） |
| P2 | 学习行为埋点 | 学习时长、练习记录等原始表，为报告与 AI 学情分析供数 |

**迁移脚本规划**：已编写 `V3__subject.sql`、`V4__knowledge_point.sql`、`V5__question_bank.sql`、`V6__homework.sql`、`V7__wrong_book.sql`；后续从 V8 按交付顺序新增文件、学习行为等迁移（前置依赖如先实施可插入为独立版本，保持只增不改；实际版本号按交付顺序递增）。

### 3.8 第二阶段验收标准

- 前端可完成登录 → 管理学生 → 维护科目与知识点 → 录题 → 布置与批改作业 → 错题自动归档 → 查看报告的主流程；
- 所有新表带 `tenant_id`、审计字段、逻辑删除与合适索引；跨租户访问全部返回 404/403；
- 所有新接口有 OpenAPI 描述、参数校验与统一错误码；新增关键集成测试（Testcontainers）。

---

## 4. 第三阶段：AI 能力落地

**目标**：在 `ai-tutor-ai` 建立可替换、可审计、可控成本的模型接入层，落地智能出题、作业批改与学情分析。

### 4.1 统一模型网关

- 抽象 `ChatModelGateway`（同步对话、结构化输出/JSON Schema、流式输出）与供应商适配器（OpenAI 兼容协议优先），配置全部来自 `ai-tutor.ai.*` 环境变量。
- 密钥只从环境变量/密钥管理读取，禁止落库明文与日志输出；按租户维度做调用配额与成本统计。
- `ai_call_log` 记录：场景、模型、token 用量、耗时、状态、脱敏后的摘要（不存密钥）；失败重试与超时（`AI_TIMEOUT_SECONDS`）可配置。
- Prompt 模板集中在代码或配置资源中并版本化，不在数据库存未审核的自由文本指令。

### 4.2 业务场景

| 场景 | 能力 | 人工把关 |
| --- | --- | --- |
| 智能出题 | 按科目/知识点/题型/难度/数量生成题目、答案与解析；结合错题本生成个性化巩固卷 | 生成结果先进入"待审核"状态，教师确认/编辑后才入库组卷 |
| 作业批改 | 客观题自动判分；主观题给出评分建议、批注与错因归类；图片作业可结合 OCR/多模态模型 | 教师复核后反馈学生；批改结果同步错题本 |
| 学情分析 | 基于统计聚合与错题分布生成周期学习报告评语与提升建议 | 报告标注"AI 生成建议"，教师可修改 |
| 错题复习 | 依据错题与掌握度推荐复习计划与同类题 | 学生/教师可调整计划 |

### 4.3 工程能力

- 长耗时 AI 任务改为异步任务（数据库任务表 + 轮询/SSE 推送进度；是否引入轻量队列视规模评估，仍不默认引入 Redis）。
- 流式响应（SSE）用于出题/批改反馈场景；前端封装流式读取与取消。
- 降级与熔断：模型不可用或未配置（`AI_ENABLED=false`）时，相关功能给出明确提示并回退到人工模式，不影响核心教学业务。
- 评测：为出题/批改建立小规模回归样例集，记录人工抽检准确率。

### 4.4 第三阶段验收标准

- `AI_ENABLED=false` 时系统功能完整可用、AI 入口给出明确说明；开启后智能出题、作业批改、学情分析三条链路可端到端演示；
- 所有 AI 结果均经教师审核才进入正式数据；调用日志可追踪用量与耗时；
- 密钥零硬编码、零日志泄露。

---

## 5. 第四阶段：生产化与规模化

- **安全**：全站 HTTPS 与安全响应头；登录速率限制/失败锁定/验证码；密码策略与定期轮换；JWT 密钥轮换与可选短时令牌+刷新；最小权限与审计日志；`SWAGGER_ENABLED=false`。
- **部署**：后端与前端 Dockerfile（多阶段构建）、生产 Compose 或 Kubernetes 清单、反向代理（Nginx/Caddy）与静态资源托管；数据库与对象存储备份策略；`.env` 改为密钥管理服务/容器 Secret。
- **可观测性**：接入 Actuator + Prometheus 指标、健康探针、慢 SQL 与错误告警；日志采集与 traceId 关联。
- **质量与交付**：Git 仓库 + CI（后端 `mvn verify`、前端 `npm run build`、镜像构建）；Testcontainers 集成测试与端到端冒烟；数据库迁移演练与回滚预案。
- **性能**：前端 Element Plus 按需引入、ECharts 按图表注册；后端针对列表与报告查询加索引/分页优化；按需引入缓存（届时评估 Redis）与对象存储 CDN。

---

## 6. 风险与注意事项

| 风险 | 影响 | 应对 |
| --- | --- | --- |
| MinIO 官方镜像不可用，依赖第三方镜像 `elestio/minio` | 镜像供应链与升级风险 | 锁定并记录内置版本；后续可评估自建镜像或替换为其他 S3 兼容存储（代码已通过 `MinioClientFactory` 隔离） |
| AI 生成内容质量与成本不可控 | 错题/错误讲解影响教学 | 全部 AI 结果人工审核；记录用量与评测；可关闭开关回退人工 |
| 多租户越权 | 数据泄露 | 全链路 `tenant_id` + 拦截器 + 跨租户测试用例；原生 SQL 必须显式租户条件并评审 |
| 种子账号与默认配置 | 生产安全 | 部署清单强制修改密码/移除种子账号、关闭 Swagger、更换密钥 |
| 数据库迁移不可逆 | 升级失败 | 只增不改、上线前在副本演练；重要变更采用扩展-迁移-收缩模式 |
| 前端依赖体积 | 移动端首屏加载慢 | 第二阶段起按需引入 Element Plus 与 ECharts 模块化注册；路由级懒加载已就绪 |
| 单库单实例瓶颈 | 规模增长后性能 | 先以索引、分页、只读查询优化为主；需要时再引入读写分离/缓存/搜索引擎 |

---

## 7. 下一步立即行动（建议顺序）

1. 初始化 Git 仓库，提交第一阶段与第二阶段 P0-1、P0-2、P0-3 基线（确认 `.env` 未被纳入）。
2. （已完成）P0-1：前端登录认证流程、路由守卫、401 处理与退出登录；学生档案页接入 `/api/students`；系统设置页展示真实用户/租户/角色；后端补充 Testcontainers 认证与学生接口集成测试。
3. （已完成）P0-2：`V3__subject.sql`、`V4__knowledge_point.sql` 与科目/知识点后端接口、集成测试、OpenAPI；前端科目管理与知识点管理页接入真实接口。前置依赖表 `knowledge_point_prerequisite` 已预留设计，本次未实现。
4. （已完成）P0-3：`V5__question_bank.sql` 五表与题库教师端/学生端接口、角色权限、`QuestionKnowledgePointReferenceGuard`/`QuestionReferenceGuard`、集成测试、OpenAPI；前端 `/ai-question` 替换为题库管理真实页面，顶部保留 AI 自动组题第三阶段接入提示。
5. P0-4 作业、P0-5 错题本已实现；完成 P0-5 集成验收后推进报告聚合接口与学习报告页面；补齐修改密码/重置密码后端接口并接入系统设置页；视需要增加前置依赖 `knowledge_point_prerequisite` 迁移与知识点拖动排序增强；把 Playwright E2E 脚本纳入仓库与 CI。
6. 第二阶段末评审 AI 网关方案，准备第三阶段接入（智能出题基于题库版本模型，生成结果进入草稿并经教师确认后发布）。
