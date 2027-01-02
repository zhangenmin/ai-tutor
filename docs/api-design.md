# 接口设计（第一阶段 + 第二阶段 P0-1 至 P0-5）

> P0-2 新增科目管理（`/api/subjects`）与知识点管理（`/api/knowledge-points`）共 11 组接口；P0-3 新增教师端题库管理（`/api/questions/**`，仅 `TENANT_ADMIN`、`TEACHER`）与学生端只读题库（`/api/student/questions/**`，仅 `STUDENT`）共 8 组路径 / 11 个操作。所有接口均需 Bearer 令牌、按登录租户自动隔离，并已补充 OpenAPI 注解（可通过 `/v3/api-docs` 与 Swagger UI 查看）。所有错误保持统一响应结构，跨租户/不存在资源统一返回 404 不泄露存在性；参数校验 400 消息按 `字段: 消息` 使用中文分号 `；` 聚合；成功恒为 HTTP 200 + `code=200`。

## 1. 基础约定

| 项目 | 约定 |
| --- | --- |
| Base URL | `http://localhost:8080`（开发环境前端通过 Vite 代理 `/api` 访问） |
| 数据格式 | 请求与响应均为 `application/json; charset=UTF-8` |
| 认证方式 | `Authorization: Bearer <JWT>`（除公开接口外均需携带） |
| 链路追踪 | 请求可携带 `X-Request-Id`（1~64 位，仅 `[A-Za-z0-9._-]`）；未携带时服务端生成 32 位 hex；响应头 `X-Request-Id` 与响应体 `traceId` 一致 |
| 时间格式 | 时间戳为 UTC ISO-8601（如 `2026-12-29T13:29:11.116049Z`）；`birthDate` 为 `YYYY-MM-DD`；`timestamp` 为毫秒时间戳 |
| 在线文档 | Swagger UI：`/swagger-ui.html`；OpenAPI JSON：`/v3/api-docs`（可用 `SWAGGER_ENABLED=false` 关闭） |

## 2. 统一响应结构

### 2.1 成功

```json
{
  "code": 200,
  "message": "操作成功",
  "data": {},
  "traceId": "33aeeef5f67e49e78ce0d2b96a65901b",
  "timestamp": 1798551797358
}
```

- 成功统一使用 **HTTP 200**，`code=200`（包括 `POST` 新增，不使用 201）。
- 无返回数据的操作（如删除）不输出 `data` 字段（Jackson `non_null`）。

### 2.2 失败

```json
{
  "code": 404,
  "message": "学生不存在",
  "traceId": "55e85a72db884315b9db82a5c0c63785",
  "timestamp": 1798551797599
}
```

- **HTTP 状态码与 `code` 保持一致**。
- 参数校验失败时，`message` 按 `字段: 消息` 以中文分号 `；` 拼接，例如：
  `name: 姓名不能为空；gender: 性别取值只能为 0/1/2；studentNo: 学号不能为空`
- 健康检查降级是唯一在失败响应中携带 `data` 的接口（`code=503`）。

### 2.3 分页结构 `PageResponse<T>`

```json
{
  "records": [],
  "total": 1,
  "page": 1,
  "size": 10
}
```

### 2.4 错误码

| `code` / HTTP | 枚举（`ResultCode`） | 典型场景 |
| --- | --- | --- |
| 200 | `SUCCESS` | 成功 |
| 400 | `BAD_REQUEST` | 参数校验失败、请求体 JSON 格式错误、参数类型不匹配（分页参数越界不会返回 400，而是按规则钳制，见 4.4.1） |
| 401 | `UNAUTHORIZED` | 未携带/无效/过期令牌、租户或用户名或密码错误、租户上下文缺失 |
| 403 | `FORBIDDEN` | 无权限、租户已到期、账号已停用 |
| 404 | `NOT_FOUND` | 学生/科目/知识点/题目/题目版本不存在、跨租户资源、资源不存在、路由不存在（`NoResourceFoundException`） |
| 405 | `METHOD_NOT_ALLOWED` | 请求方法不支持 |
| 409 | `CONFLICT` | 唯一约束冲突（学号/科目编码/知识点编码/题目编码已存在）、删除保护（科目下存在知识点、知识点下存在子知识点、知识点被题目引用、题目被作业引用）、题目状态冲突（已归档题目不可编辑/发布/归档、当前没有待发布草稿、只有已发布题目可以归档） |
| 413 | `PAYLOAD_TOO_LARGE` | 上传文件超过大小限制（当前 20MB / 请求 25MB） |
| 415 | `UNSUPPORTED_MEDIA_TYPE` | 不支持的 Content-Type |
| 500 | `INTERNAL_ERROR` | 未预期异常（服务端记录完整堆栈，响应不泄露细节） |
| 503 | `SERVICE_UNAVAILABLE` | 数据库不可用（健康检查降级） |

## 3. 认证说明

### 3.1 公开接口（无需令牌）

`GET /api/health`、`POST /api/auth/login`、`/v3/api-docs/**`、`/swagger-ui/**`、`/swagger-ui.html`、`/error`，以及全部 `OPTIONS /**` 预检请求。其余接口均需登录。

### 3.2 JWT 令牌

- 算法：HMAC-SHA，JJWT 0.12.7 `signWith(secretKey)` 按密钥长度自动选择（64 字节密钥实际为 **HS512**；32~47 字节为 HS256）。
- 密钥：环境变量 `JWT_SECRET`，至少 32 字节；启动时校验，不满足直接拒绝启动。
- Claims：`sub` = 用户 ID，`iss` = `JWT_ISSUER`（默认 `ai-tutor`），`iat`、`exp`、`tenantId`、`username`、`role`。
- 有效期：`JWT_EXPIRE_MINUTES`（默认 120 分钟），登录响应返回 `expiresIn`（秒）。
- 使用：请求头 `Authorization: Bearer <token>`。令牌无效/过期时保持匿名，受保护接口由 `RestAuthenticationEntryPoint` 返回 401：`{"code":401,"message":"未认证或登录已过期",...}`。
- 第一阶段无刷新令牌、登出接口与令牌吊销列表；前端退出登录即清理本地保存的令牌与用户资料。

### 3.3 前端会话处理（第二阶段 P0-1 接入）

- 登录成功后前端在 `localStorage` 保存 `ai-tutor-token`（JWT）与 `ai-tutor-user`（不含密码的用户资料），**不保存密码**；请求拦截器自动附加 `Authorization: Bearer <token>`。
- 路由守卫在刷新页面/首次导航时调用 `GET /api/auth/me` 校验会话；未登录或会话失效跳转 `/login?redirect=<站内路径>`，已登录访问 `/login` 跳转首页或 `redirect` 目标。
- 受保护接口返回 401 时，前端统一清理本地会话并跳转登录页；`POST /api/auth/login` 的 401 由登录页就地展示错误，不触发全局跳转。
- 前端不会主动传递 `tenant_id` / `tenantId` 决定数据范围；租户 ID 由后端从 JWT 认证上下文解析。
- 当前后端未提供修改密码与登出接口，前端系统设置页的"修改密码"入口标注为"暂未实现"。

## 4. 接口清单

