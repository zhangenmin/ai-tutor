# 数据库设计（第一阶段底座 + 第二阶段 P0-1 至 P0-5）

> **第二阶段 P0-3 新增 1 个 Flyway 迁移**：`V5__question_bank.sql` 创建题库五表 `question`、`question_version`、`question_option`、`question_answer`、`question_knowledge_point`，并为 `knowledge_point` 增加 `UNIQUE (id, subject_id, tenant_id)` 复合唯一键。P0-2 的 `V3__subject.sql`、`V4__knowledge_point.sql` 与 V1、V2 均未修改；本地实测从 V4 顺序迁移至 V5 成功，`flyway_schema_history` 共 5 条记录全部 `success=t`。P0-1 未修改数据库结构（仅接口返回既有 `sys_tenant.tenant_name` 作为展示字段）。

- 数据库：PostgreSQL 16（容器 `postgres:16-alpine`，实测 PostgreSQL 16.16）
- 库名 / 用户：`ai_tutor` / `ai_tutor`（来自 `.env`）
- 迁移工具：Flyway 11.7.2，脚本目录 `sql/migration/`
- V1–V5 共 10 张业务表：`sys_tenant`、`sys_user`、`student`（V1/V2），`subject`（V3）、`knowledge_point`（V4），题库五表 `question`、`question_version`、`question_option`、`question_answer`、`question_knowledge_point`（V5）；V6 增加作业四表，V7 增加错题与复习两表。当前迁移脚本定义共 16 张业务表，V7 集成验收待完成
- **前置依赖关系**：`knowledge_point.parent_id` 仅表达树形层级，**不是**前置依赖；前置依赖表 `knowledge_point_prerequisite` 本次未实现，作为后续独立迁移预留（见第 7 节）

## 1. 设计约定

1. **主键**：统一 `BIGSERIAL`（Java 侧 `IdType.AUTO`）。
2. **多租户**：除平台级表 `sys_tenant` 外，所有表含 `tenant_id BIGINT NOT NULL` 并外键关联 `sys_tenant(id)`；`sys_tenant.id` 即租户 ID。
3. **时间**：统一 `TIMESTAMPTZ`，由应用侧写入 UTC（`OffsetDateTime.now(ZoneOffset.UTC)`）；DDL 默认值 `CURRENT_TIMESTAMP` 仅作兜底。
4. **逻辑删除**：`deleted SMALLINT NOT NULL DEFAULT 0`，`0 = 正常，1 = 已删除`；MyBatis-Plus 全局逻辑删除字段为 `deleted`。
5. **状态**：`status SMALLINT NOT NULL DEFAULT 1`；租户/用户/科目/知识点 `1 启用、0 停用`，学生 `1 在读、0 归档`。
6. **唯一约束**：使用**部分唯一索引**（`WHERE deleted = 0`），使软删除后的编码（租户编码、用户名、学号、科目编码、知识点编码、题目编码）可以复用，同时未删除数据保持唯一。题目版本另有 `UNIQUE (tenant_id, question_id, version_no)` 与 `WHERE status = 'PUBLISHED' AND deleted = 0` 的部分唯一索引，保证同一题目最多一个已发布版本。
7. **审计字段**：`created_by`、`updated_by`（用户 ID，可空）、`created_at`、`updated_at`（`NOT NULL`）。新增时由 `AuditMetaObjectHandler` 填充创建人/更新人/时间；更新时强制覆盖 `updated_by`、`updated_at`。
8. **字符集**：数据库默认 UTF-8（`postgres:16-alpine` 默认 `UTF8`），表与列带中文 `COMMENT`。
9. **命名**：表名、列名小写下划线；主键 `id`；外键 `fk_{表}_{引用}`；检查约束 `ck_{表}_{字段}`；唯一索引 `uk_{表}_{语义}`；普通索引 `idx_{表}_{语义}`。
10. **迁移脚本只增不改**：已应用的版本禁止修改；P0-2 已使用 V3、V4，P0-3 已使用 V5，P0-4 使用 V6，P0-5 使用 V7，下一批从 V8 继续。
11. **跨租户关联防护**：`subject` 与 `knowledge_point` 额外声明 `UNIQUE (id, tenant_id)`；知识点通过复合外键 `(subject_id, tenant_id) → subject(id, tenant_id)` 与 `(parent_id, tenant_id) → knowledge_point(id, tenant_id)`，在数据库层禁止把其他租户的科目或父节点关联到当前租户的知识点（P0-2 新增）。P0-3 进一步为 `question` 增加 `UNIQUE (id, tenant_id)`、`UNIQUE (id, subject_id, tenant_id)`，为 `question_version` 增加 `UNIQUE (id, question_id, tenant_id)`，为 `knowledge_point` 增加 `UNIQUE (id, subject_id, tenant_id)`；题目版本/选项/答案/知识点关联通过复合外键同时锁定租户、题目与科目，数据库层杜绝跨租户或跨科目关联。

## 2. 实体关系

