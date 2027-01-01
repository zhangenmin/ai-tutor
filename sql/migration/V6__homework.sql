-- =====================================================================
-- V6__homework.sql
-- 第二阶段 P0-4：作业（布置、题目关联、学生提交、教师人工批改）
--
-- 设计约定：
--   1. homework 保存作业逻辑主体与状态（DRAFT / PUBLISHED / CLOSED），
--      草稿可编辑，发布后内容不可修改，关闭后学生不可再提交。
--   2. homework_question 将作业与“已发布题目的具体版本”绑定并保存分值，
--      作业发布后锁定版本；题目内容版本本身不可变，保证历史作业可回溯。
--   3. homework_submission 按作业与学生唯一，状态机：
--      PENDING_SUBMIT（待提交）→ PENDING_GRADE（待批改）→ GRADED（已批改）。
--   4. homework_submission_answer 保存学生作答与教师逐题评分，答案表与
--      question_answer 隔离，学生端接口绝不返回参考答案/解析。
--   5. 所有表带 tenant_id、审计字段、逻辑删除，并通过复合外键保证
--      同租户、同科目、同题目版本，杜绝跨租户或跨科目关联。
-- =====================================================================

-- 为学生表补充复合唯一键，供作业提交表使用同租户外键约束；
-- 同时增加学生档案与登录账号（sys_user）的可选绑定：学生端接口据当前登录用户
-- 解析唯一学生档案，禁止客户端自行传入 studentId 冒用他人身份。
ALTER TABLE student
    ADD CONSTRAINT uk_student_id_tenant
    UNIQUE (id, tenant_id);

ALTER TABLE sys_user
    ADD CONSTRAINT uk_sys_user_id_tenant
    UNIQUE (id, tenant_id);

ALTER TABLE student
    ADD COLUMN user_id BIGINT;

ALTER TABLE student
    ADD CONSTRAINT fk_student_user_tenant
    FOREIGN KEY (user_id, tenant_id) REFERENCES sys_user (id, tenant_id);

CREATE UNIQUE INDEX uk_student_tenant_user
    ON student (tenant_id, user_id)
    WHERE user_id IS NOT NULL AND deleted = 0;

COMMENT ON COLUMN student.user_id IS '关联登录账号 sys_user.id（可选；学生角色账号据此解析本人学生档案，需同租户）';

-- 1. 作业逻辑主体
CREATE TABLE homework (
    id              BIGSERIAL    PRIMARY KEY,
    tenant_id       BIGINT       NOT NULL,
    subject_id      BIGINT       NOT NULL,
    homework_code   VARCHAR(64)  NOT NULL,
    title           VARCHAR(200) NOT NULL,
    description     TEXT,
    status          VARCHAR(16)  NOT NULL DEFAULT 'DRAFT',
    due_at          TIMESTAMPTZ,
    total_score     INTEGER      NOT NULL DEFAULT 0,
    published_at    TIMESTAMPTZ,
    published_by    BIGINT,
    created_by      BIGINT,
    updated_by      BIGINT,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted         SMALLINT     NOT NULL DEFAULT 0,
    CONSTRAINT fk_homework_tenant
        FOREIGN KEY (tenant_id) REFERENCES sys_tenant (id),
    CONSTRAINT fk_homework_subject_tenant
        FOREIGN KEY (subject_id, tenant_id) REFERENCES subject (id, tenant_id),
    CONSTRAINT uk_homework_id_tenant
        UNIQUE (id, tenant_id),
    CONSTRAINT uk_homework_id_subject_tenant
        UNIQUE (id, subject_id, tenant_id),
    CONSTRAINT ck_homework_code
        CHECK (homework_code ~ '^[A-Za-z0-9_.-]+$'),
    CONSTRAINT ck_homework_status
        CHECK (status IN ('DRAFT', 'PUBLISHED', 'CLOSED')),
    CONSTRAINT ck_homework_total_score
        CHECK (total_score >= 0),
    CONSTRAINT ck_homework_deleted
        CHECK (deleted IN (0, 1))
);

CREATE UNIQUE INDEX uk_homework_tenant_code
    ON homework (tenant_id, homework_code) WHERE deleted = 0;
CREATE INDEX idx_homework_tenant_subject_status
    ON homework (tenant_id, subject_id, status);
CREATE INDEX idx_homework_tenant_status
    ON homework (tenant_id, status);