| 方法 | 路径 | 认证 | 说明 |
| --- | --- | --- | --- |
| GET | `/api/health` | 公开 | 健康检查（服务、数据库、模块） |
| POST | `/api/auth/login` | 公开 | 租户 + 用户名 + 密码登录，签发 JWT |
| GET | `/api/auth/me` | 需要 | 当前登录用户信息 |
| GET | `/api/students` | 需要（`TENANT_ADMIN` / `TEACHER`） | 学生档案分页查询（租户隔离） |
| GET | `/api/students/{id}` | 需要（`TENANT_ADMIN` / `TEACHER`） | 学生档案详情 |
| POST | `/api/students` | 需要（`TENANT_ADMIN` / `TEACHER`） | 新增学生档案 |
| PUT | `/api/students/{id}` | 需要（`TENANT_ADMIN` / `TEACHER`） | 更新学生档案（全量更新可编辑字段） |
| DELETE | `/api/students/{id}` | 需要（`TENANT_ADMIN` / `TEACHER`） | 逻辑删除学生档案 |
| GET | `/api/subjects` | 需要 | 科目分页查询（关键字 / 学段 / 年级 / 状态筛选） |
| GET | `/api/subjects/options` | 需要 | 当前租户启用科目选项（按最低年级、ID 升序） |
| GET | `/api/subjects/{id}` | 需要 | 科目详情 |
| POST | `/api/subjects` | 需要 | 新增科目 |
| PUT | `/api/subjects/{id}` | 需要 | 更新科目（全量更新可编辑字段） |
| PATCH | `/api/subjects/{id}/status` | 需要 | 启用/停用科目 |
| DELETE | `/api/subjects/{id}` | 需要 | 逻辑删除科目（存在知识点时 409） |
| GET | `/api/knowledge-points/tree` | 需要 | 按科目查询知识点嵌套树（grade/status/keyword 过滤保留祖先链路） |
| GET | `/api/knowledge-points/{id}` | 需要 | 知识点详情 |
| GET | `/api/knowledge-points/{id}/parent` | 需要 | 直接父级（根节点不携带 `data` 字段） |
| GET | `/api/knowledge-points/{id}/children` | 需要 | 直接子级（按排序值、ID 升序） |
| POST | `/api/knowledge-points` | 需要 | 新增知识点（根节点或子节点） |
| PUT | `/api/knowledge-points/{id}` | 需要 | 更新知识点（科目/父节点不可改） |
| PATCH | `/api/knowledge-points/{id}/sort` | 需要 | 调整排序值 |
| PATCH | `/api/knowledge-points/{id}/move` | 需要 | 移动到其他父节点或根级（防循环） |
| DELETE | `/api/knowledge-points/{id}` | 需要 | 逻辑删除知识点（子节点/引用保护 409） |
| GET | `/api/questions` | 需要（`TENANT_ADMIN` / `TEACHER`） | 教师端题目分页查询（关键字/科目/题型/难度/年级/状态/知识点筛选，列表不含答案与解析） |
| POST | `/api/questions` | 需要（`TENANT_ADMIN` / `TEACHER`） | 新增题目（创建 `v1 DRAFT` 及选项/答案/知识点关联） |
| GET | `/api/questions/{id}` | 需要（`TENANT_ADMIN` / `TEACHER`） | 教师端题目详情（最新工作版本，含答案/解析/评分标准/知识点/版本信息） |
| PUT | `/api/questions/{id}` | 需要（`TENANT_ADMIN` / `TEACHER`） | 更新题目内容（草稿原地更新；已发布自动创建新草稿） |
| DELETE | `/api/questions/{id}` | 需要（`TENANT_ADMIN` / `TEACHER`） | 逻辑删除题目及其版本/选项/答案/知识点关联（引用保护 409） |
| POST | `/api/questions/{id}/publish` | 需要（`TENANT_ADMIN` / `TEACHER`） | 发布最新草稿（旧发布版本自动归档） |
| POST | `/api/questions/{id}/archive` | 需要（`TENANT_ADMIN` / `TEACHER`） | 归档已发布题目（未发布草稿逻辑删除，归档后只读） |
| GET | `/api/questions/{id}/versions` | 需要（`TENANT_ADMIN` / `TEACHER`） | 查询题目版本历史摘要（不含答案解析） |
| GET | `/api/questions/{id}/versions/{versionNo}` | 需要（`TENANT_ADMIN` / `TEACHER`） | 查询指定历史版本完整详情 |
| GET | `/api/student/questions` | 需要（`STUDENT`） | 学生端分页查询已发布题目（脱敏只读，无答案/解析/正确性标记） |
| GET | `/api/student/questions/{id}` | 需要（`STUDENT`） | 学生端查询已发布题目详情（仅当前发布版本，脱敏） |
| GET / POST / PUT / DELETE | `/api/homeworks/**` | 需要（`TENANT_ADMIN` / `TEACHER`） | 作业管理、提交查询与人工批改（第 4.9 节） |
| GET / POST | `/api/student/homeworks/**` | 需要（`STUDENT`） | 本人作业与提交（第 4.9 节） |
| GET | `/api/wrong-questions/**` | 需要（`TENANT_ADMIN` / `TEACHER`） | 本租户错题与复习历史（第 4.10 节） |
| GET / PATCH / POST | `/api/student/wrong-questions/**` | 需要（`STUDENT`） | 本人错题、复习历史、自评写入（第 4.10 节） |

> 角色说明：题库教师端 `/api/questions/**` 使用 `@PreAuthorize("hasAnyRole('TENANT_ADMIN', 'TEACHER')")`，学生端 `/api/student/questions/**` 使用 `@PreAuthorize("hasRole('STUDENT')")`；未登录 401，角色不满足（如 `PARENT`、教师访问学生端、学生访问教师端）403。

---

### 4.1 健康检查

`GET /api/health` — 公开

**成功（HTTP 200）**

```json
{
  "code": 200,
  "message": "操作成功",
  "data": {
    "status": "UP",
    "service": "ai-tutor-backend",
    "version": "1.0.0",
    "timestamp": "2026-12-29T13:28:05.805693164Z",
    "database": { "status": "UP", "latencyMs": 29 },
    "modules": [
      { "name": "ai-tutor-ai", "description": "AI 能力域（第二阶段起实现）：统一模型接入、智能出题、作业批改、学情分析" },
      { "name": "ai-tutor-file", "description": "文件存储（MinIO）：配置绑定、客户端工厂、存储桶初始化" },
      { "name": "ai-tutor-learning", "description": "学习业务域：科目管理、知识点树与题库（第二阶段 P0-2/P0-3 已接入），已实现作业与错题本，后续承载学习报告" },
      { "name": "ai-tutor-student", "description": "学生档案域：学生档案基础 CRUD（租户隔离、逻辑删除、审计字段自动填充）" },
      { "name": "ai-tutor-system", "description": "系统域：租户与账号基础模型、JWT 认证、登录与当前用户接口" }
    ]
  },
  "traceId": "df9bebc0...",
  "timestamp": 1798550885472
}
```

**数据库不可用（HTTP 503）**：`code=503`，`message="数据库不可用，服务处于降级状态"`，`data.status="DOWN"`、`data.database.status="DOWN"`，HTTP 状态与 `code` 均为 503，`data` 仍携带完整诊断信息。

- `database.latencyMs` 为执行 `SELECT 1` 的耗时（毫秒）。
- `modules` 由各模块提供的 `ModuleDescriptor` Bean 自动汇总并按 `name` 升序排列。

---

### 4.2 登录

`POST /api/auth/login` — 公开

**请求体**

