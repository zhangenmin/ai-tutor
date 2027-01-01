-- =====================================================================
-- V5__question_bank.sql
-- 第二阶段 P0-3：基础题库（题目、版本、选项、答案、知识点关联）
--
-- 设计约定：
--   1. 题目逻辑主体 question + 不可变内容版本 question_version
--   2. 选项 question_option 不保存正确性，答案与解析隔离在 question_answer
--   3. 题目版本与知识点通过 question_knowledge_point 多对多关联
--   4. 所有表带 tenant_id、审计字段、逻辑删除，并通过复合外键保证同租户、同科目
-- =====================================================================

-- 为知识点增加复合唯一键，供题目-知识点关联表做同科目、同租户外键约束
ALTER TABLE knowledge_point
    ADD CONSTRAINT uk_knowledge_point_id_subject_tenant
    UNIQUE (id, subject_id, tenant_id);

-- 1. 题目逻辑主体
CREATE TABLE question (
    id              BIGSERIAL    PRIMARY KEY,
    tenant_id       BIGINT       NOT NULL,
    subject_id      BIGINT       NOT NULL,
    question_code   VARCHAR(64)  NOT NULL,
    question_type   VARCHAR(32)  NOT NULL,
    status          VARCHAR(16)  NOT NULL DEFAULT 'DRAFT',
    created_by      BIGINT,
    updated_by      BIGINT,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted         SMALLINT     NOT NULL DEFAULT 0,
    CONSTRAINT fk_question_tenant
        FOREIGN KEY (tenant_id) REFERENCES sys_tenant (id),
    CONSTRAINT fk_question_subject_tenant
        FOREIGN KEY (subject_id, tenant_id) REFERENCES subject (id, tenant_id),
    CONSTRAINT uk_question_id_tenant
        UNIQUE (id, tenant_id),
    CONSTRAINT uk_question_id_subject_tenant
        UNIQUE (id, subject_id, tenant_id),
    CONSTRAINT ck_question_code
        CHECK (question_code ~ '^[A-Za-z0-9_.-]+$'),
    CONSTRAINT ck_question_type
        CHECK (question_type IN ('SINGLE_CHOICE', 'MULTIPLE_CHOICE', 'TRUE_FALSE', 'FILL_BLANK', 'SHORT_ANSWER')),
    CONSTRAINT ck_question_status
        CHECK (status IN ('DRAFT', 'PUBLISHED', 'ARCHIVED')),
    CONSTRAINT ck_question_deleted
        CHECK (deleted IN (0, 1))
);

CREATE UNIQUE INDEX uk_question_tenant_code
    ON question (tenant_id, question_code) WHERE deleted = 0;
CREATE INDEX idx_question_tenant_subject_type_status
    ON question (tenant_id, subject_id, question_type, status);
CREATE INDEX idx_question_tenant_status
    ON question (tenant_id, status);

COMMENT ON TABLE question IS '题目逻辑主体';
COMMENT ON COLUMN question.tenant_id IS '所属租户 ID';
COMMENT ON COLUMN question.subject_id IS '所属科目 ID';
COMMENT ON COLUMN question.question_code IS '题目编码，租户内未删除记录唯一';
COMMENT ON COLUMN question.question_type IS '题型：SINGLE_CHOICE/MULTIPLE_CHOICE/TRUE_FALSE/FILL_BLANK/SHORT_ANSWER';
COMMENT ON COLUMN question.status IS '题目状态：DRAFT/PUBLISHED/ARCHIVED';
COMMENT ON COLUMN question.deleted IS '逻辑删除：0 正常，1 已删除';

