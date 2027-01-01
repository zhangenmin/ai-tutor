# AI 私教 · 智慧教学管理平台（AI Tutor）

面向 K12 教学场景的 AI 私人家教系统。当前仓库在 **第一阶段：基础架构初始化** 的底座之上，已完成 **第二阶段 P0-1**（前端登录认证流程、学生档案真实 CRUD、系统设置）、**P0-2**（科目管理、多级知识点树管理：Flyway V3/V4、后端接口、Testcontainers 集成测试、真实前端页面）与 **P0-3**（基础题库管理：Flyway V5 五表、教师端题目 CRUD/版本发布归档/版本历史、学生端只读脱敏接口、角色权限、真实前端题库管理页面）。

> 第一阶段只做基础架构；第二阶段 P0-1/P0-2/P0-3 已接入认证、学生档案、科目与知识点管理、题库管理；作业、错题本、学习报告与完整 AI 功能尚未实现，也不引入 Redis、LangGraph、多 Agent 等超出范围的能力。知识点前置依赖表 `knowledge_point_prerequisite` 本次仅预留设计，未实现。AI 自动组题计划在第三阶段接入 `ai-tutor-ai`，本期不提供 AI 出题、作业、错题本或自动判分；学生端只读已发布题目，不提供作答/判分接口。

---

## 一、当前阶段交付范围

| 类别 | 已交付内容 |
| --- | --- |
| 后端 | Java 21 + Spring Boot 3.5 多模块 Maven 工程（7 个子模块 + 父 POM）；统一响应/异常/日志；`GET /api/health`；OpenAPI 文档；JWT 登录与当前用户；学生档案基础 CRUD；科目管理（CRUD、启停、学段/年级筛选、编码唯一、删除保护）；知识点管理（多级树、移动/排序、循环防护、删除保护与题目引用 Guard 扩展点）；**题库管理**（五题型、题目逻辑主体 + 不可变内容版本、选项/答案/知识点隔离关联、CRUD、发布/归档、版本历史、编码唯一、删除保护与 `QuestionReferenceGuard` 扩展点、知识点删除保护已注册题目引用 Guard）；教师端 `/api/questions/**` 限 `TENANT_ADMIN`/`TEACHER`，学生端 `/api/student/questions/**` 限 `STUDENT` 且只返回已发布题目脱敏内容；全部业务数据多租户隔离；Flyway 自动迁移；MinIO 客户端工厂与启动建桶 |
| 数据库 | PostgreSQL 16，共 10 张业务表：`sys_tenant`、`sys_user`、`student`（V1/V2），P0-2 新增 `subject`（V3）、`knowledge_point`（V4，含复合外键防跨租户关联），P0-3 新增题库五表 `question`、`question_version`、`question_option`、`question_answer`、`question_knowledge_point`（V5，含题目/版本/选项/答案/知识点关联、同租户同科目复合外键与单发布版本部分唯一索引）；种子数据（演示租户、管理员、1 条示例学生） |
| 前端 | Vue 3 + TypeScript + Vite + Element Plus + Pinia + Vue Router + Axios + ECharts；后台布局（桌面可折叠侧栏 / 移动端抽屉）；9 个菜单（`/ai-question` 菜单标题为"题库管理"）；**登录认证流程**（登录页、JWT 保存、`/api/auth/me` 会话校验、路由守卫、Axios 统一携带 Bearer、401 清理并跳登录、退出登录）；**首页**为演示数据页面（含 ECharts 图表、学生学习概览、今日动态、后端健康探活）；**学生档案**、**科目管理**（列表/搜索筛选/新增编辑/启停/删除/学段年级联动）、**知识点管理**（科目选择/多级树/新增根与子级/编辑/移动/删除确认/筛选保留祖先）、**题库管理**（顶部 AI 第三阶段提示、筛选区、动态题型新建/编辑表单、分页表格、详情与版本历史弹窗、发布/归档/删除确认、无启用科目引导）与**系统设置**已接入真实后端 API；其余 3 个页面（作业批改、错题本、学习报告）为"规划中"占位页 |
| 基础设施 | `docker-compose.yml`：PostgreSQL（持久化卷 + 健康检查）+ MinIO（独立持久化卷）；所有端口仅绑定 `127.0.0.1`；密码全部走环境变量 |
| 测试 | 后端 58 个测试全部通过：原有 15 个单元测试（common 8 + system 5 + web 健康检查 2）+ 43 个 Testcontainers PostgreSQL 16 集成测试（认证 7 + 学生 10 + 科目 5 + 知识点 7 + 知识点引用 Guard 1 + 题库教师端 8 + 题库学生端 3 + 知识点-题目引用 Guard 1 + 题目引用 Guard 1） |
| 文档 | 本 README 与 `docs/` 下的架构、数据库、接口、开发计划文档（均已同步 P0-3） |