| 字段 | 类型 | 必填 | 约束 | 说明 |
| --- | --- | --- | --- | --- |
| `tenantCode` | string | 是 | 非空，≤ 64 | 租户编码，例如 `demo` |
| `username` | string | 是 | 非空，≤ 64 | 用户名 |
| `password` | string | 是 | 非空，≤ 100 | 密码（明文仅在传输层，服务端使用 BCrypt 比对） |

```json
{
  "tenantCode": "demo",
  "username": "admin",
  "password": "Admin@123456"
}
```

**成功响应（HTTP 200）**

```json
{
  "code": 200,
  "message": "操作成功",
  "data": {
    "token": "eyJhbGciOiJIUzUxMiJ9...",
    "tokenType": "Bearer",
    "expiresIn": 7200,
    "user": {
      "id": 1,
      "tenantId": 1,
      "tenantCode": "demo",
      "tenantName": "AI 私教演示租户",
      "username": "admin",
      "nickname": "林老师",
      "email": "admin@aitutor.local",
      "roleCode": "TENANT_ADMIN"
    }
  },
  "traceId": "33aeeef5f67e49e78ce0d2b96a65901b",
  "timestamp": 1798551797358
}
```

**失败场景**

| HTTP / code | 触发条件 | `message` |
| --- | --- | --- |
| 400 | 字段校验失败 | 如 `tenantCode: 租户编码不能为空` |
| 401 | 租户不存在或已停用、用户不存在、密码错误（统一提示，避免账号/租户枚举） | `租户、用户名或密码错误` |
| 403 | 租户已过期 | `租户已到期，请联系管理员` |
| 403 | 账号已停用 | `账号已被停用，请联系管理员` |

登录成功后会更新 `sys_user.last_login_at`；访问日志记录 `tenantCode` / `username`（不记录密码与 JWT），并写入 `tenantId` / `userId` 到日志 MDC。

`user` 字段（`UserInfo`）包含：`id`、`tenantId`、`tenantCode`、`tenantName`、`username`、`nickname`、`email`、`roleCode`，不包含密码哈希。`tenantName` 为第二阶段 P0-1 新增的纯展示字段，用于系统设置页显示当前租户名称；JWT 机制与 Claims 未做改动。

---

### 4.3 当前登录用户

`GET /api/auth/me` — 需要 Bearer 令牌

**成功响应（HTTP 200）**

```json
{
  "code": 200,
  "message": "操作成功",
  "data": {
    "id": 1,
    "tenantId": 1,
    "tenantCode": "demo",
    "tenantName": "AI 私教演示租户",
    "username": "admin",
    "nickname": "林老师",
    "email": "admin@aitutor.local",
    "roleCode": "TENANT_ADMIN"
  },
  "traceId": "817d3a3457ed46d0be38ad4bb84c2771",
  "timestamp": 1798550986973
}
```

- 查询依赖租户上下文（`sys_user` 自动追加 `tenant_id` 条件）；响应字段与登录接口的 `user` 一致，包含 `tenantName`。
- 失败：401（未认证 / 令牌无效 / 用户不存在或已被删除，提示 `未认证或登录已过期` 或 `用户不存在或已被删除`）、403（账号已停用）。

---

### 4.4 学生档案接口（全部需要 Bearer 令牌，仅 `TENANT_ADMIN` / `TEACHER`，数据按登录租户自动隔离）

#### 公共字段

**`StudentRequest`（新增 / 更新请求体）**

| 字段 | 类型 | 新增必填 | 约束 | 说明 |
| --- | --- | --- | --- | --- |
| `studentNo` | string | 是 | 非空，≤ 32 | 学号，租户内唯一（未删除数据） |
| `name` | string | 是 | 非空，≤ 64 | 姓名 |
| `nickname` | string | 否 | ≤ 64 | 昵称 |
| `gender` | integer | 否 | 0 / 1 / 2 | 0 未知、1 男、2 女；新增为空默认 0 |
| `birthDate` | string | 否 | `YYYY-MM-DD`，必须早于今天 | 出生日期 |
| `grade` | string | 否 | ≤ 32 | 年级 |
| `school` | string | 否 | ≤ 128 | 就读学校 |
| `avatarUrl` | string | 否 | ≤ 512 | 头像地址 |
| `guardianName` | string | 否 | ≤ 64 | 监护人姓名 |
| `guardianPhone` | string | 否 | ≤ 32 | 监护人电话 |
| `status` | integer | 否 | 0 / 1 | 1 在读、0 归档；新增为空默认 1，更新为空保持原值 |
| `remark` | string | 否 | ≤ 500 | 备注 |

> `tenantId`、`createdBy`、`updatedBy`、`createdAt`、`updatedAt`、`deleted` 由服务端维护，请求体不接受这些字段。
> 更新（PUT）为全量更新可编辑字段：可选字段传 `null`/不传时会被清空（`status` 例外，为空时保持原值）。

**`StudentVo`（响应数据）**

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `id` | number | 学生 ID |
| `tenantId` | number | 所属租户 ID |
| `studentNo` | string | 学号 |
| `name` / `nickname` | string | 姓名 / 昵称 |
| `gender` | number | 0 未知、1 男、2 女 |
| `birthDate` | string | 出生日期 `YYYY-MM-DD` |
| `grade` / `school` | string | 年级 / 学校 |
| `avatarUrl` | string | 头像地址 |
| `guardianName` / `guardianPhone` | string | 监护人姓名 / 电话 |
| `status` | number | 1 在读、0 归档 |
| `remark` | string | 备注 |
| `createdAt` / `updatedAt` | string | 创建 / 更新时间（UTC ISO-8601） |

可空字段为空时不输出（`non_null`）。

#### 4.4.1 分页查询学生

`GET /api/students`

| 查询参数 | 类型 | 默认 | 说明 |
| --- | --- | --- | --- |
| `page` | long | `1` | 页码，从 1 开始；`< 1` 会被修正为 `1`（不返回 400） |
| `size` | long | `10` | 每页条数；会被钳制到 `1~100`（`< 1` 按 1 处理，`> 100` 按 100 处理，不返回 400） |
| `keyword` | string | | 关键字（去除首尾空白），模糊匹配姓名 / 学号 / 监护人电话 |
| `grade` | string | | 年级精确匹配（去除首尾空白） |
| `status` | integer | | 状态：1 在读，0 归档（其他值不报错，仅按值匹配） |

排序：`created_at` 降序、`id` 降序。响应中的 `page` / `size` 返回修正后的实际分页值；数据范围完全由 JWT 中的租户上下文决定，客户端传入 `tenantId` 参数或 `X-Tenant-Id` 请求头不会改变查询范围。

**成功响应示例（HTTP 200）**

```json
{
  "code": 200,
  "message": "操作成功",
  "data": {
    "records": [
      {
        "id": 1,
        "tenantId": 1,
        "studentNo": "S20260001",
        "name": "林小满",
        "nickname": "小满",
        "gender": 2,
        "birthDate": "2014-09-01",
        "grade": "初一",
        "school": "示范实验中学",
        "guardianName": "林妈妈",
        "guardianPhone": "13800000000",
        "status": 1,
        "remark": "Flyway 种子数据，用于验证租户隔离与学生档案接口",
        "createdAt": "2026-12-29T13:29:11.116049Z",
        "updatedAt": "2026-12-29T13:29:11.116049Z"
      }
    ],
    "total": 1,
    "page": 1,
    "size": 10
  },
  "traceId": "ba1fc95b5c124614b9174831367e529e",
  "timestamp": 1798551797525
}
```

