-- P0-5：教师批改后失分题归档与学生复习记录。
-- 补充来源复合唯一键，保证冗余来源 ID、学生及题目版本一致。
ALTER TABLE homework_submission
    ADD CONSTRAINT uk_submission_source_student
    UNIQUE (id, homework_id, student_id, tenant_id);
ALTER TABLE homework_question
    ADD CONSTRAINT uk_homework_question_source_version
    UNIQUE (homework_id, question_id, question_version_id, tenant_id);
ALTER TABLE homework_submission_answer
    ADD CONSTRAINT uk_homework_answer_source
    UNIQUE (id, submission_id, homework_id, question_id, question_version_id, tenant_id);

CREATE TABLE wrong_question (
    id                  BIGSERIAL PRIMARY KEY,
    tenant_id           BIGINT       NOT NULL REFERENCES sys_tenant (id),
    student_id          BIGINT       NOT NULL,
    student_name        VARCHAR(64)  NOT NULL,
    subject_id          BIGINT       NOT NULL,
    subject_name        VARCHAR(128) NOT NULL,
    homework_id         BIGINT       NOT NULL,
    homework_title      VARCHAR(200) NOT NULL,
    submission_id       BIGINT       NOT NULL,
    submission_answer_id BIGINT      NOT NULL,
    question_id         BIGINT       NOT NULL,
    question_version_id BIGINT       NOT NULL,
    question_type       VARCHAR(32)  NOT NULL,
    stem                TEXT         NOT NULL,
    knowledge_points    TEXT         NOT NULL,
    answer_content      TEXT         NOT NULL,
    score               INTEGER      NOT NULL,
    full_score          INTEGER      NOT NULL,
    comment             TEXT,
    mastery_status      VARCHAR(16)  NOT NULL DEFAULT 'UNMASTERED',
    graded_at           TIMESTAMPTZ  NOT NULL,
    created_by          BIGINT,
    updated_by          BIGINT,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted             SMALLINT     NOT NULL DEFAULT 0,
    CONSTRAINT uk_wrong_question_source UNIQUE (tenant_id, submission_id, question_id),
    CONSTRAINT uk_wrong_question_student UNIQUE (id, student_id, tenant_id),
    CONSTRAINT fk_wrong_question_homework_subject
        FOREIGN KEY (homework_id, subject_id, tenant_id)
        REFERENCES homework (id, subject_id, tenant_id),
    CONSTRAINT fk_wrong_question_question_subject
        FOREIGN KEY (question_id, subject_id, tenant_id)
        REFERENCES question (id, subject_id, tenant_id),
    CONSTRAINT fk_wrong_question_homework_version
        FOREIGN KEY (homework_id, question_id, question_version_id, tenant_id)
        REFERENCES homework_question (homework_id, question_id, question_version_id, tenant_id),
    CONSTRAINT fk_wrong_question_source_submission
        FOREIGN KEY (submission_id, homework_id, student_id, tenant_id)
        REFERENCES homework_submission (id, homework_id, student_id, tenant_id),
    CONSTRAINT fk_wrong_question_source_answer
        FOREIGN KEY (submission_answer_id, submission_id, homework_id, question_id, question_version_id, tenant_id)
        REFERENCES homework_submission_answer (id, submission_id, homework_id, question_id, question_version_id, tenant_id),
    CONSTRAINT ck_wrong_question_score CHECK (full_score BETWEEN 1 AND 100 AND score >= 0 AND score < full_score),
    CONSTRAINT ck_wrong_question_status CHECK (mastery_status IN ('UNMASTERED', 'MASTERED')),
    CONSTRAINT ck_wrong_question_deleted CHECK (deleted IN (0, 1))
);

CREATE INDEX idx_wrong_question_student_time
    ON wrong_question (tenant_id, student_id, graded_at DESC, id DESC) WHERE deleted = 0;
CREATE INDEX idx_wrong_question_tenant_time
    ON wrong_question (tenant_id, graded_at DESC, id DESC) WHERE deleted = 0;
CREATE INDEX idx_wrong_question_subject_mastery
    ON wrong_question (tenant_id, subject_id, mastery_status) WHERE deleted = 0;
CREATE INDEX idx_wrong_question_version
    ON wrong_question (tenant_id, question_version_id) WHERE deleted = 0;