```mermaid
erDiagram
    sys_tenant ||--o{ sys_user : "拥有账号"
    sys_tenant ||--o{ student : "拥有学生档案"
    sys_tenant ||--o{ subject : "拥有科目"
    sys_tenant ||--o{ knowledge_point : "拥有知识点"
    subject ||--o{ knowledge_point : "包含知识点"
    knowledge_point ||--o{ knowledge_point : "父子层级（parent_id）"
    sys_tenant ||--o{ question : "拥有题目"
    subject ||--o{ question : "包含题目"
    question ||--o{ question_version : "内容版本（v1..n）"
    question ||--o{ question_option : "选项"
    question ||--o{ question_answer : "答案与解析（隔离）"
    question_version ||--o{ question_option : "版本选项"
    question_version ||--o| question_answer : "版本答案"
    question ||--o{ question_knowledge_point : "题目知识点关联"
    question_version ||--o{ question_knowledge_point : "版本知识点关联"
    knowledge_point ||--o{ question_knowledge_point : "被题目关联"

    sys_tenant {
        BIGSERIAL id PK
        VARCHAR tenant_code UK "租户编码（deleted=0 唯一）"
        VARCHAR tenant_name
        VARCHAR plan_code "FREE/PRO/SCHOOL"
        VARCHAR contact_name
        VARCHAR contact_email
        VARCHAR contact_phone
        SMALLINT status "1 启用 0 停用"
        TIMESTAMPTZ expire_at "NULL 长期有效"
        BIGINT created_by
        BIGINT updated_by
        TIMESTAMPTZ created_at
        TIMESTAMPTZ updated_at
        SMALLINT deleted
    }

    sys_user {
        BIGSERIAL id PK
        BIGINT tenant_id FK
        VARCHAR username "租户内唯一（deleted=0）"
        VARCHAR password_hash "BCrypt"
        VARCHAR nickname
        VARCHAR email
        VARCHAR phone
        VARCHAR avatar_url
        VARCHAR role_code "TENANT_ADMIN 等"
        SMALLINT status
        TIMESTAMPTZ last_login_at
        BIGINT created_by
        BIGINT updated_by
        TIMESTAMPTZ created_at
        TIMESTAMPTZ updated_at
        SMALLINT deleted
    }

    student {
        BIGSERIAL id PK
        BIGINT tenant_id FK
        VARCHAR student_no "租户内唯一（deleted=0）"
        VARCHAR name
        VARCHAR nickname
        SMALLINT gender "0 未知 1 男 2 女"
        DATE birth_date
        VARCHAR grade
        VARCHAR school
        VARCHAR avatar_url
        VARCHAR guardian_name
        VARCHAR guardian_phone
        SMALLINT status "1 在读 0 归档"
        VARCHAR remark
        BIGINT created_by
        BIGINT updated_by
        TIMESTAMPTZ created_at
        TIMESTAMPTZ updated_at
        SMALLINT deleted
    }

    subject {
        BIGSERIAL id PK
        BIGINT tenant_id FK
        VARCHAR subject_code "租户内唯一（deleted=0）"
        VARCHAR subject_name
        VARCHAR education_stage "PRIMARY/JUNIOR/SENIOR"
        SMALLINT grade_min
        SMALLINT grade_max
        VARCHAR description
        SMALLINT status "1 启用 0 停用"
        BIGINT created_by
        BIGINT updated_by
        TIMESTAMPTZ created_at
        TIMESTAMPTZ updated_at
        SMALLINT deleted
    }

    knowledge_point {
        BIGSERIAL id PK
        BIGINT tenant_id FK
        BIGINT subject_id FK "同租户复合外键"
        BIGINT parent_id FK "自引用，NULL 为根节点"
        VARCHAR point_code "租户内唯一（deleted=0）"
        VARCHAR point_name
        VARCHAR description
        SMALLINT grade_min
        SMALLINT grade_max
        SMALLINT difficulty "1-5"
        INTEGER sort_order
        SMALLINT status "1 启用 0 停用"
        BIGINT created_by
        BIGINT updated_by
        TIMESTAMPTZ created_at
        TIMESTAMPTZ updated_at
        SMALLINT deleted
    }

    question {
        BIGSERIAL id PK
        BIGINT tenant_id FK
        BIGINT subject_id FK "同租户复合外键"
        VARCHAR question_code "租户内唯一（deleted=0）"
        VARCHAR question_type "五种题型"
        VARCHAR status "DRAFT/PUBLISHED/ARCHIVED"
        BIGINT created_by
        BIGINT updated_by
        TIMESTAMPTZ created_at
        TIMESTAMPTZ updated_at
        SMALLINT deleted
    }

    question_version {
        BIGSERIAL id PK
        BIGINT tenant_id FK
        BIGINT question_id FK "同租户复合外键"
        INTEGER version_no "题目内递增"
        TEXT stem
        SMALLINT difficulty "1-5"
        SMALLINT grade_min
        SMALLINT grade_max
        VARCHAR status "DRAFT/PUBLISHED/ARCHIVED"
        TIMESTAMPTZ published_at
        BIGINT published_by
        BIGINT created_by
        BIGINT updated_by
        TIMESTAMPTZ created_at
        TIMESTAMPTZ updated_at
        SMALLINT deleted
    }

    question_option {
        BIGSERIAL id PK
        BIGINT tenant_id FK
        BIGINT question_id FK
        BIGINT question_version_id FK
        VARCHAR option_key "A-Z，不含正确性"
        TEXT option_content
        INTEGER sort_order
        BIGINT created_by
        BIGINT updated_by
        TIMESTAMPTZ created_at
        TIMESTAMPTZ updated_at
        SMALLINT deleted
    }

    question_answer {
        BIGSERIAL id PK
        BIGINT tenant_id FK
        BIGINT question_id FK
        BIGINT question_version_id FK
        JSONB answer_data "结构化答案（含正确键）"
        TEXT reference_answer
        TEXT explanation
        TEXT scoring_rubric
        BIGINT created_by
        BIGINT updated_by
        TIMESTAMPTZ created_at
        TIMESTAMPTZ updated_at
        SMALLINT deleted
    }

    question_knowledge_point {
        BIGSERIAL id PK
        BIGINT tenant_id FK
        BIGINT subject_id FK "冗余科目，复合外键校验"
        BIGINT question_id FK
        BIGINT question_version_id FK
        BIGINT knowledge_point_id FK
        BIGINT created_by
        BIGINT updated_by
        TIMESTAMPTZ created_at
        TIMESTAMPTZ updated_at
        SMALLINT deleted
    }
```

## 3. 表结构明细

### 3.1 `sys_tenant` — 租户表

SaaS 多租户的顶层隔离单元；平台级表，**不参与** MyBatis-Plus 租户拦截器改写（拦截器忽略表）。`id` 即业务表中的 `tenant_id`。

