package com.aitutor.web.integration;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WrongBookMigrationIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private DataSource dataSource;

    @Test
    void upgradeFromV6BackfillsOnlyGradedLossesWithBoundSourceAndOriginalTimestamp() throws Exception {
        String schema = "wrong_book_upgrade_" + UUID.randomUUID().toString().replace("-", "");
        try (Connection connection = dataSource.getConnection(); Statement sql = connection.createStatement()) {
            try {
                migration(schema, "6").migrate();
                connection.setSchema(schema);
                sql.execute("""
                        INSERT INTO sys_tenant (id, tenant_code, tenant_name, plan_code, status)
                        VALUES (2, 'other-history', '历史隔离租户', 'FREE', 1);
                        INSERT INTO student (id, tenant_id, student_no, name)
                        VALUES (101, 1, 'HIST-1', '历史学生'), (102, 1, 'HIST-2', '另一学生');
                        INSERT INTO subject (id, tenant_id, subject_code, subject_name, education_stage, grade_min, grade_max)
                        VALUES (101, 1, 'HIST', '历史科目', 'JUNIOR', 7, 9);
                        INSERT INTO knowledge_point (id, tenant_id, subject_id, point_code, point_name, grade_min, grade_max)
                        VALUES (101, 1, 101, 'HIST-KP', '迁移时的知识点', 7, 9);
                        INSERT INTO question (id, tenant_id, subject_id, question_code, question_type, status)
                        VALUES (101, 1, 101, 'HIST-Q1', 'SINGLE_CHOICE', 'PUBLISHED'),
                               (102, 1, 101, 'HIST-Q2', 'SHORT_ANSWER', 'PUBLISHED'),
                               (103, 1, 101, 'HIST-Q3', 'FILL_BLANK', 'PUBLISHED');
                        INSERT INTO question_version (id, tenant_id, question_id, version_no, stem, grade_min, grade_max, status)
                        VALUES (101, 1, 101, 1, '原题干', 7, 9, 'ARCHIVED'),
                               (102, 1, 101, 2, '新版题干', 7, 9, 'PUBLISHED'),
                               (103, 1, 102, 1, '满分题', 7, 9, 'PUBLISHED'),
                               (104, 1, 103, 1, '漏答题', 7, 9, 'PUBLISHED');
                        INSERT INTO question_knowledge_point (tenant_id, subject_id, question_id, question_version_id, knowledge_point_id)
                        VALUES (1, 101, 101, 101, 101);
                        INSERT INTO homework (id, tenant_id, subject_id, homework_code, title, status, total_score)
                        VALUES (101, 1, 101, 'HIST-HW', '关闭的历史作业', 'CLOSED', 30);
                        INSERT INTO homework_question (tenant_id, subject_id, homework_id, question_id, question_version_id, score)
                        VALUES (1, 101, 101, 101, 101, 10),
                               (1, 101, 101, 102, 103, 10),
                               (1, 101, 101, 103, 104, 10);
                        INSERT INTO homework_submission (id, tenant_id, homework_id, student_id, status, graded_at, graded_by, total_score)
                        VALUES (101, 1, 101, 101, 'GRADED', '2026-01-05T08:30:00Z', 1, 14),
                               (102, 1, 101, 102, 'PENDING_GRADE', NULL, NULL, NULL);
                        INSERT INTO homework_submission_answer (id, tenant_id, homework_id, submission_id, question_id, question_version_id, answer_content, score, comment)
                        VALUES (101, 1, 101, 101, 101, 101, 'A', 4, '原批注'),
                               (102, 1, 101, 101, 102, 103, '满分作答', 10, NULL),
                               (103, 1, 101, 101, 103, 104, '', 0, '未作答'),
                               (104, 1, 101, 102, 101, 101, 'B', 0, NULL);
                        """);
                migration(schema, "7").migrate();
                assertEquals(2, count(sql, "SELECT count(*) FROM wrong_question"));
                assertEquals(1, count(sql, """
                        SELECT count(*) FROM wrong_question
                        WHERE student_id=101 AND question_version_id=101 AND subject_name='历史科目'
                          AND student_name='历史学生' AND homework_title='关闭的历史作业'
                          AND stem='原题干' AND answer_content='A' AND score=4 AND full_score=10
                          AND comment='原批注' AND mastery_status='UNMASTERED'
                          AND knowledge_points::jsonb -> 0 ->> 'pointCode'='HIST-KP'
                          AND knowledge_points::jsonb -> 0 ->> 'pointName'='迁移时的知识点'
                          AND graded_at='2026-01-05T08:30:00Z' AND created_at=graded_at
                        """));
                assertEquals(1, count(sql, "SELECT count(*) FROM wrong_question WHERE question_id=103 AND answer_content='' AND score=0 AND knowledge_points='[]'"));
                assertThrows(SQLException.class, () -> sql.executeUpdate(
                        "UPDATE wrong_question SET student_id=102 WHERE question_id=101"));
                assertThrows(SQLException.class, () -> sql.executeUpdate(
                        "UPDATE wrong_question SET question_version_id=102 WHERE question_id=101"));
                assertThrows(SQLException.class, () -> sql.executeUpdate(
                        "UPDATE wrong_question SET submission_answer_id=104 WHERE question_id=101"));
                assertThrows(SQLException.class, () -> sql.executeUpdate(
                        "UPDATE wrong_question SET tenant_id=2 WHERE question_id=101"));
                assertThrows(SQLException.class, () -> sql.executeUpdate("""
                        INSERT INTO wrong_question_review
                            (tenant_id, wrong_question_id, student_id, request_id, note, mastery_status, reviewed_at)
                        SELECT tenant_id, id, 102, '00000000-0000-0000-0000-000000000001', '订正', 'MASTERED', now()
                        FROM wrong_question WHERE question_id=101
                        """));
                assertThrows(SQLException.class, () -> sql.executeQuery("SELECT archive_wrong_questions(1, 101)"));
                assertEquals(2, count(sql, "SELECT count(*) FROM wrong_question"));
            } finally {
                connection.setSchema("public");
                sql.execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
            }
        }
    }

    private Flyway migration(String schema, String target) {
        return Flyway.configure()
                .dataSource(dataSource)
                .schemas(schema)
                .defaultSchema(schema)
                .locations("classpath:db/migration")
                .target(target)
                .load();
    }

    private int count(Statement sql, String query) throws Exception {
        try (ResultSet result = sql.executeQuery(query)) {
            assertTrue(result.next());
            return result.getInt(1);
        }
    }
}