#### 4.4.2 查询学生详情

`GET /api/students/{id}`

- 成功：`data` 为 `StudentVo`。
- 学生不存在、已删除或属于其他租户：HTTP 404，`message="学生不存在"`（不区分不存在与跨租户，避免泄露其他租户数据是否存在）。

#### 4.4.3 新增学生

`POST /api/students`

请求体为 `StudentRequest`，示例：

```json
{
  "studentNo": "S20260002",
  "name": "测试学生",
  "nickname": "小测",
  "gender": 1,
  "birthDate": "2015-03-01",
  "grade": "初一",
  "school": "测试中学",
  "guardianName": "测试家长",
  "guardianPhone": "13900000000",
  "status": 1,
  "remark": "API 验证"
}
```

- 成功：HTTP 200，`data` 为创建后的 `StudentVo`（含 `id`、`tenantId`、`createdAt`、`updatedAt`）。
- 400：参数校验失败。
- 409：学号在当前租户已存在，`message="学号已存在：S20260002"`。
- `tenant_id` 由租户拦截器自动写入；`created_by` / `updated_by` 取当前登录用户。

#### 4.4.4 更新学生

`PUT /api/students/{id}`

- 请求体为 `StudentRequest`（全量更新可编辑字段）。
- 成功：HTTP 200，`data` 为更新后的 `StudentVo`；`updatedAt` 刷新为当前 UTC 时间，`updatedBy` 更新为当前用户。
- 404：`学生不存在`（不存在、已删除或其他租户）。
- 409：修改后的学号与当前租户内其他未删除学生冲突。
- 校验规则与新增一致；`remark` 等可空字段传 `null` 会被清空；`status` 为 `null` 时保持原值。

#### 4.4.5 删除学生（逻辑删除）

`DELETE /api/students/{id}`

- 成功：HTTP 200，`{"code":200,"message":"操作成功","traceId":"...","timestamp":...}`（无 `data`）。
- 实现为逻辑删除：数据库 `deleted` 置为 1，不物理删除；删除后默认查询与详情不可见。
- 404：`学生不存在`（不存在、已删除或其他租户）。
- 逻辑删除后同一 `studentNo` 可在当前租户重新使用（唯一索引带 `WHERE deleted = 0`）。

---

### 4.5 科目管理接口（全部需要 Bearer 令牌，按登录租户自动隔离）

#### 公共字段（`SubjectVo`）

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `id` | number | 科目 ID |
| `tenantId` | number | 所属租户 ID（服务端从 JWT 上下文写入，前端不传） |
| `subjectCode` | string | 科目编码，租户内未删除记录唯一，格式 `^[A-Za-z0-9_-]+$`，≤ 64 |
| `subjectName` | string | 科目名称，≤ 128 |
| `educationStage` | string | 学段：`PRIMARY` 小学（1-6）、`JUNIOR` 初中（7-9）、`SENIOR` 高中（10-12） |
| `gradeMin` / `gradeMax` | number | 适用年级范围 1-12，`gradeMin <= gradeMax`，且须在学段范围内 |
| `description` | string? | 科目描述，≤ 500；清空时字段省略 |
| `status` | number | 1 启用，0 停用 |
| `createdAt` / `updatedAt` | string | UTC ISO-8601 时间 |

**请求体（新增/更新）**：`subjectCode`、`subjectName`、`educationStage`、`gradeMin`、`gradeMax` 必填；`description`、`status` 可选（新增时 `status` 缺省为 1，更新时 `status` 为 `null` 保持原值；`description` 传空白会清空）。

#### 4.5.1 分页查询科目

`GET /api/subjects?page=1&size=10&keyword=&educationStage=&grade=&status=`

- 分页参数钳制规则同学生接口（`page >= 1`，`size` 限制 1-100）；默认按 `createdAt` 倒序、`id` 倒序。
- `keyword` 模糊匹配编码、名称、描述；`educationStage` 仅接受 `PRIMARY/JUNIOR/SENIOR`（其他值 400）；`grade` 1-12，筛选 `gradeMin <= grade` 且 `gradeMax >= grade`；`status` 0/1。非法筛选值返回 400。
- 响应：`ApiResponse<PageResponse<SubjectVo>>`。

#### 4.5.2 启用科目选项

`GET /api/subjects/options`

- 返回当前租户全部 `status=1` 的科目列表（不分页），按 `gradeMin`、`id` 升序，供知识点页科目下拉使用。
- 响应：`ApiResponse<List<SubjectVo>>`。

#### 4.5.3 查询详情 / 新增 / 更新 / 启停 / 删除

| 方法与路径 | 说明与错误 |
| --- | --- |
| `GET /api/subjects/{id}` | 成功 `SubjectVo`；不存在、已删除或其他租户统一 404 `科目不存在` |
| `POST /api/subjects` | 成功 HTTP 200 + 新科目；字段校验失败 400（`字段: 消息` 用 `；` 拼接）；学段与年级不匹配 400（如 `学段不匹配：小学年级范围为 1-6`）；年级倒挂 400 `最低年级不能大于最高年级`；编码冲突 409 `科目编码已存在：<编码>` |
| `PUT /api/subjects/{id}` | 全量更新可编辑字段；编码与其他未删除科目冲突 409 `科目编码已存在：<编码>`；其他校验同新增；不存在/跨租户 404 |
| `PATCH /api/subjects/{id}/status` | 请求体 `{"status":0}` 或 `{"status":1}`；`status` 必填且仅 0/1；返回更新后的 `SubjectVo` |
| `DELETE /api/subjects/{id}` | 逻辑删除，成功无 `data`；若科目下存在任意未删除知识点返回 409 `科目下存在知识点，无法删除`；不存在/跨租户 404 `科目不存在` |

- 编码冲突以服务层查询 + 数据库部分唯一索引 `(tenant_id, subject_code) WHERE deleted = 0` 双重保证；逻辑删除后编码可在当前租户复用。
- 跨租户读取/更新/启停/删除均返回 404，不泄露资源是否存在；客户端传入的 `tenantId` / `X-Tenant-Id` 不影响数据范围。

---

### 4.6 知识点管理接口（全部需要 Bearer 令牌，按登录租户自动隔离）

#### 公共字段（`KnowledgePointVo`）

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `id` | number | 知识点 ID |
| `tenantId` | number | 所属租户 ID |
| `subjectId` | number | 所属科目 ID（必须同租户；新增后不可通过更新接口修改） |
| `parentId` | number? | 父知识点 ID，`null`/省略表示根节点；仅表示树形层级，不是前置依赖 |
| `pointCode` | string | 知识点编码，租户内未删除记录唯一，格式 `^[A-Za-z0-9_.-]+$`，≤ 64 |
| `pointName` | string | 知识点名称，≤ 128 |
| `description` | string? | 描述，≤ 1000；清空时字段省略 |
| `gradeMin` / `gradeMax` | number | 适用年级 1-12，`gradeMin <= gradeMax`，且必须在所属科目年级范围内 |
| `difficulty` | number | 难度 1-5；新增缺省 2，更新为空保持原值 |
| `sortOrder` | number | 同级排序值 ≥ 0，越小越靠前；新增为空自动取同级最大值 + 10，更新为空保持原值，移动为空自动追加到目标同级末尾 |
| `status` | number | 1 启用，0 停用；新增缺省 1，更新为空保持原值 |
| `createdAt` / `updatedAt` | string | UTC ISO-8601 时间 |