---

## 二、技术栈与实际版本

### 后端

| 组件 | 版本 | 说明 |
| --- | --- | --- |
| JDK | OpenJDK 21.0.13.1 | 编译 `release 21` |
| Maven | 3.8.7 | 多模块构建 |
| Spring Boot | 3.5.16 | 继承 `spring-boot-starter-parent` |
| Spring Framework / Security | 6.2.19 / 6.5.11 | 由 Boot BOM 管理 |
| MyBatis-Plus | 3.5.19 | 含 `mybatis-plus-jsqlparser` 3.5.19、`mybatis-spring` 3.0.6 |
| PostgreSQL JDBC | 42.7.11 | Boot BOM 管理 |
| Flyway | 11.7.2 | `flyway-core` + `flyway-database-postgresql` |
| HikariCP | 6.3.3 | 连接池 |
| springdoc-openapi | 2.10.3 | Swagger UI 5.36.0 / swagger-core 2.2.56 |
| JJWT | 0.12.7 | `jjwt-api` / `jjwt-impl` / `jjwt-jackson` |
| MinIO Java SDK | 8.6.0 | 显式补充 `okhttp-jvm` 5.1.0（Maven 无法解析 OkHttp 5 的 Gradle 元数据） |
| Jackson / Logback / Tomcat | 2.21.4 / 1.5.34 / 10.1.55 | 由 Boot BOM 管理 |

### 前端（`npm ls --depth=0` 实测）

| 组件 | 版本 | 组件 | 版本 |
| --- | --- | --- | --- |
| Node.js / npm | 22.22.0 / 10.9.4 | Vue | 3.5.48 |
| Vue Router | 4.6.5 | Pinia | 3.0.4 |
| Element Plus | 2.14.10 | @element-plus/icons-vue | 2.3.2 |
| Axios | 1.23.0 | ECharts | 5.6.0 |
| Vite | 6.4.6 | @vitejs/plugin-vue | 5.2.4 |
| TypeScript | 5.9.3 | vue-tsc | 3.4.5 |
| @types/node | 22.20.8 | | |

### 基础设施

| 组件 | 版本 / 镜像 | 说明 |
| --- | --- | --- |
| Docker / Compose | 29.5.2 / v5.1.4 | |
| PostgreSQL | `postgres:16-alpine`（实测 PostgreSQL 16.16） | 持久化卷 `ai-tutor-postgres-data` + `pg_isready` 健康检查 |
| MinIO | `elestio/minio:latest`（内置 RELEASE.2025-09-07T16-13-09Z） | 见下方"镜像选型说明" |
| 对象存储卷 | `ai-tutor-minio-data` | 独立于 PostgreSQL 的持久化卷 |

**MinIO 镜像选型说明**：实测官方 `minio/minio`、`quay.io/minio/*`、`minio/mc` 在 Docker Hub 均返回 `object not found`（已不再发布）；`alpine/minio` 存在 `/data` 目录权限风险；最终选用 Docker Hub 认证发布方 Elestio 维护的 `elestio/minio:latest`（实测 API 与 Console 均正常，`/minio/health/live` 返回 200）。该镜像不含 `curl/wget/mc`，因此 Compose 中未配置 MinIO healthcheck，由后端启动时的 `MinioBucketInitializer` 负责自动建桶。

---

## 三、项目目录结构

