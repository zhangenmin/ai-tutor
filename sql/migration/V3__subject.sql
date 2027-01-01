-- =====================================================================
-- V3__subject.sql
-- 第二阶段 P0-2：科目表
--
-- 设计约定：
--   1. 主键使用 BIGSERIAL（对应 Java 侧 IdType.AUTO）
--   2. tenant_id 由 MyBatis-Plus 租户拦截器自动写入并参与行级隔离
--   3. 科目编码在租户内唯一，使用部分唯一索引兼容逻辑删除后的编码复用
--   4. 学段：PRIMARY（小学 1-6）、JUNIOR（初中 7-9）、SENIOR（高中 10-12）
--   5. 时间字段使用 TIMESTAMPTZ，由应用侧写入 UTC 时间
-- =====================================================================

CREATE TABLE subject (
    id              BIGSERIAL    PRIMARY KEY,
    tenant_id       BIGINT       NOT NULL,
    subject_code    VARCHAR(64)  NOT NULL,
    subject_name    VARCHAR(128) NOT NULL,
    education_stage VARCHAR(32)  NOT NULL,
    grade_min       SMALLINT     NOT NULL,
    grade_max       SMALLINT     NOT NULL,
    description     VARCHAR(500),
    status          SMALLINT     NOT NULL DEFAULT 1,
    created_by      BIGINT,
    updated_by      BIGINT,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted         SMALLINT     NOT NULL DEFAULT 0,
    CONSTRAINT fk_subject_tenant           FOREIGN KEY (tenant_id) REFERENCES sys_tenant (id),
    CONSTRAINT uk_subject_id_tenant        UNIQUE (id, tenant_id),
    CONSTRAINT ck_subject_stage            CHECK (education_stage IN ('PRIMARY', 'JUNIOR', 'SENIOR')),
    CONSTRAINT ck_subject_grade_min        CHECK (grade_min BETWEEN 1 AND 12),
    CONSTRAINT ck_subject_grade_max        CHECK (grade_max BETWEEN 1 AND 12),
    CONSTRAINT ck_subject_grade_range      CHECK (grade_min <= grade_max),
    CONSTRAINT ck_subject_status           CHECK (status IN (0, 1)),
    CONSTRAINT ck_subject_deleted          CHECK (deleted IN (0, 1))
);

CREATE UNIQUE INDEX uk_subject_tenant_code ON subject (tenant_id, subject_code) WHERE deleted = 0;
CREATE INDEX idx_subject_tenant_stage_grade ON subject (tenant_id, education_stage, grade_min, grade_max);
CREATE INDEX idx_subject_tenant_status ON subject (tenant_id, status);

COMMENT ON TABLE  subject                 IS '科目表：租户内的教学科目（按学段与年级范围维护）';
COMMENT ON COLUMN subject.id              IS '科目ID';
COMMENT ON COLUMN subject.tenant_id       IS '所属租户ID（多租户隔离字段）';
COMMENT ON COLUMN subject.subject_code    IS '科目编码，租户内唯一（未删除记录）';
COMMENT ON COLUMN subject.subject_name    IS '科目名称';
COMMENT ON COLUMN subject.education_stage IS '学段：PRIMARY 小学 / JUNIOR 初中 / SENIOR 高中';
COMMENT ON COLUMN subject.grade_min       IS '适用最低年级（1-12）';
COMMENT ON COLUMN subject.grade_max       IS '适用最高年级（1-12），不得小于 grade_min';
COMMENT ON COLUMN subject.description     IS '科目描述';
COMMENT ON COLUMN subject.status          IS '状态：1 启用，0 停用';
COMMENT ON COLUMN subject.created_by      IS '创建人用户ID';
COMMENT ON COLUMN subject.updated_by      IS '最后更新人用户ID';
COMMENT ON COLUMN subject.created_at      IS '创建时间（UTC）';
COMMENT ON COLUMN subject.updated_at      IS '更新时间（UTC）';
COMMENT ON COLUMN subject.deleted         IS '逻辑删除：0 正常，1 已删除';