#### 4.6.1 查询知识点树

`GET /api/knowledge-points/tree?subjectId={id}&grade=&status=&keyword=`

- `subjectId` 必填，必须属于当前租户，否则 404 `科目不存在`。
- 返回嵌套树数组 `ApiResponse<List<KnowledgePointTreeVo>>`，每个节点包含上述公共字段与 `children`（无子节点为空数组 `[]`），支持任意多级。
- 同级按 `sortOrder` 升序、`id` 升序排列。
- `grade`（1-12，非法 400）按 `gradeMin <= grade <= gradeMax` 过滤；`status`（0/1，非法 400）精确过滤；`keyword` 匹配编码、名称、描述。
- 过滤命中子/孙节点时**保留其祖先链路**以维持树结构；无匹配节点返回空数组 `[]`。
- 内部防御性检测历史脏数据中的环，避免递归异常。

#### 4.6.2 详情 / 父级 / 子级

| 方法与路径 | 说明 |
| --- | --- |
| `GET /api/knowledge-points/{id}` | 返回 `KnowledgePointVo`；不存在/已删除/跨租户 404 `知识点不存在` |
| `GET /api/knowledge-points/{id}/parent` | 返回直接父级 `KnowledgePointVo`；根节点时成功响应不携带 `data` 字段（`non_null`）；不存在/跨租户 404 |
| `GET /api/knowledge-points/{id}/children` | 返回直接子级数组 `List<KnowledgePointVo>`，按 `sortOrder`、`id` 升序；无子节点返回 `[]`；不存在/跨租户 404 |

#### 4.6.3 新增知识点

`POST /api/knowledge-points`

- 请求体：`subjectId`、`pointCode`、`pointName`、`gradeMin`、`gradeMax` 必填；`parentId` 可选（为空为根节点）；`description`、`difficulty`、`sortOrder`、`status` 可选。
- 校验与错误：
  - 字段校验失败 400（聚合消息，如 `pointCode: 知识点编码不能为空；subjectId: 所属科目不能为空`）；
  - 科目不存在或跨租户 404 `科目不存在`；
  - `parentId` 不存在或跨租户 404 `父知识点不存在`；父节点不属于同一科目 400 `父知识点不属于当前科目`；
  - 年级倒挂 400 `最低年级不能大于最高年级`；超出科目范围 400 `知识点年级范围必须在所属科目范围内（7-9）`；
  - 编码重复 409 `知识点编码已存在：<编码>`；数据库复合外键与部分唯一索引兜底。
- 根节点或任意层级子节点均可新增；返回 HTTP 200 + 新 `KnowledgePointVo`。

#### 4.6.4 更新知识点

`PUT /api/knowledge-points/{id}`

- 请求体：`pointCode`、`pointName`、`gradeMin`、`gradeMax` 必填；`description`、`difficulty`、`sortOrder`、`status` 可选（为空时描述清空，其余保持原值）。
- 所属科目与父节点不可通过本接口修改（更换父级请调用移动接口）。
- 校验同新增；编码与其他知识点冲突 409；知识点不存在/跨租户 404 `知识点不存在`。

#### 4.6.5 调整排序

`PATCH /api/knowledge-points/{id}/sort`，请求体 `{"sortOrder": 20}`

- `sortOrder` 必填且 ≥ 0，否则 400 `sortOrder: 排序值不能为空` / `sortOrder: 排序值不能小于 0`。
- 成功返回更新后的 `KnowledgePointVo`；不存在/跨租户 404。

#### 4.6.6 移动知识点

`PATCH /api/knowledge-points/{id}/move`，请求体 `{"parentId": 10, "sortOrder": 20}`

- `parentId` 为 `null` 表示移动到根级；`sortOrder` 可选（为空时自动追加到目标同级末尾）。
- 禁止移动到自身或任意层级子孙节点下，否则 400 `不能将知识点移动到自身或其子节点下`（服务层从目标父节点向上回溯祖先链检测环）。
- 目标父节点不存在/跨租户 404 `目标父知识点不存在`；目标父节点属于其他科目 400 `目标父知识点不属于当前科目`。
- 成功返回更新后的 `KnowledgePointVo`（移回根级时响应中不包含 `parentId` 字段，数据库实际写入 `NULL`）。

#### 4.6.7 删除知识点

`DELETE /api/knowledge-points/{id}`

- 逻辑删除（`deleted=1`），成功无 `data`；删除后编码可在当前租户复用。
- 存在任意未删除直接子节点时返回 409 `该知识点下存在子知识点，无法删除`（需自底向上删除；不级联删除）。
- 删除前依次调用 `KnowledgePointReferenceGuard` 扩展点；P0-3 已注册题目引用检查实现 `QuestionKnowledgePointReferenceGuard`，当该知识点仍被任意未删除题目版本关联时返回 409 `知识点已被题目引用，无法删除`（删除题目后保护解除）；后续其他业务模块也可继续注册 Guard，命中统一返回 409 `知识点已被<引用名称>引用，无法删除`。
- 不存在/跨租户 404 `知识点不存在`。
- **前置依赖预留**：`parent_id` 仅表示树层级；前置知识点依赖关系计划由后续独立迁移创建 `knowledge_point_prerequisite` 表承载，本次未实现。

---

### 4.7 教师端题库管理接口（P0-3，全部需要 Bearer 令牌，仅 `TENANT_ADMIN` / `TEACHER`）

所有 `/api/questions/**` 接口按当前登录租户自动隔离；跨租户或不存在统一返回 404（不泄露存在性）。题型枚举：`SINGLE_CHOICE` 单选、`MULTIPLE_CHOICE` 多选、`TRUE_FALSE` 判断、`FILL_BLANK` 填空、`SHORT_ANSWER` 解答。状态枚举：`DRAFT` 草稿、`PUBLISHED` 已发布、`ARCHIVED` 已归档。

#### 4.7.1 请求体

**`QuestionCreateRequest`（`POST /api/questions`）**

| 字段 | 类型 | 必填 | 约束 | 说明 |
| --- | --- | --- | --- | --- |
| `subjectId` | number | 是 | 当前租户未删除科目 | 所属科目；**创建后不可修改** |
| `questionCode` | string | 是 | 非空，≤ 64，`^[A-Za-z0-9_.-]+$` | 题目编码；租户内未删除记录唯一，**创建后不可修改** |
| `questionType` | string | 是 | 五种题型枚举之一 | 题型；**创建后不可修改** |
| `stem` | string | 是 | 非空，≤ 20000 | 题干（会 trim） |
| `difficulty` | integer | 否 | 1-5 | 难度，1 最容易、5 最难；为空默认 2 |
| `gradeMin` / `gradeMax` | integer | 是 | 1-12，`gradeMin <= gradeMax`，且须在所属科目年级范围内 | 适用年级范围 |
| `knowledgePointIds` | number[] | 是 | 至少 1 个、元素非空、均存在且属于题目所属科目 | 关联知识点（自动去重） |
| `options` | object[] | 条件必填 | 单选/多选必填 2-8 个；其他题型不得传或传 `[]` | 选项，见下 |
| `answer` | object | 是 | 见 4.7.3 | 答案与解析 |

`options[]`（`QuestionOptionRequest`）：`optionKey` 必须为单个大写字母（业务校验 `^[A-Z]$`，同一题内不可重复）；`optionContent` 非空、≤ 5000 字符；`sortOrder` 可选、≥ 0，默认 0，按 `sortOrder, optionKey` 排序。**选项不包含 `isCorrect` 字段，正确选项保存在 `answer.answerData.correctOptionKeys`。**