| 字段 | 类型 | 约束 / 默认值 | 说明 |
| --- | --- | --- | --- |
| `id` | `BIGSERIAL` | PK | 租户 ID，同时作为所有业务表的 `tenant_id` |
| `tenant_code` | `VARCHAR(64)` | `NOT NULL` | 租户编码，登录时用于定位租户，全局唯一（未删除范围内） |
| `tenant_name` | `VARCHAR(128)` | `NOT NULL` | 租户名称 |
| `plan_code` | `VARCHAR(32)` | `NOT NULL DEFAULT 'FREE'` | 套餐编码：`FREE / PRO / SCHOOL`，为商业化预留 |
| `contact_name` | `VARCHAR(64)` | | 联系人姓名 |
| `contact_email` | `VARCHAR(128)` | | 联系人邮箱 |
| `contact_phone` | `VARCHAR(32)` | | 联系人电话 |
| `status` | `SMALLINT` | `NOT NULL DEFAULT 1`，`CHECK (status IN (0,1))` | 状态：1 启用，0 停用 |
| `expire_at` | `TIMESTAMPTZ` | | 到期时间，`NULL` 表示长期有效；登录时若已过期则拒绝 |
| `created_by` | `BIGINT` | | 创建人用户 ID |
| `updated_by` | `BIGINT` | | 最后更新人用户 ID |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL DEFAULT CURRENT_TIMESTAMP` | 创建时间（UTC） |
| `updated_at` | `TIMESTAMPTZ` | `NOT NULL DEFAULT CURRENT_TIMESTAMP` | 更新时间（UTC） |
| `deleted` | `SMALLINT` | `NOT NULL DEFAULT 0`，`CHECK (deleted IN (0,1))` | 逻辑删除：0 正常，1 已删除 |

**索引**

- `uk_sys_tenant_code`：`UNIQUE (tenant_code) WHERE deleted = 0`

### 3.2 `sys_user` — 用户表

租户下的登录账号，租户内用户名唯一；参与租户拦截器自动隔离（登录查询除外，见第 6 节）。

| 字段 | 类型 | 约束 / 默认值 | 说明 |
| --- | --- | --- | --- |
| `id` | `BIGSERIAL` | PK | 用户 ID |
| `tenant_id` | `BIGINT` | `NOT NULL`，FK → `sys_tenant(id)` | 所属租户 ID（多租户隔离字段） |
| `username` | `VARCHAR(64)` | `NOT NULL` | 登录用户名，租户内唯一 |
| `password_hash` | `VARCHAR(100)` | `NOT NULL` | BCrypt 密码哈希，绝不存储明文 |
| `nickname` | `VARCHAR(64)` | `NOT NULL` | 显示昵称 |
| `email` | `VARCHAR(128)` | | 邮箱 |
| `phone` | `VARCHAR(32)` | | 手机号 |
| `avatar_url` | `VARCHAR(512)` | | 头像地址 |
| `role_code` | `VARCHAR(32)` | `NOT NULL` | 角色编码：`TENANT_ADMIN / TEACHER / PARENT` 等 |
| `status` | `SMALLINT` | `NOT NULL DEFAULT 1`，`CHECK (status IN (0,1))` | 状态：1 启用，0 停用 |
| `last_login_at` | `TIMESTAMPTZ` | | 最近一次登录时间（UTC），登录成功时更新 |
| `created_by` | `BIGINT` | | 创建人用户 ID |
| `updated_by` | `BIGINT` | | 最后更新人用户 ID |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL DEFAULT CURRENT_TIMESTAMP` | 创建时间（UTC） |
| `updated_at` | `TIMESTAMPTZ` | `NOT NULL DEFAULT CURRENT_TIMESTAMP` | 更新时间（UTC） |
| `deleted` | `SMALLINT` | `NOT NULL DEFAULT 0`，`CHECK (deleted IN (0,1))` | 逻辑删除 |

**索引**

- `uk_sys_user_tenant_username`：`UNIQUE (tenant_id, username) WHERE deleted = 0`
- `idx_sys_user_tenant_status`：`(tenant_id, status)`

### 3.3 `student` — 学生表

学生档案基础信息；参与租户拦截器自动隔离。

