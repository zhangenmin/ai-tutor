-- =====================================================================
-- V4__knowledge_point.sql
-- 第二阶段 P0-2：知识点表（多级树形结构）
--
-- 设计约定：
--   1. parent_id 仅表示知识点树形层级，不作为“前置依赖”关系使用；
--      后续前置依赖需单独设计 knowledge_point_prerequisite 关联表。
--   2. 通过 (subject_id, tenant_id) 与 (parent_id, tenant_id) 复合外键，
--      在数据库层保证科目、父节点与知识点属于同一租户，防止跨租户关联。
--   3. 删除有子节点的父节点、删除存在关联知识点的科目由服务层返回 409；
--      逻辑删除保留历史数据。
--   4. 知识点编码在租户内唯一，部分唯一索引兼容逻辑删除后的编码复用。
-- =====================================================================

CREATE TABLE knowledge_point (
    id          BIGSERIAL    PRIMARY KEY,
    tenant_id   BIGINT       NOT NULL,
    subject_id  BIGINT       NOT NULL,
    parent_id   BIGINT,
    point_code  VARCHAR(64)  NOT NULL,
    point_name  VARCHAR(128) NOT NULL,
    description VARCHAR(1000),
    grade_min   SMALLINT     NOT NULL,
    grade_max   SMALLINT     NOT NULL,
    difficulty  SMALLINT     NOT NULL DEFAULT 2,
    sort_order  INTEGER      NOT NULL DEFAULT 0,
    status      SMALLINT     NOT NULL DEFAULT 1,
    created_by  BIGINT,
    updated_by  BIGINT,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted     SMALLINT     NOT NULL DEFAULT 0,
    CONSTRAINT fk_knowledge_point_tenant
        FOREIGN KEY (tenant_id) REFERENCES sys_tenant (id),
    CONSTRAINT uk_knowledge_point_id_tenant
        UNIQUE (id, tenant_id),
    CONSTRAINT fk_knowledge_point_subject_tenant
        FOREIGN KEY (subject_id, tenant_id) REFERENCES subject (id, tenant_id),
    CONSTRAINT fk_knowledge_point_parent_tenant
        FOREIGN KEY (parent_id, tenant_id) REFERENCES knowledge_point (id, tenant_id),
    CONSTRAINT ck_knowledge_point_grade_min   CHECK (grade_min BETWEEN 1 AND 12),
    CONSTRAINT ck_knowledge_point_grade_max   CHECK (grade_max BETWEEN 1 AND 12),
    CONSTRAINT ck_knowledge_point_grade_range CHECK (grade_min <= grade_max),
    CONSTRAINT ck_knowledge_point_difficulty  CHECK (difficulty BETWEEN 1 AND 5),
    CONSTRAINT ck_knowledge_point_sort_order  CHECK (sort_order >= 0),
    CONSTRAINT ck_knowledge_point_status      CHECK (status IN (0, 1)),
    CONSTRAINT ck_knowledge_point_deleted     CHECK (deleted IN (0, 1)),
    CONSTRAINT ck_knowledge_point_not_self_parent CHECK (parent_id IS NULL OR parent_id <> id)
);

CREATE UNIQUE INDEX uk_knowledge_point_tenant_code ON knowledge_point (tenant_id, point_code) WHERE deleted = 0;
CREATE INDEX idx_knowledge_point_tenant_subject_parent_sort
    ON knowledge_point (tenant_id, subject_id, parent_id, sort_order, id);
CREATE INDEX idx_knowledge_point_tenant_parent ON knowledge_point (tenant_id, parent_id);
CREATE INDEX idx_knowledge_point_tenant_subject_grade
    ON knowledge_point (tenant_id, subject_id, grade_min, grade_max);

COMMENT ON TABLE  knowledge_point             IS '知识点表：按科目与 parent_id 组织多级树形结构';
COMMENT ON COLUMN knowledge_point.id          IS '知识点ID';
COMMENT ON COLUMN knowledge_point.tenant_id   IS '所属租户ID（多租户隔离字段）';
COMMENT ON COLUMN knowledge_point.subject_id  IS '所属科目ID（须与知识点同租户）';
COMMENT ON COLUMN knowledge_point.parent_id   IS '父知识点ID，NULL 表示根节点（仅表示层级，不是前置依赖）';
COMMENT ON COLUMN knowledge_point.point_code  IS '知识点编码，租户内唯一（未删除记录）';
COMMENT ON COLUMN knowledge_point.point_name  IS '知识点名称';
COMMENT ON COLUMN knowledge_point.description IS '知识点描述';
COMMENT ON COLUMN knowledge_point.grade_min   IS '适用最低年级（1-12）';
COMMENT ON COLUMN knowledge_point.grade_max   IS '适用最高年级（1-12），不得小于 grade_min';
COMMENT ON COLUMN knowledge_point.difficulty  IS '难度：1-5，1 最容易，5 最难';
COMMENT ON COLUMN knowledge_point.sort_order  IS '同级排序值，越小越靠前';
COMMENT ON COLUMN knowledge_point.status      IS '状态：1 启用，0 停用';
COMMENT ON COLUMN knowledge_point.created_by  IS '创建人用户ID';
COMMENT ON COLUMN knowledge_point.updated_by  IS '最后更新人用户ID';
COMMENT ON COLUMN knowledge_point.created_at  IS '创建时间（UTC）';
COMMENT ON COLUMN knowledge_point.updated_at  IS '更新时间（UTC）';
COMMENT ON COLUMN knowledge_point.deleted     IS '逻辑删除：0 正常，1 已删除';