**`QuestionUpdateRequest`（`PUT /api/questions/{id}`）**

仅包含 `stem`、`difficulty`、`gradeMin`、`gradeMax`、`knowledgePointIds`、`options`、`answer`，规则同新增；**不接收** `subjectId`、`questionCode`、`questionType`（创建后不可修改）。最新版本为 `DRAFT` 时原地更新该草稿；最新版本为 `PUBLISHED` 时自动创建 `v(n+1) DRAFT`，原已发布版本内容保持不变。已归档题目更新返回 409 `已归档题目不可编辑`。

#### 4.7.2 响应对象

**`QuestionDetailVo`（详情 / 新增 / 更新 / 发布 / 归档 / 指定版本详情）**

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `id` / `tenantId` | number | 题目 ID / 所属租户 ID |
| `subjectId` / `subjectName` | number / string | 所属科目 ID 与名称 |
| `questionCode` | string | 题目编码 |
| `questionType` | string | 题型枚举 |
| `status` | string | 题目整体状态：`DRAFT/PUBLISHED/ARCHIVED` |
| `versionId` / `versionNo` / `versionStatus` | number / number / string | 当前返回的版本 ID、版本号、版本状态 |
| `stem` / `difficulty` / `gradeMin` / `gradeMax` | string / number | 当前版本题干、难度、适用年级 |
| `knowledgePointIds` | number[] | 当前版本关联知识点 ID 列表 |
| `knowledgePoints` | object[] | 精简知识点 `[{id, pointCode, pointName}]` |
| `options` | object[] | `[{optionKey, optionContent, sortOrder}]`，不含正确性标记；非选择题为空数组 |
| `answer` | object? | `{answerData, referenceAnswer, explanation, scoringRubric}`；仅教师端返回 |
| `publishedVersionNo` | number? | 当前已发布版本号；未发布时省略 |
| `latestVersionNo` | number | 最新未删除版本号 |
| `hasDraft` | boolean | 是否存在未删除草稿版本 |
| `publishedAt` | string? | 当前版本发布时间（UTC） |
| `createdAt` / `updatedAt` | string | 创建 / 更新时间（UTC） |

- `GET /api/questions/{id}` 返回**最新工作版本**：存在草稿时取草稿，否则取最新已发布/归档版本。
- `GET /api/questions/{id}/versions/{versionNo}` 返回指定历史版本的完整 `QuestionDetailVo`（`versionNo/versionStatus/stem/options/answer/...` 为该版本内容）。
- `answer.answerData` 为 JSONB 对象，按题型规范化存储：单选/多选 `{"correctOptionKeys":["A"]}`；判断 `{"value":true}`；填空 `{"blanks":[["答案1","同义答案1"]]}`；解答可选 `{"scoringPoints":["要点1"]}`。客观题 `referenceAnswer` 留空时由服务端生成：单选/多选为正确键以 `、` 连接、判断为 `正确`/`错误`、填空为各空可接受答案以 ` / ` 连接、空之间以 `；` 连接。

**`QuestionListVo`（列表项，不含答案与解析）**

`id, tenantId, subjectId, subjectName, questionCode, questionType, status, latestVersionNo, latestVersionStatus, publishedVersionNo, hasDraft, stem, difficulty, gradeMin, gradeMax, knowledgePoints, createdAt, updatedAt`。

**`QuestionVersionSummaryVo`（版本历史摘要，不含答案与解析）**

`id, versionNo, status, stem, difficulty, gradeMin, gradeMax, publishedAt, publishedBy, createdAt, updatedAt`；按 `versionNo` 倒序返回。

#### 4.7.3 答案与解析校验（`answer`）

| 字段 | 说明 |
| --- | --- |
| `answerData` | 必填 JSON 对象（不可为空），按题型校验并规范化，见 4.7.2 |
| `referenceAnswer` | 解答题必填（trim 后非空）；客观题可选，留空由服务端生成 |
| `explanation` | 解析，可选，≤ 10000（前端表单限制） |
| `scoringRubric` | 主观题评分标准，可选 |

校验错误（均 400，统一响应 `message`）示例：

- 选择题：`options: 选择题选项数量必须为 2-8 个`、`options: 选项 key 只能为大写字母 A-Z`、`options: 选项 key 不能重复`、`options: 选项内容不能为空`、`options: 当前题型不能设置选项`
- 答案格式：`answer: 答案不能为空`、`answer.answerData: 答案数据不能为空`
- 单选：`正确答案数量不正确：单选题必须有且仅有 1 个正确选项`
- 多选：`正确答案数量不正确：多选题至少需要 2 个正确选项`、`answer.answerData.correctOptionKeys: 正确选项不能重复`、`answer.answerData.correctOptionKeys: 正确选项必须存在于选项中`
- 判断：`answer.answerData.value: 判断题答案必须为 true 或 false`
- 填空：`answer.answerData.blanks: 填空题至少需要一个空`、`answer.answerData.blanks: 每个空至少提供一个可接受答案`
- 解答：`answer.referenceAnswer: 解答题必须填写参考答案`、`answer.answerData.scoringPoints: 评分要点必须为字符串列表`

其他 400/404/409：`knowledgePointIds: 知识点不能为空`、`knowledgePointIds: 知识点 ID 不能为空`、`知识点不属于当前科目`（400/400/400）；`科目不存在` / `知识点不存在`（404）；`最低年级不能大于最高年级`、`题目年级范围必须在所属科目范围内（7-9）`（400）；`题目编码已存在：<编码>`（409）；`题目不存在`（404）。

#### 4.7.4 列表查询

`GET /api/questions?page=1&size=10&keyword=&subjectId=&questionType=&difficulty=&grade=&status=&knowledgePointId=`

- 分页参数同既有接口：`page >= 1`，`size` 钳制到 1-100；默认按 `updated_at` 倒序、`id` 倒序。
- `keyword` 去除首尾空白，模糊匹配题目编码或题干（题干匹配未删除版本）。
- `subjectId`、`questionType`（五种枚举，非法 400 `题型参数不支持的取值`）、`difficulty`（1-5，非法 400 `难度取值只能为 1-5`）、`grade`（1-12，非法 400 `年级取值只能为 1-12`）、`status`（`DRAFT/PUBLISHED/ARCHIVED`，非法 400 `状态取值只能为 DRAFT/PUBLISHED/ARCHIVED`）、`knowledgePointId`。
- 难度/年级/知识点筛选按“存在匹配的未删除版本”定位题目；列表展示最新未删除版本的内容摘要。响应 `ApiResponse<PageResponse<QuestionListVo>>`。

#### 4.7.5 详情 / 新增 / 更新 / 发布 / 归档 / 版本 / 删除