| 字段 | 类型 | 约束 / 默认值 | 说明 |
| --- | --- | --- | --- |
| `id` | `BIGSERIAL` | PK | 学生 ID |
| `tenant_id` | `BIGINT` | `NOT NULL`，FK → `sys_tenant(id)` | 所属租户 ID（多租户隔离字段） |
| `student_no` | `VARCHAR(32)` | `NOT NULL` | 学号 / 档案编号，租户内唯一 |
| `name` | `VARCHAR(64)` | `NOT NULL` | 学生姓名 |
| `nickname` | `VARCHAR(64)` | | 昵称 |
| `gender` | `SMALLINT` | `NOT NULL DEFAULT 0`，`CHECK (gender IN (0,1,2))` | 性别：0 未知，1 男，2 女 |
| `birth_date` | `DATE` | | 出生日期（接口校验必须早于今天） |
| `grade` | `VARCHAR(32)` | | 年级，如：初一 |
| `school` | `VARCHAR(128)` | | 就读学校 |
| `avatar_url` | `VARCHAR(512)` | | 头像地址 |
| `guardian_name` | `VARCHAR(64)` | | 监护人姓名 |
| `guardian_phone` | `VARCHAR(32)` | | 监护人电话 |
| `status` | `SMALLINT` | `NOT NULL DEFAULT 1`，`CHECK (status IN (0,1))` | 状态：1 在读，0 归档 |
| `remark` | `VARCHAR(500)` | | 备注 |
| `created_by` | `BIGINT` | | 创建人用户 ID |
| `updated_by` | `BIGINT` | | 最后更新人用户 ID |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL DEFAULT CURRENT_TIMESTAMP` | 创建时间（UTC） |
| `updated_at` | `TIMESTAMPTZ` | `NOT NULL DEFAULT CURRENT_TIMESTAMP` | 更新时间（UTC） |
| `deleted` | `SMALLINT` | `NOT NULL DEFAULT 0`，`CHECK (deleted IN (0,1))` | 逻辑删除 |

**索引**

- `uk_student_tenant_no`：`UNIQUE (tenant_id, student_no) WHERE deleted = 0`
- `idx_student_tenant_status`：`(tenant_id, status)`
- `idx_student_tenant_name`：`(tenant_id, name)`

> 说明：`%keyword%` 模糊搜索（姓名/学号/监护人电话）在数据量增大后可评估 `pg_trgm` + GIN 索引；当前阶段数据规模小，未引入扩展。

### 3.4 `subject` — 科目表

租户内的教学科目，按学段与年级范围维护；参与租户拦截器自动隔离（P0-2 新增）。

| 字段 | 类型 | 约束 / 默认值 | 说明 |
| --- | --- | --- | --- |
| `id` | `BIGSERIAL` | PK | 科目 ID |
| `tenant_id` | `BIGINT` | `NOT NULL`，FK → `sys_tenant(id)` | 所属租户 ID |
| `subject_code` | `VARCHAR(64)` | `NOT NULL`，格式 `^[A-Za-z0-9_-]+$` | 科目编码，租户内唯一（未删除记录） |
| `subject_name` | `VARCHAR(128)` | `NOT NULL` | 科目名称 |
| `education_stage` | `VARCHAR(32)` | `NOT NULL`，`CHECK` 仅 `PRIMARY/JUNIOR/SENIOR` | 学段：小学 / 初中 / 高中 |
| `grade_min` | `SMALLINT` | `NOT NULL`，`CHECK (1..12)` 且 `<= grade_max` | 适用最低年级 |
| `grade_max` | `SMALLINT` | `NOT NULL`，`CHECK (1..12)` | 适用最高年级 |
| `description` | `VARCHAR(500)` | | 科目描述 |
| `status` | `SMALLINT` | `NOT NULL DEFAULT 1`，`CHECK (status IN (0,1))` | 状态：1 启用，0 停用 |
| `created_by` / `updated_by` | `BIGINT` | | 创建人 / 最后更新人用户 ID |
| `created_at` / `updated_at` | `TIMESTAMPTZ` | `NOT NULL DEFAULT CURRENT_TIMESTAMP` | 创建 / 更新时间（UTC） |
| `deleted` | `SMALLINT` | `NOT NULL DEFAULT 0`，`CHECK (deleted IN (0,1))` | 逻辑删除 |

**约束与索引**

- `uk_subject_id_tenant`：`UNIQUE (id, tenant_id)`（供知识点复合外键引用）
- `uk_subject_tenant_code`：`UNIQUE (tenant_id, subject_code) WHERE deleted = 0`（逻辑删除后编码可复用）
- `idx_subject_tenant_stage_grade`：`(tenant_id, education_stage, grade_min, grade_max)`
- `idx_subject_tenant_status`：`(tenant_id, status)`
- 服务端校验：学段与年级范围须匹配（小学 1-6、初中 7-9、高中 10-12）；科目下存在未删除知识点时禁止删除并返回 409

### 3.5 `knowledge_point` — 知识点表

按科目与 `parent_id` 组织多级树形结构；参与租户拦截器自动隔离（P0-2 新增）。

| 字段 | 类型 | 约束 / 默认值 | 说明 |
| --- | --- | --- | --- |
| `id` | `BIGSERIAL` | PK | 知识点 ID |
| `tenant_id` | `BIGINT` | `NOT NULL`，FK → `sys_tenant(id)` | 所属租户 ID |
| `subject_id` | `BIGINT` | `NOT NULL`，复合 FK → `subject(id, tenant_id)` | 所属科目 ID，必须与知识点同租户 |
| `parent_id` | `BIGINT` | 可空，复合 FK → `knowledge_point(id, tenant_id)`，`CHECK (parent_id IS NULL OR parent_id <> id)` | 父知识点 ID，`NULL` 表示根节点；仅表示层级，不是前置依赖 |
| `point_code` | `VARCHAR(64)` | `NOT NULL`，格式 `^[A-Za-z0-9_.-]+$` | 知识点编码，租户内唯一（未删除记录） |
| `point_name` | `VARCHAR(128)` | `NOT NULL` | 知识点名称 |
| `description` | `VARCHAR(1000)` | | 知识点描述 |
| `grade_min` | `SMALLINT` | `NOT NULL`，`CHECK (1..12)` 且 `<= grade_max` | 适用最低年级 |
| `grade_max` | `SMALLINT` | `NOT NULL`，`CHECK (1..12)` | 适用最高年级 |
| `difficulty` | `SMALLINT` | `NOT NULL DEFAULT 2`，`CHECK (difficulty BETWEEN 1 AND 5)` | 难度：1 最容易，5 最难 |
| `sort_order` | `INTEGER` | `NOT NULL DEFAULT 0`，`CHECK (sort_order >= 0)` | 同级排序值，越小越靠前 |
| `status` | `SMALLINT` | `NOT NULL DEFAULT 1`，`CHECK (status IN (0,1))` | 状态：1 启用，0 停用 |
| `created_by` / `updated_by` | `BIGINT` | | 创建人 / 最后更新人用户 ID |
| `created_at` / `updated_at` | `TIMESTAMPTZ` | `NOT NULL DEFAULT CURRENT_TIMESTAMP` | 创建 / 更新时间（UTC） |
| `deleted` | `SMALLINT` | `NOT NULL DEFAULT 0`，`CHECK (deleted IN (0,1))` | 逻辑删除 |

**约束与索引**

- `uk_knowledge_point_id_tenant`：`UNIQUE (id, tenant_id)`（供子节点复合外键引用）
- `uk_knowledge_point_id_subject_tenant`：`UNIQUE (id, subject_id, tenant_id)`（P0-3 V5 新增，供 `question_knowledge_point` 复合外键引用，保证题目与知识点同科目、同租户）
- `uk_knowledge_point_tenant_code`：`UNIQUE (tenant_id, point_code) WHERE deleted = 0`
- `fk_knowledge_point_subject_tenant`：`(subject_id, tenant_id) → subject(id, tenant_id)`（数据库层防跨租户关联科目）
- `fk_knowledge_point_parent_tenant`：`(parent_id, tenant_id) → knowledge_point(id, tenant_id)`（数据库层防跨租户父节点）
- `idx_knowledge_point_tenant_subject_parent_sort`：`(tenant_id, subject_id, parent_id, sort_order, id)`（树查询与同级排序）
- `idx_knowledge_point_tenant_parent`：`(tenant_id, parent_id)`
- `idx_knowledge_point_tenant_subject_grade`：`(tenant_id, subject_id, grade_min, grade_max)`
- 服务端校验：知识点年级范围须在所属科目范围内；父节点须存在且同科目；移动时向上回溯祖先链防止自身/子孙成环；存在未删除子节点时禁止删除；通过 `KnowledgePointReferenceGuard` 扩展点阻止删除被题目等业务引用的知识点（409）。P0-3 已注册 `QuestionKnowledgePointReferenceGuard`，被未删除题目版本关联的知识点删除时返回 409 `知识点已被题目引用，无法删除`。

### 3.6 `question` — 题目逻辑主体（P0-3 新增）

题目的逻辑身份与整体状态；题目编码、所属科目、题型创建后不可修改。参与租户拦截器自动隔离。

| 字段 | 类型 | 约束 / 默认值 | 说明 |
| --- | --- | --- | --- |
| `id` | `BIGSERIAL` | PK | 题目 ID |
| `tenant_id` | `BIGINT` | `NOT NULL`，FK → `sys_tenant(id)` | 所属租户 ID |
| `subject_id` | `BIGINT` | `NOT NULL`，复合 FK → `subject(id, tenant_id)` | 所属科目 ID，必须同租户 |
| `question_code` | `VARCHAR(64)` | `NOT NULL`，格式 `^[A-Za-z0-9_.-]+$` | 题目编码，租户内未删除记录唯一，创建后不可修改 |
| `question_type` | `VARCHAR(32)` | `NOT NULL`，`CHECK` 仅五种枚举 | `SINGLE_CHOICE` 单选、`MULTIPLE_CHOICE` 多选、`TRUE_FALSE` 判断、`FILL_BLANK` 填空、`SHORT_ANSWER` 解答 |
| `status` | `VARCHAR(16)` | `NOT NULL DEFAULT 'DRAFT'`，`CHECK` 仅 `DRAFT/PUBLISHED/ARCHIVED` | 题目整体状态 |
| `created_by` / `updated_by` | `BIGINT` | | 创建人 / 最后更新人用户 ID |
| `created_at` / `updated_at` | `TIMESTAMPTZ` | `NOT NULL DEFAULT CURRENT_TIMESTAMP` | 创建 / 更新时间（UTC） |
| `deleted` | `SMALLINT` | `NOT NULL DEFAULT 0`，`CHECK (deleted IN (0,1))` | 逻辑删除 |

**约束与索引**

- `fk_question_subject_tenant`：`(subject_id, tenant_id) → subject(id, tenant_id)`（防跨租户关联科目）
- `uk_question_id_tenant`：`UNIQUE (id, tenant_id)`（供版本/选项/答案/关联表复合外键引用）
- `uk_question_id_subject_tenant`：`UNIQUE (id, subject_id, tenant_id)`（供 `question_knowledge_point` 引用，锁定题目所属科目）
- `uk_question_tenant_code`：`UNIQUE (tenant_id, question_code) WHERE deleted = 0`（逻辑删除后编码可复用）
- `idx_question_tenant_subject_type_status`：`(tenant_id, subject_id, question_type, status)`
- `idx_question_tenant_status`：`(tenant_id, status)`

### 3.7 `question_version` — 题目内容版本（P0-3 新增）

承载题干、难度、适用年级与版本生命周期；已发布版本不可原地修改。

| 字段 | 类型 | 约束 / 默认值 | 说明 |
| --- | --- | --- | --- |
| `id` | `BIGSERIAL` | PK | 版本 ID |
| `tenant_id` | `BIGINT` | `NOT NULL`，FK → `sys_tenant(id)` | 所属租户 ID |
| `question_id` | `BIGINT` | `NOT NULL`，复合 FK → `question(id, tenant_id)` | 所属题目 |
| `version_no` | `INTEGER` | `NOT NULL`，`CHECK (version_no >= 1)` | 题目内递增版本号，从 1 开始 |
| `stem` | `TEXT` | `NOT NULL` | 题干 |
| `difficulty` | `SMALLINT` | `NOT NULL DEFAULT 2`，`CHECK (1..5)` | 难度，1 最容易、5 最难 |
| `grade_min` / `grade_max` | `SMALLINT` | `NOT NULL`，`CHECK` 均 1-12 且 `grade_min <= grade_max` | 适用年级范围，须在所属科目年级范围内（服务端校验） |
| `status` | `VARCHAR(16)` | `NOT NULL DEFAULT 'DRAFT'`，`CHECK` 仅 `DRAFT/PUBLISHED/ARCHIVED` | 版本状态 |
| `published_at` / `published_by` | `TIMESTAMPTZ` / `BIGINT` | | 发布时间（UTC）与发布人用户 ID |
| `created_by` / `updated_by` | `BIGINT` | | 创建人 / 最后更新人用户 ID |
| `created_at` / `updated_at` | `TIMESTAMPTZ` | `NOT NULL DEFAULT CURRENT_TIMESTAMP` | 创建 / 更新时间（UTC） |
| `deleted` | `SMALLINT` | `NOT NULL DEFAULT 0`，`CHECK (deleted IN (0,1))` | 逻辑删除（归档时未发布草稿及子表被逻辑删除） |

**约束与索引**

- `uk_question_version_no`：`UNIQUE (tenant_id, question_id, version_no)`
- `uk_question_version_one_published`：`UNIQUE (tenant_id, question_id) WHERE status = 'PUBLISHED' AND deleted = 0`（同一题目最多一个已发布版本）
- `uk_question_version_id_question_tenant`：`UNIQUE (id, question_id, tenant_id)`（供选项/答案/知识点关联复合外键引用）
- `idx_question_version_tenant_question`：`(tenant_id, question_id, version_no DESC)`
- `idx_question_version_tenant_status`：`(tenant_id, status)`

> 数据库层未对“同一题目最多一个草稿版本”加部分唯一索引，由服务端逻辑保证：最新版本为草稿时原地更新，否则新增 `v(n+1) DRAFT`。服务端同时保证已发布版本内容不会被更新。

### 3.8 `question_option` — 选择题选项（P0-3 新增）

仅单选/多选版本保存选项；**不保存 `is_correct` 等正确性标记**，正确选项键保存在 `question_answer.answer_data.correctOptionKeys`。

| 字段 | 类型 | 约束 / 默认值 | 说明 |
| --- | --- | --- | --- |
| `id` | `BIGSERIAL` | PK | 选项 ID |
| `tenant_id` | `BIGINT` | `NOT NULL`，FK → `sys_tenant(id)` | 所属租户 ID |
| `question_id` | `BIGINT` | `NOT NULL`，复合 FK → `question(id, tenant_id)` | 所属题目 |
| `question_version_id` | `BIGINT` | `NOT NULL`，复合 FK → `question_version(id, question_id, tenant_id)` | 所属版本 |
| `option_key` | `VARCHAR(8)` | `NOT NULL`，`CHECK` `^[A-Z]$`（业务约束 2-8 个选项，服务层校验） | 选项 key（A-Z，通常 A-H） |
| `option_content` | `TEXT` | `NOT NULL` | 选项内容（服务端限制 ≤ 5000 字符） |
| `sort_order` | `INTEGER` | `NOT NULL DEFAULT 0`，`CHECK (sort_order >= 0)` | 展示顺序，越小越靠前 |
| `created_by` / `updated_by` | `BIGINT` | | 创建人 / 最后更新人用户 ID |
| `created_at` / `updated_at` | `TIMESTAMPTZ` | `NOT NULL DEFAULT CURRENT_TIMESTAMP` | 创建 / 更新时间（UTC） |
| `deleted` | `SMALLINT` | `NOT NULL DEFAULT 0`，`CHECK (deleted IN (0,1))` | 逻辑删除 |

**约束与索引**

- `uk_question_option_version_key`：`UNIQUE (tenant_id, question_version_id, option_key) WHERE deleted = 0`
- `idx_question_option_version_sort`：`(tenant_id, question_version_id, sort_order, id)`
- 草稿版本编辑选项时采用逻辑删除后重建，保留历史行；已发布版本选项不可修改。

### 3.9 `question_answer` — 答案与解析（P0-3 新增，学生端隔离）

每个版本最多一条未删除答案记录；与选项/题目主体隔离存储，学生端服务不注入 `QuestionAnswerMapper`，响应 DTO 不含任何答案字段。

| 字段 | 类型 | 约束 / 默认值 | 说明 |
| --- | --- | --- | --- |
| `id` | `BIGSERIAL` | PK | 答案 ID |
| `tenant_id` | `BIGINT` | `NOT NULL`，FK → `sys_tenant(id)` | 所属租户 ID |
| `question_id` | `BIGINT` | `NOT NULL`，复合 FK → `question(id, tenant_id)` | 所属题目 |
| `question_version_id` | `BIGINT` | `NOT NULL`，复合 FK → `question_version(id, question_id, tenant_id)` | 所属版本 |
| `answer_data` | `JSONB` | `NOT NULL`，`CHECK (jsonb_typeof(answer_data) = 'object')` | 结构化答案（按题型约定字段，见下） |
| `reference_answer` | `TEXT` | | 参考答案（人类可读）；解答题必填，客观题留空时由服务端生成 |
| `explanation` | `TEXT` | | 解析 |
| `scoring_rubric` | `TEXT` | | 主观题评分标准/得分细则 |
| `created_by` / `updated_by` | `BIGINT` | | 创建人 / 最后更新人用户 ID |
| `created_at` / `updated_at` | `TIMESTAMPTZ` | `NOT NULL DEFAULT CURRENT_TIMESTAMP` | 创建 / 更新时间（UTC） |
| `deleted` | `SMALLINT` | `NOT NULL DEFAULT 0`，`CHECK (deleted IN (0,1))` | 逻辑删除 |

**`answer_data` 按题型约定**

| 题型 | 结构化字段 | 说明 |
| --- | --- | --- |
| `SINGLE_CHOICE` | `{"correctOptionKeys":["C"]}` | 有且仅有 1 个正确选项；`referenceAnswer` 留空时服务端生成 `C` |
| `MULTIPLE_CHOICE` | `{"correctOptionKeys":["A","C"]}` | 至少 2 个且不重复、必须存在于选项中；`referenceAnswer` 留空时生成 `A、C` |
| `TRUE_FALSE` | `{"value":true}` | 必须为布尔值；`referenceAnswer` 留空时生成 `正确` / `错误` |
| `FILL_BLANK` | `{"blanks":[["答案1","同义答案1"],["答案2"]]}` | 至少 1 个空，每个空至少 1 个非空可接受答案；`referenceAnswer` 留空时生成 `答案1 / 同义答案1；答案2` |
| `SHORT_ANSWER` | `{"scoringPoints":["要点1","要点2"]}`（可选） | `referenceAnswer` 必填；`scoringPoints` 可省略或为字符串列表 |

**约束与索引**

- `uk_question_answer_version`：`UNIQUE (tenant_id, question_version_id) WHERE deleted = 0`
- `idx_question_answer_tenant_question`：`(tenant_id, question_id)`

### 3.10 `question_knowledge_point` — 题目版本与知识点关联（P0-3 新增）

题目与知识点按**版本**建立多对多关联；冗余 `subject_id` 用于数据库层锁定题目与知识点必须同科目。

| 字段 | 类型 | 约束 / 默认值 | 说明 |
| --- | --- | --- | --- |
| `id` | `BIGSERIAL` | PK | 关联 ID |
| `tenant_id` | `BIGINT` | `NOT NULL`，FK → `sys_tenant(id)` | 所属租户 ID |
| `subject_id` | `BIGINT` | `NOT NULL` | 冗余科目 ID（与题目、知识点同科目） |
| `question_id` | `BIGINT` | `NOT NULL`，复合 FK → `question(id, subject_id, tenant_id)` | 所属题目（同时锁定同科目、同租户） |
| `question_version_id` | `BIGINT` | `NOT NULL`，复合 FK → `question_version(id, question_id, tenant_id)` | 所属版本 |
| `knowledge_point_id` | `BIGINT` | `NOT NULL`，复合 FK → `knowledge_point(id, subject_id, tenant_id)` | 关联知识点（同时锁定同科目、同租户） |
| `created_by` / `updated_by` | `BIGINT` | | 创建人 / 最后更新人用户 ID |
| `created_at` / `updated_at` | `TIMESTAMPTZ` | `NOT NULL DEFAULT CURRENT_TIMESTAMP` | 创建 / 更新时间（UTC） |
| `deleted` | `SMALLINT` | `NOT NULL DEFAULT 0`，`CHECK (deleted IN (0,1))` | 逻辑删除 |

**约束与索引**

- `uk_question_kp_version_point`：`UNIQUE (tenant_id, question_version_id, knowledge_point_id) WHERE deleted = 0`
- `idx_question_kp_tenant_point`：`(tenant_id, knowledge_point_id)`（知识点引用保护与按知识点筛选）
- `idx_question_kp_tenant_question`：`(tenant_id, question_id)`
- 草稿版本编辑知识点时逻辑删除旧关联后重建；历史版本的知识点关联保留以便版本回溯。

### 3.11 题目状态与版本流转（P0-3 业务约束）

题目状态与版本状态共用 `DRAFT / PUBLISHED / ARCHIVED`，但各自独立流转，由 `QuestionService` 在事务中保证：

| 操作 | 前置条件 | 题目状态变化 | 版本状态变化 |
| --- | --- | --- | --- |
| 新建题目 | 编码唯一、科目/知识点/年级/答案校验通过 | 创建为 `DRAFT` | 创建 `v1 DRAFT`，写入选项、答案、知识点关联 |
| 编辑题目 | 题目非 `ARCHIVED` | 保持（草稿/已发布） | 最新版本为 `DRAFT` 时原地更新；否则新增 `v(n+1) DRAFT`，原已发布版本保持 `PUBLISHED` 不变 |
| 发布 | 题目非 `ARCHIVED` 且最新版本为 `DRAFT` | 置为 `PUBLISHED` | 旧已发布版本（若有）转 `ARCHIVED` 保留；最新草稿转 `PUBLISHED` 并记录 `published_at/published_by` |
| 归档 | 题目为 `PUBLISHED` | 置为 `ARCHIVED` | 当前已发布版本转 `ARCHIVED`；未发布草稿版本及其选项/答案/知识点关联逻辑删除 |
| 删除 | 非跨租户、无 `QuestionReferenceGuard` 命中 | `deleted=1` | 该题全部版本、选项、答案、知识点关联逻辑删除 |

- 归档后题目只读保留：不可编辑（409 `已归档题目不可编辑`）、不可发布（409 `已归档题目不可发布`）、不可再次归档（409 `已归档题目不可归档`）；仅可查看详情/版本历史或删除。
- 重复发布（无草稿，409 `当前没有待发布草稿`）、归档草稿题目（409 `只有已发布题目可以归档`）。
- 题目列表按 `updated_at DESC, id DESC` 排序；难度/年级/知识点筛选按“存在匹配版本”定位题目，列表展示最新未删除版本的内容。
- 学生端仅可见 `question.status='PUBLISHED'` 且当前发布版本关联的题目；草稿、归档、已删除或跨租户统一 404。

### 3.12 作业与错题本（V6/V7）

#### 3.12.1 作业（P0-4）

| 表 | 关键数据与约束 |
| --- | --- |
| `homework` | 租户内编码、科目、标题、说明、截止时间，总分、状态 `DRAFT`/`PUBLISHED`/`CLOSED` |
| `homework_question` | 作业绑定题目及版本、分值、排序；作业与题目唯一 |
| `homework_submission` | 作业、学生、状态 `PENDING_SUBMIT`/`PENDING_GRADE`/`GRADED`、提交/批改时间、得分、教师总评；每个学生每份作业一次提交 |
| `homework_submission_answer` | 提交、作业、题目、绑定版本、原作答、教师评分、逐题批注；每次提交每道题唯一 |

V6 增加学生与同租户账号绑定的复合外键、未删除学生账号绑定部分唯一索引。作业题目及作答的复合外键保护租户、科目、题目与作业关系。

#### 3.12.2 `wrong_question`（P0-5）

| 字段 | 类型 / 约束 | 含义 |
| --- | --- | --- |
| `id`, `tenant_id` | BIGSERIAL / BIGINT | 主键、租户 |
| `student_id`, `student_name` | BIGINT / VARCHAR(64) | 学生关联与姓名快照 |
| `subject_id`, `subject_name` | BIGINT / VARCHAR(128) | 科目关联与名称快照 |
| `homework_id`, `homework_title` | BIGINT / VARCHAR(200) | 作业关联与标题快照 |
| `submission_id`, `submission_answer_id` | BIGINT | 原提交及作答 |
| `question_id`, `question_version_id`, `question_type` | BIGINT / BIGINT / VARCHAR(32) | 题目与原绑定版本、题型 |
| `stem`, `answer_content`, `comment` | TEXT | 原题干、原作答及可选教师批注 |
| `knowledge_points` | TEXT NOT NULL | 按原版本归档的知识点 ID、名称、编码 JSON 数组快照 |
| `score`, `full_score` | INTEGER | `1 <= full_score <= 100` 且 `0 <= score < full_score` |
| `mastery_status`, `graded_at` | VARCHAR(16) / TIMESTAMPTZ | 学生自评 `UNMASTERED`（默认）/`MASTERED`，原批改时间 |
| 审计字段、`deleted` | 通用约定 | 逻辑删除及审计 |

`UNIQUE (tenant_id, submission_id, question_id)` 保证同一次提交同题仅归档一次。复合外键同时校验来源作业、科目、学生、提交、作答、题目及绑定版本。题目选项按原版本读取；知识点展示归档时名称、编码快照，筛选使用原版本关联，历史回填取 V7 升级时可获得的信息。索引覆盖租户学生批改时间、租户批改时间、科目与掌握状态、版本。

#### 3.12.3 `wrong_question_review`（P0-5）

| 字段 | 类型 / 约束 | 含义 |
| --- | --- | --- |
| `id`, `tenant_id` | BIGSERIAL / BIGINT | 主键、租户 |
| `wrong_question_id`, `student_id` | BIGINT | 同租户、同学生错题复合外键 |
| `request_id` | VARCHAR(36) | UUID，租户错题内唯一 |
| `note` | VARCHAR(2000) NOT NULL | 非空订正或复习笔记 |
| `error_reason` | VARCHAR(500) | 可选错因 |
| `mastery_status` | VARCHAR(16) | 复习后的自评状态 |
| `reviewed_at` | TIMESTAMPTZ | 服务端复习时间 |
| 审计字段、`deleted` | 通用约定 | 逻辑删除及审计 |

复习历史按复习时间、ID 倒序索引。复习与错题自评在同一事务提交。相同 `request_id` 与有效载荷的重试返回原记录；同键不同内容返回 409，旧请求重试不会重新更新时间或自评。

#### 3.12.4 历史回填与实时归档

V7 `archive_wrong_questions(tenant_id, submission_id)` 与实时批改共用。仅归档有效且已批改的失分作答，保留原批改时间及原始来源，已关闭作业和被新版替代的题目版本仍可作为历史来源。实时批改在提交事务内校验归档数与失分题数一致，归档失败使整个评分事务回滚。V1–V6 保持原脚本内容。

## 4. 迁移脚本

| 版本 | 文件 | 内容 |
| --- | --- | --- |
| V1 | `sql/migration/V1__init_schema.sql` | 创建 `sys_tenant`、`sys_user`、`student` 三表、约束、索引与中文注释（P0-2 未修改） |
| V2 | `sql/migration/V2__init_seed_data.sql` | 插入演示租户 `demo`、管理员 `admin`、示例学生 `S20260001`（P0-2 未修改） |
| V3 | `sql/migration/V3__subject.sql` | 创建 `subject` 表、学段/年级/状态检查约束、租户内编码部分唯一索引、`(id, tenant_id)` 唯一约束与查询索引 |
| V4 | `sql/migration/V4__knowledge_point.sql` | 创建 `knowledge_point` 表、树形自引用复合外键、租户内编码部分唯一索引、难度/排序/年级检查约束与树查询索引 |
| V5 | `sql/migration/V5__question_bank.sql` | 为 `knowledge_point` 增加 `UNIQUE (id, subject_id, tenant_id)`；创建题库五表 `question`、`question_version`、`question_option`、`question_answer`、`question_knowledge_point`，含题型/状态/难度/年级/JSONB 检查约束、部分唯一索引（编码、单发布版本、版本内选项 key 与答案唯一、版本知识点唯一）与同租户/同科目复合外键 |
| V6 | `sql/migration/V6__homework.sql` | 作业、题目关联、学生提交、逐题作答及学生账号绑定约束 |
| V7 | `sql/migration/V7__wrong_book.sql` | 错题与复习记录、来源复合约束、历史回填与实时归档函数 |

执行方式：`ai-tutor-web` 在 `process-resources` 阶段将 `sql/migration` 复制到 `target/classes/db/migration`，Spring Boot 启动时 Flyway 以 `classpath:db/migration` 为位置自动迁移；`validate-on-migrate=true` 校验脚本校验和。

本地实测结果（P0-3 重启后端后）：

```text
flyway_schema_history
 installed_rank | version | description    | script                  | success
