-- =====================================================================
-- V1__init_schema.sql
-- 第一阶段基础表结构：租户、用户、学生（仅三张基础表，不提前创建业务表）
--
-- 设计约定：
--   1. 主键统一使用 BIGSERIAL（对应 Java 侧 IdType.AUTO）
--   2. 业务表均包含 tenant_id，用于 MyBatis-Plus 租户拦截器自动隔离
--   3. 时间字段统一使用 TIMESTAMPTZ，由应用侧写入 UTC 时间
--   4. 逻辑删除字段 deleted：0 = 正常，1 = 已删除
--   5. 状态字段 status：1 = 启用/在读，0 = 停用/归档
--   6. 唯一约束使用“部分唯一索引（WHERE deleted = 0）”，避免软删除后无法复用编码
-- =====================================================================

-- ---------------------------------------------------------------------
-- 1. 租户表（SaaS 多租户顶层隔离单元；其主键 id 即业务表的 tenant_id）
-- ---------------------------------------------------------------------
CREATE TABLE sys_tenant (
    id            BIGSERIAL    PRIMARY KEY,
    tenant_code   VARCHAR(64)  NOT NULL,
    tenant_name   VARCHAR(128) NOT NULL,
    plan_code     VARCHAR(32)  NOT NULL DEFAULT 'FREE',
    contact_name  VARCHAR(64),
    contact_email VARCHAR(128),
    contact_phone VARCHAR(32),
    status        SMALLINT     NOT NULL DEFAULT 1,
    expire_at     TIMESTAMPTZ,
    created_by    BIGINT,
    updated_by    BIGINT,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted       SMALLINT     NOT NULL DEFAULT 0,
    CONSTRAINT ck_sys_tenant_status  CHECK (status IN (0, 1)),
    CONSTRAINT ck_sys_tenant_deleted CHECK (deleted IN (0, 1))
);

CREATE UNIQUE INDEX uk_sys_tenant_code ON sys_tenant (tenant_code) WHERE deleted = 0;

COMMENT ON TABLE  sys_tenant               IS '租户表：SaaS 多租户的顶层隔离单元';
COMMENT ON COLUMN sys_tenant.id             IS '租户ID，同时作为所有业务表的 tenant_id';
COMMENT ON COLUMN sys_tenant.tenant_code    IS '租户编码，登录时用于定位租户，全局唯一';
COMMENT ON COLUMN sys_tenant.tenant_name    IS '租户名称';
COMMENT ON COLUMN sys_tenant.plan_code      IS '套餐编码：FREE / PRO / SCHOOL，为商业化预留';
COMMENT ON COLUMN sys_tenant.contact_name   IS '联系人姓名';
COMMENT ON COLUMN sys_tenant.contact_email  IS '联系人邮箱';
COMMENT ON COLUMN sys_tenant.contact_phone  IS '联系人电话';
COMMENT ON COLUMN sys_tenant.status         IS '状态：1 启用，0 停用';
COMMENT ON COLUMN sys_tenant.expire_at      IS '到期时间，NULL 表示长期有效';
COMMENT ON COLUMN sys_tenant.created_by     IS '创建人用户ID';
COMMENT ON COLUMN sys_tenant.updated_by     IS '最后更新人用户ID';
COMMENT ON COLUMN sys_tenant.created_at     IS '创建时间（UTC）';
COMMENT ON COLUMN sys_tenant.updated_at     IS '更新时间（UTC）';
COMMENT ON COLUMN sys_tenant.deleted        IS '逻辑删除：0 正常，1 已删除';

-- ---------------------------------------------------------------------
-- 2. 用户表（租户下的登录账号，租户内用户名唯一）
-- ---------------------------------------------------------------------
CREATE TABLE sys_user (
    id            BIGSERIAL    PRIMARY KEY,
    tenant_id     BIGINT       NOT NULL,
    username      VARCHAR(64)  NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    nickname      VARCHAR(64)  NOT NULL,
    email         VARCHAR(128),
    phone         VARCHAR(32),
    avatar_url    VARCHAR(512),
    role_code     VARCHAR(32)  NOT NULL,
    status        SMALLINT     NOT NULL DEFAULT 1,
    last_login_at TIMESTAMPTZ,
    created_by    BIGINT,
    updated_by    BIGINT,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted       SMALLINT     NOT NULL DEFAULT 0,
    CONSTRAINT fk_sys_user_tenant    FOREIGN KEY (tenant_id) REFERENCES sys_tenant (id),
    CONSTRAINT ck_sys_user_status    CHECK (status IN (0, 1)),
    CONSTRAINT ck_sys_user_deleted   CHECK (deleted IN (0, 1))
);

CREATE UNIQUE INDEX uk_sys_user_tenant_username ON sys_user (tenant_id, username) WHERE deleted = 0;
CREATE INDEX idx_sys_user_tenant_status ON sys_user (tenant_id, status);