| 方法与路径 | 说明与错误 |
| --- | --- |
| `GET /api/questions/{id}` | 返回最新工作版本 `QuestionDetailVo`；不存在/已删除/跨租户 404 `题目不存在`（版本缺失 404 `题目版本不存在`） |
| `POST /api/questions` | 创建题目与 `v1 DRAFT`；成功 HTTP 200 + `QuestionDetailVo`；字段校验 400；科目不存在 404 `科目不存在`、知识点不存在 404 `知识点不存在`；重复编码 409 `题目编码已存在：<编码>`；逻辑删除后编码可复用 |
| `PUT /api/questions/{id}` | 草稿原地更新或已发布自动建新草稿；成功 200 + `QuestionDetailVo`；已归档 409 `已归档题目不可编辑`；不存在/跨租户 404 `题目不存在`；校验同新增 |
| `POST /api/questions/{id}/publish` | 最新草稿发布为 `PUBLISHED`，题目状态置为 `PUBLISHED`，原已发布版本（如有）转 `ARCHIVED` 保留；无草稿 409 `当前没有待发布草稿`；已归档 409 `已归档题目不可发布`；成功 200 + `QuestionDetailVo` |
| `POST /api/questions/{id}/archive` | 仅 `PUBLISHED` 题目可归档：题目与当前已发布版本转 `ARCHIVED`，未发布草稿版本及其选项/答案/知识点关联逻辑删除；归档后只读保留；非已发布 409 `只有已发布题目可以归档`；已归档 409 `已归档题目不可归档`；成功 200 + `QuestionDetailVo` |
| `GET /api/questions/{id}/versions` | 返回 `List<QuestionVersionSummaryVo>`（版本号倒序，不含答案与解析）；不存在/跨租户 404 `题目不存在` |
| `GET /api/questions/{id}/versions/{versionNo}` | 返回指定版本完整 `QuestionDetailVo`；题目不存在 404 `题目不存在`，版本不存在/已删除 404 `题目版本不存在` |
| `DELETE /api/questions/{id}` | 逻辑删除题目及其全部版本、选项、答案与知识点关联，成功无 `data`；删除前逐一调用 `QuestionReferenceGuard`，命中返回 409 `题目已被<名称>引用，无法删除`（作业模块接入后为 `题目已被作业引用，无法删除`）；不存在/跨租户 404 `题目不存在` |

> 版本与状态说明：题目状态与版本状态各自独立流转；同一题目最多一个已发布版本（数据库部分唯一索引兜底）；发布后的版本不可原地修改。当前版本历史含草稿、已发布与已归档版本（不含归档时被逻辑删除的草稿）。

---

### 4.8 学生端题库只读接口（P0-3，全部需要 Bearer 令牌，仅 `STUDENT`）

安全边界：学生端接口只读已发布题目，**不提供作答/判分接口**；响应不含 `answerData`、`referenceAnswer`、`explanation`、`scoringRubric`、`correctOptionKeys`、`isCorrect`、`answer` 等任何答案或正确性字段。实现上 `StudentQuestionService` 不注入 `QuestionAnswerMapper`，仅返回当前租户中题目状态与版本状态均为 `PUBLISHED` 的当前发布版本；草稿、归档、已删除或跨租户题目统一 404 `题目不存在`。

#### 公共响应字段（`StudentQuestionVo`）

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `id` | number | 题目 ID |
| `questionCode` | string | 题目编码 |
| `questionType` | string | 题型枚举 |
| `stem` | string | 当前发布版本题干 |
| `difficulty` | number | 难度 1-5 |
| `gradeMin` / `gradeMax` | number | 适用年级 |
| `subjectId` / `subjectName` | number / string | 所属科目 |
| `knowledgePoints` | object[] | `[{id, pointCode, pointName}]` |
| `options` | object[] | `[{optionKey, optionContent, sortOrder}]`，不含正确性标记；非选择题为空数组 |
| `versionNo` | number | 当前生效的已发布版本号 |

#### 4.8.1 分页查询已发布题目

`GET /api/student/questions?page=1&size=10&keyword=&subjectId=&questionType=&difficulty=&grade=&knowledgePointId=`

- 分页与筛选规则同教师端（**没有 `status` 参数**）：`keyword` 匹配题目编码或当前已发布版本题干；`questionType`/`difficulty`/`grade` 非法值返回 400（文案同 4.7.4）；`subjectId`、`knowledgePointId` 按已发布版本过滤。
- 仅返回已发布题目当前发布版本；默认按 `updated_at` 倒序、`id` 倒序。响应 `ApiResponse<PageResponse<StudentQuestionVo>>`。

#### 4.8.2 查询已发布题目详情

`GET /api/student/questions/{id}`

- 仅当题目为 `PUBLISHED` 且存在当前 `PUBLISHED` 版本时返回 `StudentQuestionVo`；否则 404 `题目不存在`。

---

### 4.9 作业接口（P0-4，已实现）

教师与租户管理员使用 `/api/homeworks`，学生使用 `/api/student/homeworks`。所有路径需要 Bearer 令牌。

| 方法与路径 | 参数 / 行为 |
| --- | --- |
| `GET /api/homeworks` | `page`, `size`, `keyword`, `subjectId`, `status` |
| `GET /api/homeworks/question-options` | `subjectId`, `keyword`，查询已发布题目摘要 |
| `POST /api/homeworks` | `subjectId`, `homeworkCode`, `title`, `description`, `dueAt`, `questions`（逐题 `questionId`, `score`） |
| `GET /api/homeworks/{id}` | 作业详情，含绑定版本题目和参考答案 |
| `PUT /api/homeworks/{id}` | 更新草稿的 `title`, `description`, `dueAt`, `questions` |
| `POST /api/homeworks/{id}/publish` | 发布并向在读学生分配作业 |
| `POST /api/homeworks/{id}/close` | 关闭作业，待批改提交仍可批改 |
| `DELETE /api/homeworks/{id}` | 删除草稿 |
| `GET /api/homeworks/{id}/submissions` | `page`, `size`, `status`, `studentKeyword` |
| `GET /api/homeworks/{id}/submissions/{submissionId}` | 逐题作答与参考答案 |
| `POST /api/homeworks/{id}/submissions/{submissionId}/grade` | `teacherComment`, `answers`（逐题 `questionId`, `score`, `comment`），必须覆盖全部题目，重复批改 409 |
| `GET /api/student/homeworks` | `page`, `size`, `status`，本人作业 |
| `GET /api/student/homeworks/{id}` | 本人作业、作答、批改反馈 |
| `POST /api/student/homeworks/{id}/submit` | `answers`（逐题 `questionId`, `answerContent`），遗漏按未作答保存，重复提交 409 |

教师批改按作业分值逐题给分，学生作业响应仅包含题干、选项、本人作答与教师评分反馈。P0-5 将失分题归档接入批改事务。

### 4.10 错题本接口（P0-5，已实现待集成验收）

学生使用 `/api/student/wrong-questions`，教师与租户管理员使用 `/api/wrong-questions`。两者使用 `ApiResponse` 与 `PageResponse`，页码最小 1、分页大小 1–100，默认 10。

| 相对方法与路径 | 参数 / 返回 | 角色 |
| --- | --- | --- |
| `GET /` | `page`, `size`, `subjectId`, `knowledgePointId`, `masteryStatus`, `keyword`（最多 200 字符）；教师另支持 `studentId`；返回分页列表 | 学生本人、教师与租户管理员 |
| `GET /{id}` | 错题详情 | 同上 |
| `GET /{id}/reviews` | `page`, `size`，返回分页复习记录 | 同上 |
| `PATCH /{id}/mastery` | `{"masteryStatus":"MASTERED"}`，成功返回空数据 | 学生本人 |
| `POST /{id}/reviews` | `requestId`（UUID）、`note`（非空，最多 2000 字符）、`errorReason`（可空，最多 500 字符）、`masteryStatus`；返回复习记录 | 学生本人 |