```text
ai-tutor/
├── README.md                       # 本文件
├── .gitignore                      # 忽略 .env、构建产物、日志、IDE 文件
├── .env.example                    # 环境变量模板（无真实密钥，可提交）
├── .env                            # 本地环境变量（由用户生成，已被 gitignore，禁止提交）
├── docker-compose.yml              # PostgreSQL + MinIO 编排
├── docs/
│   ├── architecture.md             # 架构设计
│   ├── database-design.md          # 数据库设计
│   ├── api-design.md               # 接口设计
│   └── development-plan.md         # 分阶段开发计划
├── sql/migration/                  # Flyway 迁移脚本唯一来源
│   ├── V1__init_schema.sql         # 三张基础表与索引
│   ├── V2__init_seed_data.sql      # 演示租户 / 管理员 / 示例学生
│   ├── V3__subject.sql             # 科目表（P0-2）
│   ├── V4__knowledge_point.sql     # 知识点树表（P0-2，复合外键防跨租户关联）
│   └── V5__question_bank.sql       # 题库五表 + 知识点复合唯一键（P0-3）
├── backend/
│   ├── pom.xml                     # 父 POM：版本管理 + 插件管理
│   ├── ai-tutor-common/            # 通用能力：ApiResponse、异常、TraceId、租户上下文、MyBatis-Plus 配置、审计填充
│   ├── ai-tutor-system/            # 系统域：租户/用户实体、JWT 认证、登录与当前用户接口
│   ├── ai-tutor-student/           # 学生域：学生档案 CRUD（租户隔离）
│   ├── ai-tutor-learning/          # 学习业务域：科目管理 + 多级知识点树（P0-2）+ 题库（P0-3，教师/学生端），含知识点/题目引用 Guard 扩展点
│   ├── ai-tutor-ai/                # AI 能力域骨架 + 模型配置绑定（默认关闭）
│   ├── ai-tutor-file/              # 文件域：MinIO 配置、客户端工厂、启动建桶
│   └── ai-tutor-web/               # 启动模块：启动类、健康检查、OpenAPI、application.yml、logback-spring.xml、迁移脚本打包、集成测试
└── frontend/
    ├── package.json / package-lock.json
    ├── vite.config.ts              # 5174 端口、/api 代理（开发代理移除 Origin，避免本机/局域网 Host 被 CORS 误拒）、chunk 拆分
    ├── tsconfig*.json
    ├── index.html / public/favicon.svg
    ├── .env.example                # 前端可选环境变量模板
    └── src/
        ├── main.ts / App.vue / env.d.ts
        ├── api/                    # http.ts（Axios 封装、401 统一处理）、auth.ts、students.ts、subjects.ts、knowledgePoints.ts、questions.ts、health.ts
        ├── types/api.ts            # 与后端对齐的请求/响应类型（含科目、知识点树、题库）
        ├── stores/                 # app.ts（侧栏/抽屉状态）、user.ts（真实登录、用户资料、会话校验与退出）
        ├── router/index.ts         # 登录页 + 9 个业务页面路由与登录守卫
        ├── layouts/                # AppLayout.vue（用户下拉菜单/退出登录）、menu.ts（菜单唯一数据源）
        ├── components/             # AppSidebar.vue、BaseChart.vue（ECharts 封装）、ModulePlaceholder.vue
        ├── utils/                  # auth.ts（token/资料存取）、redirect.ts、error.ts、education.ts（学段/年级/难度标签与范围）、question.ts（题型/状态标签与答案摘要）
        ├── styles/index.css        # 设计变量与 Element Plus 主题覆盖
        └── views/                  # login + dashboard + students + subjects + knowledge + ai-question（题库管理）+ settings + 3 个规划页
```

---

## 四、快速开始

### 1. 环境要求

- JDK 21、Maven 3.8+
- Node.js 20+（开发验证使用 22.22.0）、npm 10+
- Docker 与 Docker Compose v2+

### 2. 配置环境变量

```bash
cp .env.example .env
# 生成强随机密钥并替换占位值（示例）
POSTGRES_PASSWORD=$(openssl rand -hex 16)
MINIO_ROOT_PASSWORD=$(openssl rand -hex 16)
JWT_SECRET=$(openssl rand -hex 32)   # 必须 >= 32 字节，否则后端启动失败
```