COMMENT ON TABLE homework IS '作业逻辑主体，草稿可编辑，发布后题目版本锁定';
COMMENT ON COLUMN homework.tenant_id IS '所属租户 ID';
COMMENT ON COLUMN homework.subject_id IS '所属科目 ID';
COMMENT ON COLUMN homework.homework_code IS '作业编码，租户内未删除记录唯一';
COMMENT ON COLUMN homework.title IS '作业标题';
COMMENT ON COLUMN homework.description IS '作业说明';
COMMENT ON COLUMN homework.status IS '作业状态：DRAFT/PUBLISHED/CLOSED';
COMMENT ON COLUMN homework.due_at IS '截止时间（UTC），为空表示不设截止时间';
COMMENT ON COLUMN homework.total_score IS '作业总分（各题分值之和）';
COMMENT ON COLUMN homework.published_at IS '发布时间（UTC）';
COMMENT ON COLUMN homework.published_by IS '发布人用户 ID';
COMMENT ON COLUMN homework.deleted IS '逻辑删除：0 正常，1 已删除';

-- 2. 作业题目关联（绑定已发布题目的具体版本与分值）
CREATE TABLE homework_question (
    id                  BIGSERIAL    PRIMARY KEY,
    tenant_id           BIGINT       NOT NULL,
    subject_id          BIGINT       NOT NULL,
    homework_id         BIGINT       NOT NULL,
    question_id         BIGINT       NOT NULL,
    question_version_id BIGINT       NOT NULL,
    score               INTEGER      NOT NULL,
    sort_order          INTEGER      NOT NULL DEFAULT 0,
    created_by          BIGINT,
    updated_by          BIGINT,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted             SMALLINT     NOT NULL DEFAULT 0,
    CONSTRAINT fk_homework_question_tenant
        FOREIGN KEY (tenant_id) REFERENCES sys_tenant (id),
    CONSTRAINT fk_homework_question_homework
        FOREIGN KEY (homework_id, subject_id, tenant_id)
        REFERENCES homework (id, subject_id, tenant_id),
    CONSTRAINT fk_homework_question_question
        FOREIGN KEY (question_id, subject_id, tenant_id)
        REFERENCES question (id, subject_id, tenant_id),
    CONSTRAINT fk_homework_question_version
        FOREIGN KEY (question_version_id, question_id, tenant_id)
        REFERENCES question_version (id, question_id, tenant_id),
    CONSTRAINT uk_homework_question_hw_q_tenant
        UNIQUE (homework_id, question_id, tenant_id),
    CONSTRAINT ck_homework_question_score
        CHECK (score BETWEEN 1 AND 100),
    CONSTRAINT ck_homework_question_sort
        CHECK (sort_order >= 0),
    CONSTRAINT ck_homework_question_deleted
        CHECK (deleted IN (0, 1))
);

CREATE UNIQUE INDEX uk_homework_question_hw_question
    ON homework_question (tenant_id, homework_id, question_id) WHERE deleted = 0;
CREATE INDEX idx_homework_question_hw_sort
    ON homework_question (tenant_id, homework_id, sort_order, id);
CREATE INDEX idx_homework_question_tenant_question
    ON homework_question (tenant_id, question_id);

COMMENT ON TABLE homework_question IS '作业题目关联，绑定已发布题目版本与分值';
COMMENT ON COLUMN homework_question.subject_id IS '冗余科目 ID，用于复合外键保证同科目';
COMMENT ON COLUMN homework_question.question_version_id IS '绑定的已发布题目版本 ID，作业发布后不可变';
COMMENT ON COLUMN homework_question.score IS '本题分值：1-100';
COMMENT ON COLUMN homework_question.sort_order IS '题目顺序，越小越靠前';
COMMENT ON COLUMN homework_question.deleted IS '逻辑删除：0 正常，1 已删除';

-- 3. 作业提交（每个作业每个学生最多一条未删除记录）
CREATE TABLE homework_submission (
    id              BIGSERIAL    PRIMARY KEY,
    tenant_id       BIGINT       NOT NULL,
    homework_id     BIGINT       NOT NULL,
    student_id      BIGINT       NOT NULL,
    status          VARCHAR(24)  NOT NULL DEFAULT 'PENDING_SUBMIT',
    submitted_at    TIMESTAMPTZ,
    graded_at       TIMESTAMPTZ,
    graded_by       BIGINT,
    total_score     INTEGER,
    teacher_comment TEXT,
    created_by      BIGINT,
    updated_by      BIGINT,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted         SMALLINT     NOT NULL DEFAULT 0,
    CONSTRAINT fk_homework_submission_tenant
        FOREIGN KEY (tenant_id) REFERENCES sys_tenant (id),
    CONSTRAINT fk_homework_submission_homework
        FOREIGN KEY (homework_id, tenant_id) REFERENCES homework (id, tenant_id),
    CONSTRAINT fk_homework_submission_student
        FOREIGN KEY (student_id, tenant_id) REFERENCES student (id, tenant_id),
    CONSTRAINT uk_homework_submission_id_hw_tenant
        UNIQUE (id, homework_id, tenant_id),
    CONSTRAINT ck_homework_submission_status
        CHECK (status IN ('PENDING_SUBMIT', 'PENDING_GRADE', 'GRADED')),
    CONSTRAINT ck_homework_submission_total_score
        CHECK (total_score IS NULL OR total_score >= 0),
    CONSTRAINT ck_homework_submission_deleted
        CHECK (deleted IN (0, 1))
);