CREATE TABLE wrong_question_review (
    id                  BIGSERIAL PRIMARY KEY,
    tenant_id           BIGINT      NOT NULL REFERENCES sys_tenant (id),
    wrong_question_id   BIGINT      NOT NULL,
    student_id          BIGINT      NOT NULL,
    request_id          VARCHAR(36) NOT NULL,
    note                VARCHAR(2000) NOT NULL,
    error_reason        VARCHAR(500),
    mastery_status      VARCHAR(16) NOT NULL,
    reviewed_at         TIMESTAMPTZ NOT NULL,
    created_by          BIGINT,
    updated_by          BIGINT,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted             SMALLINT    NOT NULL DEFAULT 0,
    CONSTRAINT fk_wrong_question_review_parent
        FOREIGN KEY (wrong_question_id, student_id, tenant_id)
        REFERENCES wrong_question (id, student_id, tenant_id),
    CONSTRAINT uk_wrong_question_review_request UNIQUE (tenant_id, wrong_question_id, request_id),
    CONSTRAINT ck_wrong_question_review_note CHECK (length(trim(note)) > 0),
    CONSTRAINT ck_wrong_question_review_status CHECK (mastery_status IN ('UNMASTERED', 'MASTERED')),
    CONSTRAINT ck_wrong_question_review_deleted CHECK (deleted IN (0, 1))
);
CREATE INDEX idx_wrong_question_review_time
    ON wrong_question_review (tenant_id, wrong_question_id, reviewed_at DESC, id DESC)
    WHERE deleted = 0;

-- 历史回填与实时批改调用同一归档函数。运行时必须已锁定并更新作业提交，
-- 所有表关联显式限定租户；学生已软删除时仍保留其作业与错题历史。
CREATE FUNCTION archive_wrong_questions(p_tenant_id BIGINT, p_submission_id BIGINT)
RETURNS INTEGER
LANGUAGE plpgsql
STRICT
AS $$
DECLARE
    inserted_count INTEGER;
BEGIN
    INSERT INTO wrong_question (
        tenant_id, student_id, student_name, subject_id, subject_name,
        homework_id, homework_title, submission_id, submission_answer_id,
        question_id, question_version_id, question_type, stem, knowledge_points, answer_content,
        score, full_score, comment, graded_at, created_by, updated_by, created_at, updated_at
    )
    SELECT hs.tenant_id, hs.student_id, st.name, hw.subject_id, su.subject_name,
        hw.id, hw.title, hs.id, a.id, q.id, a.question_version_id, q.question_type,
        v.stem, COALESCE((
            SELECT json_agg(json_build_object(
                'id', kp.id, 'pointCode', kp.point_code, 'pointName', kp.point_name) ORDER BY qkp.id)::TEXT
            FROM question_knowledge_point qkp
            JOIN knowledge_point kp ON kp.tenant_id = qkp.tenant_id AND kp.id = qkp.knowledge_point_id
                AND kp.deleted = 0
            WHERE qkp.tenant_id = hs.tenant_id AND qkp.question_version_id = v.id AND qkp.deleted = 0
        ), '[]'), a.answer_content, a.score, hq.score, a.comment,
        hs.graded_at, hs.graded_by, hs.graded_by, hs.graded_at, hs.graded_at
    FROM homework_submission hs
    JOIN homework_submission_answer a
        ON a.tenant_id = hs.tenant_id AND a.submission_id = hs.id
        AND a.homework_id = hs.homework_id AND a.deleted = 0
    JOIN homework hw
        ON hw.tenant_id = hs.tenant_id AND hw.id = hs.homework_id AND hw.deleted = 0
    JOIN homework_question hq
        ON hq.tenant_id = hs.tenant_id AND hq.homework_id = hw.id
        AND hq.question_id = a.question_id AND hq.question_version_id = a.question_version_id
        AND hq.deleted = 0
    JOIN question q
        ON q.tenant_id = hs.tenant_id AND q.id = a.question_id AND q.subject_id = hw.subject_id
        AND q.deleted = 0
    JOIN question_version v
        ON v.tenant_id = hs.tenant_id AND v.id = a.question_version_id AND v.question_id = q.id
        AND v.deleted = 0
    JOIN subject su ON su.tenant_id = hs.tenant_id AND su.id = hw.subject_id
    JOIN student st ON st.tenant_id = hs.tenant_id AND st.id = hs.student_id
    WHERE hs.tenant_id = p_tenant_id AND hs.id = p_submission_id
        AND hs.deleted = 0 AND hs.status = 'GRADED' AND hs.graded_at IS NOT NULL
        AND a.score >= 0 AND a.score < hq.score;

    GET DIAGNOSTICS inserted_count = ROW_COUNT;
    RETURN inserted_count;
END;
$$;

DO $$
DECLARE
    submission RECORD;
BEGIN
    FOR submission IN SELECT tenant_id, id FROM homework_submission
        WHERE status = 'GRADED' AND deleted = 0
    LOOP
        PERFORM archive_wrong_questions(submission.tenant_id, submission.id);
    END LOOP;
END;
$$;