-- 2. 题目内容版本
CREATE TABLE question_version (
    id              BIGSERIAL    PRIMARY KEY,
    tenant_id       BIGINT       NOT NULL,
    question_id     BIGINT       NOT NULL,
    version_no      INTEGER      NOT NULL,
    stem            TEXT         NOT NULL,
    difficulty      SMALLINT     NOT NULL DEFAULT 2,
    grade_min       SMALLINT     NOT NULL,
    grade_max       SMALLINT     NOT NULL,
    status          VARCHAR(16)  NOT NULL DEFAULT 'DRAFT',
    published_at    TIMESTAMPTZ,
    published_by    BIGINT,
    created_by      BIGINT,
    updated_by      BIGINT,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted         SMALLINT     NOT NULL DEFAULT 0,
    CONSTRAINT fk_question_version_tenant
        FOREIGN KEY (tenant_id) REFERENCES sys_tenant (id),
    CONSTRAINT fk_question_version_question_tenant
        FOREIGN KEY (question_id, tenant_id) REFERENCES question (id, tenant_id),
    CONSTRAINT uk_question_version_id_tenant
        UNIQUE (id, tenant_id),
    CONSTRAINT uk_question_version_id_question_tenant
        UNIQUE (id, question_id, tenant_id),
    CONSTRAINT uk_question_version_no
        UNIQUE (tenant_id, question_id, version_no),
    CONSTRAINT ck_question_version_no
        CHECK (version_no >= 1),
    CONSTRAINT ck_question_version_difficulty
        CHECK (difficulty BETWEEN 1 AND 5),
    CONSTRAINT ck_question_version_grade
        CHECK (grade_min BETWEEN 1 AND 12
           AND grade_max BETWEEN 1 AND 12
           AND grade_min <= grade_max),
    CONSTRAINT ck_question_version_status
        CHECK (status IN ('DRAFT', 'PUBLISHED', 'ARCHIVED')),
    CONSTRAINT ck_question_version_deleted
        CHECK (deleted IN (0, 1))
);

CREATE UNIQUE INDEX uk_question_version_one_published
    ON question_version (tenant_id, question_id)
    WHERE status = 'PUBLISHED' AND deleted = 0;
CREATE INDEX idx_question_version_tenant_question
    ON question_version (tenant_id, question_id, version_no DESC);
CREATE INDEX idx_question_version_tenant_status
    ON question_version (tenant_id, status);

COMMENT ON TABLE question_version IS '题目内容版本，发布后不可变';
COMMENT ON COLUMN question_version.version_no IS '题目内递增版本号，从 1 开始';
COMMENT ON COLUMN question_version.stem IS '题干';
COMMENT ON COLUMN question_version.difficulty IS '难度：1-5';
COMMENT ON COLUMN question_version.status IS '版本状态：DRAFT/PUBLISHED/ARCHIVED';
COMMENT ON COLUMN question_version.deleted IS '逻辑删除：0 正常，1 已删除';

-- 3. 选择题选项（不保存正确性，正确选项在 question_answer）
CREATE TABLE question_option (
    id                  BIGSERIAL    PRIMARY KEY,
    tenant_id           BIGINT       NOT NULL,
    question_id         BIGINT       NOT NULL,
    question_version_id BIGINT       NOT NULL,
    option_key          VARCHAR(8)   NOT NULL,
    option_content      TEXT         NOT NULL,
    sort_order          INTEGER      NOT NULL DEFAULT 0,
    created_by          BIGINT,
    updated_by          BIGINT,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted             SMALLINT     NOT NULL DEFAULT 0,
    CONSTRAINT fk_question_option_tenant
        FOREIGN KEY (tenant_id) REFERENCES sys_tenant (id),
    CONSTRAINT fk_question_option_question_tenant
        FOREIGN KEY (question_id, tenant_id) REFERENCES question (id, tenant_id),
    CONSTRAINT fk_question_option_version
        FOREIGN KEY (question_version_id, question_id, tenant_id)
        REFERENCES question_version (id, question_id, tenant_id),
    CONSTRAINT ck_question_option_key
        CHECK (option_key ~ '^[A-Z]$'),
    CONSTRAINT ck_question_option_sort
        CHECK (sort_order >= 0),
    CONSTRAINT ck_question_option_deleted
        CHECK (deleted IN (0, 1))
);

CREATE UNIQUE INDEX uk_question_option_version_key
    ON question_option (tenant_id, question_version_id, option_key)
    WHERE deleted = 0;
CREATE INDEX idx_question_option_version_sort
    ON question_option (tenant_id, question_version_id, sort_order, id);

COMMENT ON TABLE question_option IS '选择题选项，正确选项键保存在 question_answer.answer_data';
COMMENT ON COLUMN question_option.option_key IS '选项 key，如 A~H';
COMMENT ON COLUMN question_option.deleted IS '逻辑删除：0 正常，1 已删除';