----------------+---------+----------------+-------------------------+---------
              1 | 1       | init schema    | V1__init_schema.sql     | t
              2 | 2       | init seed data | V2__init_seed_data.sql  | t
              3 | 3       | subject        | V3__subject.sql         | t
              4 | 4       | knowledge point| V4__knowledge_point.sql | t
              5 | 5       | question bank  | V5__question_bank.sql   | t

public 下的表：flyway_schema_history、student、subject、sys_tenant、sys_user、knowledge_point、
question、question_version、question_option、question_answer、question_knowledge_point
迁移日志：Migrating schema "public" to version "5 - question bank"，
Successfully applied 1 migration to schema "public", now at version v5
```

## 5. 种子数据

| 表 | 数据 |
| --- | --- |
| `sys_tenant` | `tenant_code=demo`、`tenant_name=AI 私教演示租户`、`plan_code=FREE`、联系人 林老师 / admin@aitutor.local、`status=1` |
| `sys_user` | `username=admin`、`nickname=林老师`、`role_code=TENANT_ADMIN`、`password_hash` 为 `Admin@123456` 的 BCrypt 哈希（`$2a$10$IaV.9UscQRPwkhBRJI677uhrByu.iW6Z8VXB4sOr/AdC1gA/cIlcq`） |
| `student` | `student_no=S20260001`、`name=林小满`、`nickname=小满`、`gender=2`、`birth_date=2014-09-01`、`grade=初一`、`school=示范实验中学`、监护人 林妈妈 / 13800000000、`status=1` |

> ⚠️ 种子账号仅用于本地开发与联调，**生产环境部署前必须修改密码或移除该账号**。BCrypt 哈希是单向哈希，不是明文密码。

## 6. 多租户与审计的 ORM 行为

| 行为 | 实现 | 说明 |
| --- | --- | --- |
| 查询/更新/删除自动加租户条件 | `MybatisPlusConfig` 注册 `TenantLineInnerInterceptor` | 列 `tenant_id`，租户值来自 `TenantContext.getRequiredTenantId()`；忽略表 `sys_tenant` |
| 新增自动写入 `tenant_id` | 同上（`INSERT` 语句自动补列） | 实体 `Student.tenantId` 为 `updateStrategy = NEVER`，防止更新篡改 |
| 登录查询忽略租户拦截 | `SysUserMapper.selectForLogin`、`updateLastLoginAt` 标注 `@InterceptorIgnore(tenantLine="true")` | SQL 内显式 `tenant_id = #{tenantId}`，绝不做无租户条件的查询 |
| 分页 | `PaginationInnerInterceptor(DbType.POSTGRE_SQL)`，`maxLimit=100` | 单页最大 100 条 |
| 逻辑删除 | `mybatis-plus.global-config.db-config.logic-delete-field=deleted`（1/0） | `deleted=1` 后默认查询不可见；唯一索引带 `WHERE deleted=0` 允许复用编码 |
| 审计填充 | `AuditMetaObjectHandler` | `createdAt/createdBy`、`updatedAt/updatedBy` 在 INSERT 填充；UPDATE 场景强制覆盖 `updatedAt` 与 `updatedBy`（MyBatis-Plus 3.5.19 下 `strictUpdateFill` 不会覆盖已有旧值，已改为显式赋值并通过联调验证） |
| 空值更新 | `Student`/`Subject`/`KnowledgePoint` 可空字段 `updateStrategy = FieldStrategy.ALWAYS` | 支持 PUT 全量更新时把可选字段清空为 `NULL`（`status` 为空则保持原值） |
| 知识点移动回根级 | `KnowledgePoint.parentId` 使用 `@TableField(updateStrategy = FieldStrategy.ALWAYS)` | `PATCH /api/knowledge-points/{id}/move` 将 `parentId` 更新为 `NULL` 时能真正写入数据库 |
| 题目 JSONB 映射（P0-3） | `JsonbMapTypeHandler` 继承 MyBatis-Plus `AbstractJsonTypeHandler` / `JacksonTypeHandler` 绑定 `JSONB` 列 | `question_answer.answer_data` 读写为 `Map<String, Object>`，服务端按题型校验并规范化字段 |
| 题目族租户保护（P0-3） | `Question`、`QuestionVersion`、`QuestionOption`、`QuestionAnswer`、`QuestionKnowledgePoint` 的 `tenantId` 均为 `updateStrategy = NEVER` | 新增由租户拦截器自动写入 `tenant_id`，更新不可篡改 |
| 逻辑删除级联（P0-3） | `QuestionService` 显式对子表执行逻辑删除 | 编辑草稿时重建选项/知识点关联；归档时删除未发布草稿及子表；删除题目时逻辑删除版本/选项/答案/知识点关联；`@TableLogic` 保证已删除记录默认不可见 |
| 学生端答案隔离（P0-3） | `StudentQuestionService` 不注入 `QuestionAnswerMapper`，响应 DTO 为 `StudentQuestionVo` | 从数据访问层与响应模型双重保证学生端不读取、不返回答案、解析、评分标准与正确性标记 |
| 跨租户关联兜底 | 服务层先按当前租户查询科目/父节点/题目/知识点（跨租户统一 404/400），数据库复合外键再约束 | 双重防护：应用层返回一致错误语义，DB 层阻止任何绕过应用层的跨租户或跨科目关联 |