CREATE UNIQUE INDEX uk_homework_submission_hw_student
    ON homework_submission (tenant_id, homework_id, student_id) WHERE deleted = 0;
CREATE INDEX idx_homework_submission_tenant_homework_status
    ON homework_submission (tenant_id, homework_id, status);
CREATE INDEX idx_homework_submission_tenant_student_status
    ON homework_submission (tenant_id, student_id, status);

COMMENT ON TABLE homework_submission IS '作业提交，按作业与学生唯一，承载提交/批改状态机';
COMMENT ON COLUMN homework_submission.status IS '状态：PENDING_SUBMIT 待提交 / PENDING_GRADE 待批改 / GRADED 已批改';
COMMENT ON COLUMN homework_submission.submitted_at IS '提交时间（UTC）';
COMMENT ON COLUMN homework_submission.graded_at IS '批改完成时间（UTC）';
COMMENT ON COLUMN homework_submission.graded_by IS '批改教师用户 ID';
COMMENT ON COLUMN homework_submission.total_score IS '批改后的作业总分';
COMMENT ON COLUMN homework_submission.teacher_comment IS '教师总评';
COMMENT ON COLUMN homework_submission.deleted IS '逻辑删除：0 正常，1 已删除';

-- 4. 学生作答与教师逐题评分
CREATE TABLE homework_submission_answer (
    id                  BIGSERIAL    PRIMARY KEY,
    tenant_id           BIGINT       NOT NULL,
    homework_id         BIGINT       NOT NULL,
    submission_id       BIGINT       NOT NULL,
    question_id         BIGINT       NOT NULL,
    question_version_id BIGINT       NOT NULL,
    answer_content      TEXT         NOT NULL,
    score               INTEGER,
    comment             TEXT,
    created_by          BIGINT,
    updated_by          BIGINT,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted             SMALLINT     NOT NULL DEFAULT 0,
    CONSTRAINT fk_homework_answer_tenant
        FOREIGN KEY (tenant_id) REFERENCES sys_tenant (id),
    CONSTRAINT fk_homework_answer_submission
        FOREIGN KEY (submission_id, homework_id, tenant_id)
        REFERENCES homework_submission (id, homework_id, tenant_id),
    CONSTRAINT fk_homework_answer_homework_question
        FOREIGN KEY (homework_id, question_id, tenant_id)
        REFERENCES homework_question (homework_id, question_id, tenant_id),
    CONSTRAINT fk_homework_answer_version
        FOREIGN KEY (question_version_id, question_id, tenant_id)
        REFERENCES question_version (id, question_id, tenant_id),
    CONSTRAINT ck_homework_answer_score
        CHECK (score IS NULL OR score >= 0),
    CONSTRAINT ck_homework_answer_deleted
        CHECK (deleted IN (0, 1))
);

CREATE UNIQUE INDEX uk_homework_answer_submission_question
    ON homework_submission_answer (tenant_id, submission_id, question_id) WHERE deleted = 0;
CREATE INDEX idx_homework_answer_submission
    ON homework_submission_answer (tenant_id, submission_id);
CREATE INDEX idx_homework_answer_homework
    ON homework_submission_answer (tenant_id, homework_id);

COMMENT ON TABLE homework_submission_answer IS '学生作答与教师逐题评分，答案与题库参考答案隔离';
COMMENT ON COLUMN homework_submission_answer.answer_content IS '学生提交的作答内容（选择题选项键、判断值、填空文本或解答文本）';
COMMENT ON COLUMN homework_submission_answer.score IS '教师给出的本题得分；未批改为 NULL';
COMMENT ON COLUMN homework_submission_answer.comment IS '教师对本题的批注';
COMMENT ON COLUMN homework_submission_answer.deleted IS '逻辑删除：0 正常，1 已删除';