-- 4. 答案与解析（学生端禁止查询/返回）
CREATE TABLE question_answer (
    id                  BIGSERIAL    PRIMARY KEY,
    tenant_id           BIGINT       NOT NULL,
    question_id         BIGINT       NOT NULL,
    question_version_id BIGINT       NOT NULL,
    answer_data         JSONB        NOT NULL,
    reference_answer    TEXT,
    explanation         TEXT,
    scoring_rubric      TEXT,
    created_by          BIGINT,
    updated_by          BIGINT,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted             SMALLINT     NOT NULL DEFAULT 0,
    CONSTRAINT fk_question_answer_tenant
        FOREIGN KEY (tenant_id) REFERENCES sys_tenant (id),
    CONSTRAINT fk_question_answer_question_tenant
        FOREIGN KEY (question_id, tenant_id) REFERENCES question (id, tenant_id),
    CONSTRAINT fk_question_answer_version
        FOREIGN KEY (question_version_id, question_id, tenant_id)
        REFERENCES question_version (id, question_id, tenant_id),
    CONSTRAINT ck_question_answer_json
        CHECK (jsonb_typeof(answer_data) = 'object'),
    CONSTRAINT ck_question_answer_deleted
        CHECK (deleted IN (0, 1))
);

CREATE UNIQUE INDEX uk_question_answer_version
    ON question_answer (tenant_id, question_version_id)
    WHERE deleted = 0;
CREATE INDEX idx_question_answer_tenant_question
    ON question_answer (tenant_id, question_id);

COMMENT ON TABLE question_answer IS '题目答案与解析，隔离存储，学生端接口不得查询返回';
COMMENT ON COLUMN question_answer.answer_data IS '结构化答案 JSONB';
COMMENT ON COLUMN question_answer.reference_answer IS '参考答案（人类可读）';
COMMENT ON COLUMN question_answer.explanation IS '解析';
COMMENT ON COLUMN question_answer.scoring_rubric IS '主观题评分标准/要点';
COMMENT ON COLUMN question_answer.deleted IS '逻辑删除：0 正常，1 已删除';

-- 5. 题目版本与知识点多对多关联
CREATE TABLE question_knowledge_point (
    id                  BIGSERIAL    PRIMARY KEY,
    tenant_id           BIGINT       NOT NULL,
    subject_id          BIGINT       NOT NULL,
    question_id         BIGINT       NOT NULL,
    question_version_id BIGINT       NOT NULL,
    knowledge_point_id  BIGINT       NOT NULL,
    created_by          BIGINT,
    updated_by          BIGINT,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted             SMALLINT     NOT NULL DEFAULT 0,
    CONSTRAINT fk_question_kp_tenant
        FOREIGN KEY (tenant_id) REFERENCES sys_tenant (id),
    CONSTRAINT fk_question_kp_question_subject_tenant
        FOREIGN KEY (question_id, subject_id, tenant_id)
        REFERENCES question (id, subject_id, tenant_id),
    CONSTRAINT fk_question_kp_version
        FOREIGN KEY (question_version_id, question_id, tenant_id)
        REFERENCES question_version (id, question_id, tenant_id),
    CONSTRAINT fk_question_kp_knowledge_point
        FOREIGN KEY (knowledge_point_id, subject_id, tenant_id)
        REFERENCES knowledge_point (id, subject_id, tenant_id),
    CONSTRAINT ck_question_kp_deleted
        CHECK (deleted IN (0, 1))
);

CREATE UNIQUE INDEX uk_question_kp_version_point
    ON question_knowledge_point (tenant_id, question_version_id, knowledge_point_id)
    WHERE deleted = 0;
CREATE INDEX idx_question_kp_tenant_point
    ON question_knowledge_point (tenant_id, knowledge_point_id);
CREATE INDEX idx_question_kp_tenant_question
    ON question_knowledge_point (tenant_id, question_id);

COMMENT ON TABLE question_knowledge_point IS '题目版本与知识点关联，同租户同科目由复合外键保证';
COMMENT ON COLUMN question_knowledge_point.subject_id IS '冗余科目 ID，用于数据库层保证题目与知识点同科目';
COMMENT ON COLUMN question_knowledge_point.deleted IS '逻辑删除：0 正常，1 已删除';