列表项包括 `id`, `studentId`, `studentName`, `subjectId`, `subjectName`, `homeworkId`, `homeworkTitle`, `questionId`, `questionVersionId`, `questionType`, `stem`, `knowledgePoints`, `score`, `fullScore`, `masteryStatus`, `gradedAt`。详情增加 `options`, `answerContent`, `comment`。选项与知识点 DTO 复用题库脱敏模型，知识点按原题目版本筛选，展示归档时的名称与编码，列表按 `gradedAt`、`id` 倒序。教师可通过既有授权的题库或作业详情查看参考答案。

复习记录包括 `id`, `note`, `errorReason`, `masteryStatus`, `reviewedAt`，按复习时间、ID 倒序。自评取值 `UNMASTERED` 或 `MASTERED`，单独更新自评不会创建复习记录。相同错题、UUID 和完全相同内容重复提交返回原记录且不再次更改自评。同键不同内容返回 409。复习时间由服务端生成。

学生 ID 由登录账号绑定档案解析，跨学生或跨租户记录返回 404，账号未绑定学生档案返回 403。教师端仅可读取本租户学生错题与历史。教师或租户管理员访问学生端路径以及学生访问教师端错题路径、`/api/students/**` 均返回 403。非法自评状态、超长字段及不合法 UUID 返回 400。

## 5. 调用示例

```bash
BASE=http://127.0.0.1:8080

# 1) 登录并提取 token
TOKEN=$(curl -s -X POST "$BASE/api/auth/login" \
  -H 'Content-Type: application/json' \
  -d '{"tenantCode":"demo","username":"admin","password":"Admin@123456"}' \
  | python3 -c "import sys,json; print(json.load(sys.stdin)['data']['token'])")

# 2) 当前用户
curl -s -H "Authorization: Bearer $TOKEN" "$BASE/api/auth/me"

# 3) 分页查询 + 关键字
curl -s -G -H "Authorization: Bearer $TOKEN" "$BASE/api/students" \
  --data-urlencode "page=1" --data-urlencode "size=10" --data-urlencode "keyword=林"

# 4) 新增
curl -s -X POST "$BASE/api/students" \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"studentNo":"S20260002","name":"测试学生","grade":"初一"}'

# 5) 更新（全量字段）
curl -s -X PUT "$BASE/api/students/2" \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"studentNo":"S20260002","name":"测试学生（已更新）","grade":"初二","status":1,"remark":null}'

# 6) 删除（逻辑删除）
curl -s -X DELETE -H "Authorization: Bearer $TOKEN" "$BASE/api/students/2"

# 7) 新增科目（P0-2）
curl -s -X POST "$BASE/api/subjects" \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"subjectCode":"MATH","subjectName":"数学","educationStage":"JUNIOR","gradeMin":7,"gradeMax":9}'

# 8) 新增根知识点与子知识点（P0-2，subjectId / parentId 替换为实际返回的 ID）
curl -s -X POST "$BASE/api/knowledge-points" \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"subjectId":1,"pointCode":"MATH-ALG","pointName":"数与代数","gradeMin":7,"gradeMax":9}'
curl -s -X POST "$BASE/api/knowledge-points" \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"subjectId":1,"parentId":1,"pointCode":"MATH-ALG-01","pointName":"有理数","gradeMin":7,"gradeMax":8}'

# 9) 查询知识点树与移动（P0-2）
curl -s -G -H "Authorization: Bearer $TOKEN" "$BASE/api/knowledge-points/tree" \
  --data-urlencode "subjectId=1" --data-urlencode "grade=7" --data-urlencode "keyword=有理数"
curl -s -X PATCH "$BASE/api/knowledge-points/2/move" \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"parentId":null}'

# 10) 新增单选题草稿（P0-3，subjectId / knowledgePointIds 替换为实际 ID）
curl -s -X POST "$BASE/api/questions" \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{
    "subjectId": 1,
    "questionCode": "MATH-7-0001",
    "questionType": "SINGLE_CHOICE",
    "stem": "下列各数中，属于有理数的是（ ）",
    "difficulty": 2,
    "gradeMin": 7,
    "gradeMax": 7,
    "knowledgePointIds": [1],
    "options": [
      {"optionKey":"A","optionContent":"√2","sortOrder":10},
      {"optionKey":"B","optionContent":"π","sortOrder":20},
      {"optionKey":"C","optionContent":"1/2","sortOrder":30},
      {"optionKey":"D","optionContent":"√3","sortOrder":40}
    ],
    "answer": {
      "answerData": {"correctOptionKeys": ["C"]},
      "explanation": "1/2 是分数，属于有理数。"
    }
  }'

# 11) 教师端查询/发布/版本历史（P0-3，题目 ID 替换为实际值）
curl -s -G -H "Authorization: Bearer $TOKEN" "$BASE/api/questions" \
  --data-urlencode "page=1" --data-urlencode "size=10" --data-urlencode "status=DRAFT"
curl -s -X POST -H "Authorization: Bearer $TOKEN" "$BASE/api/questions/1/publish"
curl -s -H "Authorization: Bearer $TOKEN" "$BASE/api/questions/1/versions"

# 12) 学生端只读已发布题目（使用 STUDENT 角色账号登录获得的令牌）
curl -s -G -H "Authorization: Bearer $STUDENT_TOKEN" "$BASE/api/student/questions" \
  --data-urlencode "page=1" --data-urlencode "size=10"
curl -s -H "Authorization: Bearer $STUDENT_TOKEN" "$BASE/api/student/questions/1"
```

## 6. 新增接口规范（后续阶段遵循）

1. 路径统一以 `/api` 开头，按资源复数命名（如 `/api/subjects`、`/api/knowledge-points`）。
2. Controller 返回 `ApiResponse<T>`（分页返回 `ApiResponse<PageResponse<T>>`）；成功统一 `ApiResponse.success(...)`。
3. 业务失败抛出 `BusinessException(ResultCode, message)`；参数校验使用 Jakarta Validation 注解并给出中文提示。
4. 写接口使用 `@Valid @RequestBody`；分页参数在 Service 内钳制到合法范围（`page < 1` 修正为 `1`，`size` 限制在 `1~100`），并在响应的 `page` / `size` 中返回修正后的值。
5. 受保护接口在 Controller 类或方法上标注 `@SecurityRequirement(name = "bearerAuth")`，并补充 `@Operation` / `@Tag` / `@Schema` 文档。
6. 多租户表一律通过租户拦截器自动隔离，禁止手写无 `tenant_id` 条件的原生 SQL；确需绕过时使用 `@InterceptorIgnore(tenantLine="true")` 并在 SQL 中显式限定 `tenant_id`。
7. 时间字段使用 `OffsetDateTime`（UTC），日期使用 `LocalDate`；响应 DTO 使用不暴露密码哈希与内部审计字段的 Vo / record。
8. 角色隔离使用 `@PreAuthorize`（如教师端 `hasAnyRole('TENANT_ADMIN', 'TEACHER')`、学生端 `hasRole('STUDENT')`），与 JWT 的 `ROLE_{roleCode}` 映射配合；不满足角色的已登录请求返回 403。
9. 含答案、解析或评分标准的资源必须与公开/学生端读取路径隔离：使用独立服务与脱敏 DTO，敏感 Mapper 不得注入学生端服务；参数校验错误消息继续沿用 `字段: 消息` 并以 `；` 聚合，成功恒为 HTTP 200 + `code=200`。