请手动将生成的值写入 `.env` 中对应的 `POSTGRES_PASSWORD`、`MINIO_ROOT_PASSWORD`、`JWT_SECRET`。`.env` 已被 `.gitignore` 忽略，**不要提交到版本库**，也不要把真实密钥写入 `.env.example`、`application.yml` 或任何源码。

> 修改 `POSTGRES_PASSWORD` 后首次启动即可；若数据卷已初始化后再改密码，需要同步修改数据库内密码或重建卷。

### 3. 启动基础设施

```bash
docker compose config -q      # 校验编排与环境变量
docker compose up -d
docker compose ps             # 等待 ai-tutor-postgres 变为 healthy
curl -I http://127.0.0.1:9000/minio/health/live   # 期望 200
```

- PostgreSQL：`127.0.0.1:5432`，库 `ai_tutor`，用户 `ai_tutor`（密码来自 `.env`）
- MinIO S3 API：`127.0.0.1:9000`；Console：`http://127.0.0.1:9001`（账号密码来自 `.env`）
- 数据卷：`ai-tutor-postgres-data`、`ai-tutor-minio-data`

### 4. 构建并启动后端

```bash
cd backend
mvn clean package             # 编译 + 运行单元测试与集成测试（Testcontainers，需要本机 Docker）+ 打包可执行 Jar
java -jar ai-tutor-web/target/ai-tutor-web-1.0.0.jar
```

或使用 Maven 插件方式（已实测可用）：

```bash
cd backend
mvn -pl ai-tutor-web -am spring-boot:run
```

启动时后端会：

1. 通过 `spring.config.import` 依次读取当前目录、上级目录、上两级目录的 `.env`（因此请在 `backend/` 目录或其下两级目录内启动，推荐按上面命令在 `backend/` 下执行）；容器部署时直接用环境变量注入即可；
2. 执行 Flyway 迁移（V1 基础表、V2 种子数据、V3 科目、V4 知识点、V5 题库），首次/升级启动日志中可见按版本增量迁移（如 `Migrating schema "public" to version "5 - question bank"` / `Successfully applied ... now at version v5`）；
3. 校验 JWT 密钥（缺失或不足 32 字节则拒绝启动）；
4. 尝试在 MinIO 中创建默认桶 `ai-tutor`（已存在则跳过；MinIO 不可用时仅告警，不阻断启动）。

### 5. 启动前端

```bash
cd frontend
npm install
npm run dev
```

- 开发地址：<http://localhost:5174>（默认 5174，避免与本机 5173 冲突；监听 `0.0.0.0`）
- 前端通过 Vite 代理将 `/api` 转发到 `http://127.0.0.1:8080`；开发代理会移除浏览器 `Origin` 请求头，因此通过 `localhost`、`127.0.0.1` 或局域网 IP 访问 5174 端口均可正常登录（后端 CORS 白名单仍对真实跨域请求生效）
- 生产构建：`npm run build`（先执行 `vue-tsc` 类型检查，再输出 `dist/`）；本地预览：`npm run preview`
- 可选环境变量见 `frontend/.env.example`（`VITE_API_BASE_URL`、`VITE_PROXY_TARGET`）

### 6. 验证清单

```bash
# 后端健康检查（200，status=UP，modules 含 5 个模块）
curl -s http://127.0.0.1:8080/api/health

# OpenAPI / Swagger UI
curl -s -o /dev/null -w "%{http_code}\n" http://127.0.0.1:8080/v3/api-docs
# 浏览器打开 http://127.0.0.1:8080/swagger-ui.html

# 未携带令牌访问受保护接口 -> 401 统一 JSON
curl -s -i http://127.0.0.1:8080/api/students

# 登录（默认演示账号见下方"默认账号与安全提示"）
curl -s -X POST http://127.0.0.1:8080/api/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"tenantCode":"demo","username":"admin","password":"Admin@123456"}'

# 携带返回的 token 访问当前用户、学生、科目、知识点树与题库（题库教师端仅 TENANT_ADMIN/TEACHER 可访问）
TOKEN='<上一步返回的 data.token>'
curl -s -H "Authorization: Bearer $TOKEN" http://127.0.0.1:8080/api/auth/me
curl -s -H "Authorization: Bearer $TOKEN" 'http://127.0.0.1:8080/api/students?page=1&size=10'
curl -s -H "Authorization: Bearer $TOKEN" 'http://127.0.0.1:8080/api/subjects?page=1&size=10'
curl -s -H "Authorization: Bearer $TOKEN" 'http://127.0.0.1:8080/api/knowledge-points/tree?subjectId=1'
curl -s -H "Authorization: Bearer $TOKEN" 'http://127.0.0.1:8080/api/questions?page=1&size=10'

# 数据库表与迁移记录
docker exec ai-tutor-postgres psql -U ai_tutor -d ai_tutor -c '\dt'
docker exec ai-tutor-postgres psql -U ai_tutor -d ai_tutor \
  -c 'SELECT installed_rank, version, description, success FROM flyway_schema_history ORDER BY installed_rank'
```