## 7. 后续表演进建议（第二阶段起）

第二阶段每批业务表遵循同样约定（`tenant_id`、审计字段、`deleted`、部分唯一索引、`TIMESTAMPTZ`），候选如下（列出已实现业务和后续规划）：

| 业务域 | 候选表 | 关键关系 |
| --- | --- | --- |
| ~~科目~~（P0-2 已实现） | `subject` | `tenant_id`，学段与年级范围，租户内编码唯一 |
| ~~知识点~~（P0-2 已实现） | `knowledge_point` | 树形 `parent_id`（仅层级），关联科目；**前置依赖表 `knowledge_point_prerequisite` 本次未实现，预留为后续独立迁移**，通过 `(knowledge_point_id, prerequisite_point_id, tenant_id)` 关联并约束同租户、同科目、不可自依赖，服务层需检测依赖环；P0-3 已注册题目引用 Guard 保护被题目引用的知识点 |
| ~~题库~~（P0-3 已实现） | `question`、`question_version`、`question_option`、`question_answer`、`question_knowledge_point` | 五题型；题目逻辑主体 + 不可变内容版本 + 版本级选项/答案/知识点关联；答案与选项隔离；题目编码租户内未删除唯一；知识点删除保护已通过 `QuestionKnowledgePointReferenceGuard` 接入；题目删除保护通过 `QuestionReferenceGuard` 与作业引用实现 |
| 作业（P0-4 已实现） | `homework`、`homework_question`、`homework_submission`、`homework_submission_answer` | 绑定原题目版本、学生提交及人工批改 |
| 错题本（P0-5 已实现，集成验收待完成） | `wrong_question`、`wrong_question_review` | 关联原作答、题目版本、学生自评、错因与复习记录 |
| 学习报告 | `learning_report`（或由聚合查询实时生成） | 周期、统计快照、AI 建议 |
| AI | `ai_call_log`、`prompt_template` | 模型调用审计（脱敏、不存密钥） |
| 文件 | `file_object` | 对象 key、大小、MIME、业务归属、`tenant_id` |

> 详细演进路线见 [`development-plan.md`](development-plan.md)。
