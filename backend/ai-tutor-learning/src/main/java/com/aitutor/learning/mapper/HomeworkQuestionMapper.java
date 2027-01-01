package com.aitutor.learning.mapper;

import com.aitutor.learning.entity.HomeworkQuestion;
import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.OffsetDateTime;

/**
 * 作业题目关联 Mapper。
 */
public interface HomeworkQuestionMapper extends BaseMapper<HomeworkQuestion> {

    /**
     * 统计指定租户下仍被未删除作业引用的题目数量（不同作业去重），用于题目删除保护。
     */
    @InterceptorIgnore(tenantLine = "true")
    @Select("""
            SELECT COUNT(DISTINCT hq.homework_id)
            FROM homework_question hq
            JOIN homework h
              ON h.id = hq.homework_id
             AND h.tenant_id = hq.tenant_id
            WHERE hq.tenant_id = #{tenantId}
              AND hq.question_id = #{questionId}
              AND hq.deleted = 0
              AND h.deleted = 0
            """)
    long countActiveByQuestionId(@Param("tenantId") Long tenantId,
                                 @Param("questionId") Long questionId);

    /**
     * 草稿作业重新加入此前移除的题目时恢复逻辑删除行，避免撞上
     * (homework_id, question_id, tenant_id) 唯一约束。
     */
    @Update("""
            UPDATE homework_question
            SET question_version_id = #{questionVersionId},
                score = #{score},
                sort_order = #{sortOrder},
                deleted = 0,
                updated_by = #{updatedBy},
                updated_at = #{updatedAt}
            WHERE tenant_id = #{tenantId}
              AND homework_id = #{homeworkId}
              AND question_id = #{questionId}
              AND deleted = 1
            """)
    int restoreDeleted(@Param("tenantId") Long tenantId,
                       @Param("homeworkId") Long homeworkId,
                       @Param("questionId") Long questionId,
                       @Param("questionVersionId") Long questionVersionId,
                       @Param("score") Integer score,
                       @Param("sortOrder") Integer sortOrder,
                       @Param("updatedBy") Long updatedBy,
                       @Param("updatedAt") OffsetDateTime updatedAt);
}