浏览器访问 <http://localhost:5174>：
- 未登录时任意业务页面都会跳转到登录页 `/login`，并保留 `redirect` 目标；使用下方默认账号登录（租户编码 `demo`、用户名 `admin`、密码 `Admin@123456`）后回到原目标页或首页；
- 首页 Hero 区使用当前登录用户的真实昵称显示问候语，并展示后端探活状态（后端在线时显示"后端服务正常 · v1.0.0"，离线时显示"演示模式 · 后端未连接"）；4 个统计卡片、趋势图/雷达图、学生学习概览表格、今日动态仍为演示数据；
- **学生档案** `/students`：真实调用 `/api/students`，支持分页、关键词（姓名/学号/监护人电话）、年级、状态筛选、新增、编辑、删除（二次确认）、表单校验、错误提示、加载与空数据状态；
- **科目管理** `/subjects`：真实调用 `/api/subjects`，支持分页、关键词、学段、年级、状态筛选，新增/编辑弹窗（学段切换联动年级范围），启用/停用切换，删除二次确认；存在知识点时删除返回 409 并提示原因；
- **知识点管理** `/knowledge-points`：科目下拉来自启用科目（`/api/subjects/options`），`/api/knowledge-points/tree` 展示多级树形表格，支持年级/状态/关键字筛选（命中子节点时保留祖先链路）、新增根/子知识点、编辑、移动（可移到根级或同科目其他父级，防循环）、删除二次确认与子节点/引用删除保护提示、无启用科目引导；拖动排序为后续增强；
- **题库管理** `/ai-question`（菜单"题库管理"，保留原"智能出题"路由路径）：顶部提示 AI 自动组题将在第三阶段接入 `ai-tutor-ai`；真实调用 `/api/questions`，支持关键字/科目（联动知识点树）/题型/难度/年级/状态/知识点筛选与分页；新建/编辑动态题型表单覆盖 `SINGLE_CHOICE`、`MULTIPLE_CHOICE`、`TRUE_FALSE`、`FILL_BLANK`（二维可接受答案）、`SHORT_ANSWER`（评分要点/参考答案/评分标准）；详情弹窗展示答案/解析/评分标准/知识点与版本信息；支持版本历史列表与历史版本查看、发布/归档/删除二次确认、重复编码等 409 提示、无启用科目引导；已发布题目编辑后自动保存为新草稿版本；
- **系统设置** `/settings`：展示当前登录用户、当前租户与角色；"修改密码"入口明确标注"暂未实现"并说明后端尚未提供接口；
- 右上角用户菜单可进入系统设置或"退出登录"（清理本地会话并返回登录页）；可收起/展开侧栏；宽度 `< 900px` 时侧栏切换为抽屉菜单；
- 刷新页面或令牌失效时：路由守卫会调用 `/api/auth/me` 校验会话，401 时自动清理本地会话并跳回登录页。

---

## 五、环境变量说明

### 根目录 `.env`（同时供 Docker Compose 与后端本地运行读取）