COMMENT ON TABLE  sys_user               IS '用户表：租户下的登录账号';
COMMENT ON COLUMN sys_user.id             IS '用户ID';
COMMENT ON COLUMN sys_user.tenant_id      IS '所属租户ID（多租户隔离字段）';
COMMENT ON COLUMN sys_user.username       IS '登录用户名，租户内唯一';
COMMENT ON COLUMN sys_user.password_hash  IS 'BCrypt 密码哈希，绝不存储明文密码';
COMMENT ON COLUMN sys_user.nickname       IS '显示昵称';
COMMENT ON COLUMN sys_user.email          IS '邮箱';
COMMENT ON COLUMN sys_user.phone          IS '手机号';
COMMENT ON COLUMN sys_user.avatar_url     IS '头像地址';
COMMENT ON COLUMN sys_user.role_code      IS '角色编码：TENANT_ADMIN / TEACHER / PARENT 等';
COMMENT ON COLUMN sys_user.status         IS '状态：1 启用，0 停用';
COMMENT ON COLUMN sys_user.last_login_at  IS '最近一次登录时间（UTC）';
COMMENT ON COLUMN sys_user.created_by     IS '创建人用户ID';
COMMENT ON COLUMN sys_user.updated_by     IS '最后更新人用户ID';
COMMENT ON COLUMN sys_user.created_at     IS '创建时间（UTC）';
COMMENT ON COLUMN sys_user.updated_at     IS '更新时间（UTC）';
COMMENT ON COLUMN sys_user.deleted        IS '逻辑删除：0 正常，1 已删除';

-- ---------------------------------------------------------------------
-- 3. 学生表（学生档案基础信息，租户内学号唯一）
-- ---------------------------------------------------------------------
CREATE TABLE student (
    id             BIGSERIAL    PRIMARY KEY,
    tenant_id      BIGINT       NOT NULL,
    student_no     VARCHAR(32)  NOT NULL,
    name           VARCHAR(64)  NOT NULL,
    nickname       VARCHAR(64),
    gender         SMALLINT     NOT NULL DEFAULT 0,
    birth_date     DATE,
    grade          VARCHAR(32),
    school         VARCHAR(128),
    avatar_url     VARCHAR(512),
    guardian_name  VARCHAR(64),
    guardian_phone VARCHAR(32),
    status         SMALLINT     NOT NULL DEFAULT 1,
    remark         VARCHAR(500),
    created_by     BIGINT,
    updated_by     BIGINT,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted        SMALLINT     NOT NULL DEFAULT 0,
    CONSTRAINT fk_student_tenant    FOREIGN KEY (tenant_id) REFERENCES sys_tenant (id),
    CONSTRAINT ck_student_gender    CHECK (gender IN (0, 1, 2)),
    CONSTRAINT ck_student_status    CHECK (status IN (0, 1)),
    CONSTRAINT ck_student_deleted   CHECK (deleted IN (0, 1))
);

CREATE UNIQUE INDEX uk_student_tenant_no ON student (tenant_id, student_no) WHERE deleted = 0;
CREATE INDEX idx_student_tenant_status ON student (tenant_id, status);
CREATE INDEX idx_student_tenant_name ON student (tenant_id, name);

COMMENT ON TABLE  student                IS '学生表：学生档案基础信息';
COMMENT ON COLUMN student.id              IS '学生ID';
COMMENT ON COLUMN student.tenant_id       IS '所属租户ID（多租户隔离字段）';
COMMENT ON COLUMN student.student_no      IS '学号/档案编号，租户内唯一';
COMMENT ON COLUMN student.name            IS '学生姓名';
COMMENT ON COLUMN student.nickname        IS '昵称';
COMMENT ON COLUMN student.gender          IS '性别：0 未知，1 男，2 女';
COMMENT ON COLUMN student.birth_date      IS '出生日期';
COMMENT ON COLUMN student.grade           IS '年级，如：初一';
COMMENT ON COLUMN student.school          IS '就读学校';
COMMENT ON COLUMN student.avatar_url      IS '头像地址';
COMMENT ON COLUMN student.guardian_name   IS '监护人姓名';
COMMENT ON COLUMN student.guardian_phone  IS '监护人电话';
COMMENT ON COLUMN student.status          IS '状态：1 在读，0 归档';
COMMENT ON COLUMN student.remark          IS '备注';
COMMENT ON COLUMN student.created_by      IS '创建人用户ID';
COMMENT ON COLUMN student.updated_by      IS '最后更新人用户ID';
COMMENT ON COLUMN student.created_at      IS '创建时间（UTC）';
COMMENT ON COLUMN student.updated_at      IS '更新时间（UTC）';
COMMENT ON COLUMN student.deleted         IS '逻辑删除：0 正常，1 已删除';