| 变量 | 示例 / 默认 | 说明 |
| --- | --- | --- |
| `POSTGRES_DB` | `ai_tutor` | PostgreSQL 数据库名 |
| `POSTGRES_USER` | `ai_tutor` | PostgreSQL 用户名 |
| `POSTGRES_PASSWORD` | **必填，禁止使用示例值** | PostgreSQL 密码，Compose 缺省时报错 |
| `POSTGRES_PORT` | `5432` | 宿主机映射端口（仅绑定 `127.0.0.1`） |
| `MINIO_ENDPOINT` | `http://localhost:9000` | 后端访问 MinIO 的 S3 API 地址；后端以容器运行时改为 `http://minio:9000` |
| `MINIO_ROOT_USER` | **必填** | MinIO Access Key，同时作为后端 `access-key` |
| `MINIO_ROOT_PASSWORD` | **必填** | MinIO Secret Key，同时作为后端 `secret-key` |
| `MINIO_API_PORT` / `MINIO_CONSOLE_PORT` | `9000` / `9001` | MinIO API / Console 宿主机映射端口 |
| `MINIO_BUCKET` | `ai-tutor` | 默认存储桶名，后端启动时自动创建 |
| `MINIO_PRESIGN_EXPIRY_SECONDS` | `3600` | 预签名 URL 默认有效期（为后续私有文件访问预留） |
| `SERVER_PORT` | `8080` | 后端 HTTP 端口 |
| `JWT_SECRET` | **必填，≥ 32 字节** | HMAC 签名密钥（JJWT 按密钥长度自动选择算法，64 字节密钥对应 HS512），缺失或过短时后端启动失败 |
| `JWT_ISSUER` | `ai-tutor` | JWT 签发者（`iss`） |
| `JWT_EXPIRE_MINUTES` | `120` | 访问令牌有效期（分钟） |
| `SWAGGER_ENABLED` | `true` | 是否开放 `/v3/api-docs` 与 Swagger UI；生产建议 `false` |
| `APP_CORS_ALLOWED_ORIGINS` | `http://localhost:5174` | 允许跨域的前端来源，多个用英文逗号分隔 |
| `LOG_PATH` | `logs` | `prod` profile 下文件日志目录 |
| `AI_ENABLED` | `false` | AI 能力总开关（第一阶段不参与任何调用） |
| `AI_PROVIDER` / `AI_BASE_URL` / `AI_API_KEY` / `AI_MODEL` | 空 | 模型接入参数，仅通过环境变量注入，不写入源码或日志 |
| `AI_TIMEOUT_SECONDS` / `AI_TEMPERATURE` | `60` / `0.7` | 模型超时（秒）与采样温度 |

可选进程环境变量（未写入 `.env.example`，按需设置）：`DB_HOST`（默认 `localhost`）、`DB_PORT`（优先于 `POSTGRES_PORT`）、`SPRING_PROFILES_ACTIVE`（默认 `dev`，设为 `prod` 时启用滚动文件日志）、`MAPPER_LOG_LEVEL`（设为 `DEBUG` 可打印 SQL）。

### 前端 `frontend/.env.local`（可选）

| 变量 | 默认 | 说明 |
| --- | --- | --- |
| `VITE_API_BASE_URL` | `/api` | 浏览器端 API 前缀 |
| `VITE_PROXY_TARGET` | `http://127.0.0.1:8080` | 仅开发服务器 `/api` 代理目标 |

> 所有以 `VITE_` 开头的变量都会打包进浏览器端代码，禁止放入任何密钥。

---

## 六、默认账号与安全提示

| 项目 | 值 |
| --- | --- |
| 租户编码 | `demo`（AI 私教演示租户） |
| 用户名 | `admin` |
| 密码 | `Admin@123456` |
| 角色 | `TENANT_ADMIN`（昵称：林老师） |
| 示例学生 | `S20260001` 林小满（初一） |

- 该账号来自 `V2__init_seed_data.sql`，仅用于本地开发与首次登录验证。密码在库中仅保存 BCrypt 哈希。
- **生产环境部署前必须修改该密码或移除种子账号**，并更换 `.env` 中的全部密钥。
- 前端已接入真实登录：登录表单需填写租户编码 `demo`、用户名 `admin`、密码 `Admin@123456`；登录后右上角显示 `/api/auth/me` 返回的真实用户、租户与角色，不再使用静态演示账号。
- 前端仅将 JWT 与不含密码的用户资料缓存在 `localStorage`（键名 `ai-tutor-token`、`ai-tutor-user`），**不会保存密码**；退出登录或收到 401 时会清理这两个键。
- 生产部署请将 `SWAGGER_ENABLED=false`，并通过 HTTPS 与反向代理暴露服务。

---

## 七、统一规范摘要

- **统一响应**：`{ "code": 200, "message": "操作成功", "data": ..., "traceId": "...", "timestamp": 1798550985472 }`；成功恒为 HTTP 200（含 POST），失败时 HTTP 状态码与 `code` 对齐（如 400 / 401 / 404 / 409 / 503）。
- **统一异常**：参数校验、认证/鉴权、数据冲突、未知异常均由 `GlobalExceptionHandler` 转为统一响应，不向前端泄露堆栈。
- **统一日志**：单行格式包含 UTC 时间、级别、线程、`traceId`、`tenantId`、`userId`；`traceId` 由 `TraceIdFilter` 生成或透传 `X-Request-Id`，并写入响应头 `X-Request-Id`；`prod` profile 额外落盘并按天/50MB 滚动压缩（保留 14 天、总量上限 2GB）。
- **多租户**：所有业务表含 `tenant_id`；MyBatis-Plus `TenantLineInnerInterceptor` 自动追加租户条件与写入租户值；`TenantContext` 由 JWT 过滤器写入、由最外层 `TraceIdFilter` 统一清理。
- **数据库变更**：只通过 `sql/migration/V{n}__{description}.sql` 新增迁移，已应用的脚本不可修改；Maven 构建时自动复制到 `classpath:db/migration`。
- **配置与密钥**：`application.yml` 仅引用环境变量占位符；`.env` 不入库，`.env.example` 只保留占位值。

更多细节见 [`docs/architecture.md`](docs/architecture.md)、[`docs/database-design.md`](docs/database-design.md)、[`docs/api-design.md`](docs/api-design.md)、[`docs/development-plan.md`](docs/development-plan.md)。

---

## 八、已知问题与限制

1. **MinIO 镜像为第三方认证发布方**：官方 `minio/minio` 镜像不可用，改用 `elestio/minio:latest`；镜像内无 `curl/wget/mc`，未配置容器 healthcheck，容器刚启动时后端首次建桶可能失败并只记录告警，重启后端（或 MinIO 就绪后再次触发）即可完成建桶。
2. **3 个前端菜单仍为规划占位页**：作业批改、错题本、学习报告仍使用 `ModulePlaceholder` 并明确标注规划阶段，不提供伪功能；首页除问候语与健康探活外仍为演示数据。学生档案、科目管理、知识点管理、题库管理（`/ai-question`）与系统设置已接入真实接口。知识点拖动排序、前置依赖 `knowledge_point_prerequisite` 管理界面为后续增强，当前通过编辑/移动调整排序值与父级。AI 自动组题、作业模块、错题本与自动判分本期未实现；学生端仅有已发布题目只读接口，无作答/判分接口。
3. **修改密码尚未实现**：后端没有修改密码接口，系统设置页仅提供明确标注"暂未实现"的预留入口（点击仅弹出说明，不提交任何修改）。前端没有刷新令牌机制，退出登录通过清理本地会话完成（JWT 无状态，服务端不主动吊销）。
4. **认证能力较基础**：登录接口暂无验证码、失败锁定与速率限制；JWT 为无状态令牌，服务端不能主动吊销（生产化阶段需补齐）。JWT 过滤器在令牌无效时不会直接拒绝请求，而是交由安全链对受保护接口返回 401。前端遇到受保护接口 401 会清理会话并跳转登录页（登录接口自身的 401 留在登录页展示错误）。
5. **种子账号密码公开**：`admin / Admin@123456` 仅用于本地演示，生产必须修改。
6. **AI、Redis、LangGraph、多 Agent 未实现**：`ai-tutor-ai` 仅完成配置绑定（`AiProperties`，`AI_ENABLED` 默认 `false`）与模块声明；`ai-tutor-learning` 已实现科目、知识点与题库管理。知识点删除保护已通过 `KnowledgePointReferenceGuard` 扩展点接入 `QuestionKnowledgePointReferenceGuard`（命中返回 409 `知识点已被题目引用，无法删除`）；题目删除保护的作业等引用检查通过 `QuestionReferenceGuard` 扩展点预留（当前无实现，命中统一返回 409 `题目已被<名称>引用，无法删除`）。无缓存、无消息队列、无异步任务框架。
7. **依赖特殊处理**：MinIO SDK 8.6.0 依赖的 OkHttp 5.1.0 为 Kotlin Multiplatform 构件，Maven 无法解析其 Gradle Module Metadata，已在父 POM 与 `ai-tutor-file` 中显式引入 `com.squareup.okhttp3:okhttp-jvm:5.1.0`。
8. **集成测试依赖本机 Docker 与 PostgreSQL 镜像**：后端现有 58 个测试，其中 15 个为第一阶段原有单元测试（统一响应、租户上下文、JWT 提供者与健康检查），43 个为 Testcontainers 集成测试（使用一次性 `postgres:16-alpine` 容器执行 Flyway V1~V5，覆盖认证接口、学生 CRUD、科目与知识点 CRUD、题库教师端/学生端、角色权限、知识点/题目删除保护、循环移动与跨租户隔离）。本机 Docker 不可用或无法拉取镜像时，集成测试会失败，需先保证 Docker 与镜像可用（本机已缓存 `postgres:16-alpine`）。
9. **后端读取 `.env` 依赖启动目录**：`spring.config.import` 使用 `./`、`../`、`../../` 相对路径，请按 README 在 `backend/` 目录启动；容器化部署应改为环境变量注入。
10. **前端打包体积**：Element Plus 采用全量引入（JS 约 956 KB / gzip 309 KB），ECharts 独立 chunk 约 1.04 MB / gzip 343 KB；后续可改为按需引入与 ECharts 按图表类型注册以减小体积。
11. **仓库尚未初始化 Git**：`.gitignore` 已按"不提交敏感配置"准备就绪，是否 `git init` 由项目需要决定。

---

## 九、下一阶段建议

1. **第二阶段后续业务建模**：按 `docs/development-plan.md` 在 `ai-tutor-learning` 中继续落地作业、错题本、学习报告等表与接口（题库已在 P0-3 通过 `V5__question_bank.sql` 落地，下一批表从 `V6__*.sql` 起每批新增一个 Flyway 版本脚本，所有表继续带 `tenant_id` 与审计字段）；作业模块接入时实现 `QuestionReferenceGuard` 统计作业题目引用并触发 409 删除保护，同时复用题库版本与结构化答案支撑人工批改；按需新增 `knowledge_point_prerequisite` 前置依赖迁移与知识点拖动排序；逐页替换剩余 3 个前端占位页（作业批改、错题本、学习报告），同时补齐修改密码/重置密码接口与系统设置页入口、通用分页组件与前端自动化测试（将 Playwright 脚本纳入仓库与 CI）。
2. **AI 能力接入**：第二阶段末至第三阶段在 `ai-tutor-ai` 建立统一的模型网关抽象（对话、结构化输出、流式输出）与 Prompt 模板管理；通过环境变量配置真实模型，默认关闭，自动组题/批改结果必须进入题库草稿/待审核状态并经教师确认后才发布。
3. **文件能力**：基于 `MinioClientFactory` 增加上传、下载、预签名 URL 接口与文件元数据表，用于头像、作业图片、学习资料。
4. **质量与安全**：在现有 43 个集成测试基础上为新模块继续补充 Testcontainers 集成测试，并把前端 E2E 脚本纳入仓库与 CI；为登录增加速率限制、密码策略与审计；在题库接口已使用 `@PreAuthorize` 的基础上继续细化其他业务模块的角色权限；生产启用 HTTPS，关闭 Swagger。
5. **工程化**：初始化 Git 仓库并配置 CI（`mvn verify` + `npm run build`）；编写后端 Dockerfile 与生产 Compose / 反向代理配置；接入 Actuator 指标与告警。

详细里程碑见 [`docs/development-plan.md`](docs/development-plan.md)。
